package com.mani.llmgateway.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mani.llmgateway.api.dto.ChatCompletionChunk;
import com.mani.llmgateway.api.dto.ChatCompletionRequest;
import com.mani.llmgateway.api.dto.ChatCompletionResponse;
import com.mani.llmgateway.api.dto.Delta;
import com.mani.llmgateway.api.dto.GatewayMeta;
import com.mani.llmgateway.api.dto.StreamChoice;
import com.mani.llmgateway.api.dto.Usage;
import com.mani.llmgateway.cache.CacheEntry;
import com.mani.llmgateway.cache.RequestHasher;
import com.mani.llmgateway.cache.ResponseCache;
import com.mani.llmgateway.cost.CostCalculator;
import com.mani.llmgateway.cost.TokenEstimator;
import com.mani.llmgateway.cost.UsageTracker;
import com.mani.llmgateway.observability.GatewayMetrics;
import com.mani.llmgateway.ratelimit.RateLimitExceededException;
import com.mani.llmgateway.ratelimit.RateLimiter;
import com.mani.llmgateway.ratelimit.TokenBucket;
import com.mani.llmgateway.routing.ProviderRouter;
import com.mani.llmgateway.routing.RouteOutcome;
import com.mani.llmgateway.provider.StreamResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/**
 * The heart of the gateway: it applies rate limiting, then the response cache,
 * then routes to a provider (with retries + fallback), and finally does cost /
 * token accounting and metrics — for both the buffered and streaming paths. The
 * controllers stay thin HTTP shells around this.
 */
@Service
public class GatewayService {

    private static final Logger log = LoggerFactory.getLogger(GatewayService.class);

    private final ProviderRouter router;
    private final ResponseCache cache;
    private final RateLimiter rateLimiter;
    private final CostCalculator costCalculator;
    private final UsageTracker usageTracker;
    private final GatewayMetrics metrics;
    private final ObjectMapper mapper;

    public GatewayService(ProviderRouter router, ResponseCache cache, RateLimiter rateLimiter,
                          CostCalculator costCalculator, UsageTracker usageTracker,
                          GatewayMetrics metrics, ObjectMapper mapper) {
        this.router = router;
        this.cache = cache;
        this.rateLimiter = rateLimiter;
        this.costCalculator = costCalculator;
        this.usageTracker = usageTracker;
        this.metrics = metrics;
        this.mapper = mapper;
    }

    /** Admit a request against the caller's bucket or throw {@link RateLimitExceededException}. */
    public TokenBucket.Decision enforceRateLimit(String apiKey) {
        TokenBucket.Decision decision = rateLimiter.tryAcquire(apiKey);
        if (!decision.allowed()) {
            metrics.recordRateLimited();
            usageTracker.recordRateLimited();
            throw new RateLimitExceededException(decision.retryAfterSeconds());
        }
        return decision;
    }

    /** Buffered (non-streaming) completion: rate limit -> cache -> route -> account. */
    public GatewayResult complete(String apiKey, String requestId, ChatCompletionRequest request) {
        long start = System.nanoTime();
        TokenBucket.Decision limit = enforceRateLimit(apiKey);

        String cacheKey = RequestHasher.hash(request);
        Optional<CacheEntry> cached = cache.get(cacheKey);
        if (cached.isPresent()) {
            return served(cached.get(), request, requestId, start, limit);
        }

        metrics.recordCacheMiss();
        RouteOutcome<ChatCompletionResponse> outcome = router.complete(request);
        ChatCompletionResponse base = outcome.value();
        if (outcome.fellBack()) {
            usageTracker.recordFallback();
        }

        String model = base.model() != null ? base.model() : request.model();
        Usage usage = base.usage() != null ? base.usage() : estimate(request, base.firstContent());
        double cost = costCalculator.costUsd(model, usage);

        usageTracker.recordMiss(model, outcome.provider(), usage, cost);
        metrics.recordTokens(model, usage.promptTokens(), usage.completionTokens());
        metrics.recordCost(model, cost);

        long ttl = cache.ttlMillis();
        cache.put(cacheKey, new CacheEntry(base, outcome.provider(), cost,
                System.currentTimeMillis() + ttl));

        long latencyMs = elapsedMs(start);
        metrics.recordRequest(outcome.provider(), model, "200", "MISS");
        metrics.recordLatency(outcome.provider(), "MISS", Duration.ofMillis(latencyMs));

        GatewayMeta meta = new GatewayMeta(outcome.provider(), "MISS", round(cost), latencyMs, requestId);
        return new GatewayResult(base.withGateway(meta), meta, limit.remaining(), rateLimiter.capacity());
    }

    private GatewayResult served(CacheEntry entry, ChatCompletionRequest request, String requestId,
                                 long start, TokenBucket.Decision limit) {
        metrics.recordCacheHit();
        String model = request.model();
        Usage usage = entry.response().usage();
        usageTracker.recordHit(model, usage, entry.costUsd());
        metrics.recordTokens(model, usage.promptTokens(), usage.completionTokens());
        metrics.recordCostSaved(entry.costUsd());

        long latencyMs = elapsedMs(start);
        metrics.recordRequest(entry.provider(), model, "200", "HIT");
        metrics.recordLatency(entry.provider(), "HIT", Duration.ofMillis(latencyMs));

        GatewayMeta meta = new GatewayMeta(entry.provider(), "HIT", 0.0, latencyMs, requestId);
        return new GatewayResult(entry.response().withGateway(meta), meta,
                limit.remaining(), rateLimiter.capacity());
    }

    /**
     * Streaming (SSE) path. Rate limiting must already have been enforced by the
     * caller (so a 429 can be returned before the event stream opens). Streaming
     * responses are intentionally not cached.
     */
    public void streamInto(String requestId, ChatCompletionRequest request, SseEmitter emitter) {
        long start = System.nanoTime();
        String streamId = "chatcmpl-" + UUID.randomUUID();
        String model = request.model();
        try {
            send(emitter, ChatCompletionChunk.of(streamId, model,
                    new StreamChoice(0, Delta.role("assistant"), null)));

            RouteOutcome<StreamResult> outcome = router.stream(request, token ->
                    send(emitter, ChatCompletionChunk.of(streamId, model,
                            new StreamChoice(0, Delta.content(token), null))));

            StreamResult result = outcome.value();
            String finishReason = result.finishReason() != null ? result.finishReason() : "stop";
            send(emitter, ChatCompletionChunk.of(streamId, model,
                    new StreamChoice(0, Delta.empty(), finishReason)));
            emitter.send(SseEmitter.event().data("[DONE]"));

            Usage usage = result.usage() != null ? result.usage() : estimate(request, "");
            double cost = costCalculator.costUsd(model, usage);
            if (outcome.fellBack()) {
                usageTracker.recordFallback();
            }
            usageTracker.recordMiss(model, outcome.provider(), usage, cost);
            metrics.recordTokens(model, usage.promptTokens(), usage.completionTokens());
            metrics.recordCost(model, cost);
            metrics.recordRequest(outcome.provider(), model, "200", "STREAM");
            metrics.recordLatency(outcome.provider(), "STREAM", Duration.ofMillis(elapsedMs(start)));
            emitter.complete();
        } catch (Exception e) {
            log.warn("streaming request {} failed: {}", requestId, e.getMessage());
            metrics.recordRequest("unknown", model, "error", "STREAM");
            emitter.completeWithError(e);
        }
    }

    private void send(SseEmitter emitter, ChatCompletionChunk chunk) {
        try {
            emitter.send(SseEmitter.event().data(mapper.writeValueAsString(chunk)));
        } catch (Exception e) {
            throw new IllegalStateException("failed to write SSE chunk", e);
        }
    }

    private Usage estimate(ChatCompletionRequest request, String content) {
        return Usage.of(TokenEstimator.estimateMessages(request.messages()),
                TokenEstimator.estimate(content));
    }

    private long elapsedMs(long startNanos) {
        return Math.max(0, (System.nanoTime() - startNanos) / 1_000_000);
    }

    private static double round(double value) {
        return Math.round(value * 1_000_000.0) / 1_000_000.0;
    }
}
