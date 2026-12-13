package com.mani.llmgateway.routing;

import com.mani.llmgateway.api.dto.ChatCompletionRequest;
import com.mani.llmgateway.api.dto.ChatCompletionResponse;
import com.mani.llmgateway.config.GatewayProperties;
import com.mani.llmgateway.observability.GatewayMetrics;
import com.mani.llmgateway.provider.LlmProvider;
import com.mani.llmgateway.provider.ProviderException;
import com.mani.llmgateway.provider.ProviderRegistry;
import com.mani.llmgateway.provider.StreamResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The reliability core of the gateway. Given a request it builds an ordered list
 * of candidate providers (configured primary, then fallbacks), and for each one
 * applies a retry budget with exponential backoff + jitter. Transient failures
 * are retried and then trigger a fallback to the next provider; permanent client
 * errors (4xx) short-circuit immediately because they would fail identically
 * everywhere.
 *
 * <p>This is intentionally hand-rolled rather than pulling in Resilience4j: the
 * policy is small, fully visible, and trivially unit-testable. Swapping in
 * Resilience4j (circuit breakers, bulkheads, rate limiters) would be a localized
 * change behind this class.
 */
@Component
public class ProviderRouter {

    private static final Logger log = LoggerFactory.getLogger(ProviderRouter.class);

    private final ProviderRegistry registry;
    private final GatewayProperties props;
    private final GatewayMetrics metrics;

    public ProviderRouter(ProviderRegistry registry, GatewayProperties props, GatewayMetrics metrics) {
        this.registry = registry;
        this.props = props;
        this.metrics = metrics;
    }

    /** Non-streaming path: full retry + fallback across all candidates. */
    public RouteOutcome<ChatCompletionResponse> complete(ChatCompletionRequest request) {
        List<LlmProvider> candidates = candidates();
        LlmProvider primary = candidates.get(0);
        ProviderException last = null;

        for (int idx = 0; idx < candidates.size(); idx++) {
            LlmProvider provider = candidates.get(idx);
            try {
                ChatCompletionResponse response =
                        withRetries(provider, () -> provider.complete(request));
                boolean fellBack = idx > 0;
                if (fellBack) {
                    log.warn("primary '{}' failed; served by fallback '{}'", primary.name(), provider.name());
                    metrics.recordFallback(primary.name(), provider.name());
                }
                return new RouteOutcome<>(provider.name(), response, fellBack);
            } catch (ProviderException e) {
                metrics.recordProviderFailure(provider.name());
                last = e;
                if (!e.isRetryable()) {
                    throw e; // client error: do not waste a fallback on it
                }
                log.warn("provider '{}' exhausted retries: {}", provider.name(), e.getMessage());
            }
        }
        throw last != null ? last : new IllegalStateException("no providers available");
    }

    /**
     * Streaming path. Fallback is only attempted while <em>no</em> tokens have
     * been emitted yet: once bytes are on the wire we cannot un-send them, so a
     * mid-stream failure terminates the stream rather than silently switching
     * providers (an at-least-once concern discussed in the README).
     */
    public RouteOutcome<StreamResult> stream(ChatCompletionRequest request, Consumer<String> onToken) {
        List<LlmProvider> candidates = candidates();
        LlmProvider primary = candidates.get(0);
        ProviderException last = null;

        for (int idx = 0; idx < candidates.size(); idx++) {
            LlmProvider provider = candidates.get(idx);
            AtomicBoolean emitted = new AtomicBoolean(false);
            Consumer<String> guarded = token -> {
                emitted.set(true);
                onToken.accept(token);
            };
            try {
                StreamResult result = withRetriesStreaming(provider, request, guarded, emitted);
                boolean fellBack = idx > 0;
                if (fellBack) {
                    metrics.recordFallback(primary.name(), provider.name());
                }
                return new RouteOutcome<>(provider.name(), result, fellBack);
            } catch (ProviderException e) {
                metrics.recordProviderFailure(provider.name());
                last = e;
                if (emitted.get() || !e.isRetryable()) {
                    throw e;
                }
                log.warn("streaming provider '{}' failed before first token; falling back", provider.name());
            }
        }
        throw last != null ? last : new IllegalStateException("no providers available");
    }

    private <T> T withRetries(LlmProvider provider, Supplier<T> operation) {
        int maxRetries = props.router().maxRetries();
        ProviderException last = null;
        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            try {
                return operation.get();
            } catch (ProviderException e) {
                last = e;
                if (!e.isRetryable() || attempt == maxRetries) {
                    throw e;
                }
                metrics.recordRetry(provider.name());
                sleep(backoffForAttempt(attempt));
            }
        }
        throw last;
    }

    private StreamResult withRetriesStreaming(LlmProvider provider, ChatCompletionRequest request,
                                              Consumer<String> sink, AtomicBoolean emitted) {
        int maxRetries = props.router().maxRetries();
        ProviderException last = null;
        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            try {
                return provider.stream(request, sink);
            } catch (ProviderException e) {
                last = e;
                if (emitted.get() || !e.isRetryable() || attempt == maxRetries) {
                    throw e;
                }
                metrics.recordRetry(provider.name());
                sleep(backoffForAttempt(attempt));
            }
        }
        throw last;
    }

    /** Equal-jitter exponential backoff: base = min(initial * 2^attempt, max). */
    private Duration backoffForAttempt(int attempt) {
        long initialMs = props.router().initialBackoff().toMillis();
        long capMs = props.router().maxBackoff().toMillis();
        long base = Math.min(initialMs * (1L << Math.min(attempt, 20)), capMs);
        long half = base / 2;
        long jitter = half > 0 ? ThreadLocalRandom.current().nextLong(half + 1) : 0;
        return Duration.ofMillis(half + jitter);
    }

    private void sleep(Duration duration) {
        try {
            Thread.sleep(duration.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Resolve configured primary + fallbacks into concrete, enabled providers. */
    List<LlmProvider> candidates() {
        List<String> order = new ArrayList<>();
        order.add(props.router().primary());
        if (props.router().fallbacks() != null) {
            order.addAll(props.router().fallbacks());
        }

        List<LlmProvider> resolved = new ArrayList<>();
        for (String requestedName : order) {
            LlmProvider provider = registry.get(requestedName);
            if (provider == null) {
                log.warn("configured provider '{}' is not registered; skipping", requestedName);
                continue;
            }
            if (!provider.isEnabled()) {
                log.warn("provider '{}' is disabled (missing API key?); skipping", requestedName);
                continue;
            }
            if (!resolved.contains(provider)) {
                resolved.add(provider);
            }
        }

        if (resolved.isEmpty()) {
            LlmProvider mock = registry.get("mock");
            if (mock != null) {
                log.warn("no configured providers are enabled; defaulting to 'mock'");
                resolved.add(mock);
            } else {
                throw new IllegalStateException("no usable providers configured");
            }
        }
        return resolved;
    }
}
