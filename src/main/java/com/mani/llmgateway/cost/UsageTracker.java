package com.mani.llmgateway.cost;

import com.mani.llmgateway.api.dto.Usage;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.DoubleAdder;
import java.util.concurrent.atomic.LongAdder;

/**
 * In-memory aggregation of tokens, cost, cache effectiveness, and per-model /
 * per-provider breakdowns, exposed via {@code GET /v1/usage}.
 *
 * <p>Cache hits are counted as served requests (and their tokens) but contribute
 * to {@code estimatedCostSavedUsd} instead of {@code totalCostUsd}, which makes
 * the cache's ROI directly visible. All counters use lock-free adders so the hot
 * path stays contention-free.
 */
@Component
public class UsageTracker {

    private final LongAdder totalRequests = new LongAdder();
    private final LongAdder cacheHits = new LongAdder();
    private final LongAdder cacheMisses = new LongAdder();
    private final LongAdder rateLimited = new LongAdder();
    private final LongAdder fallbacks = new LongAdder();
    private final LongAdder promptTokens = new LongAdder();
    private final LongAdder completionTokens = new LongAdder();
    private final DoubleAdder totalCostUsd = new DoubleAdder();
    private final DoubleAdder costSavedUsd = new DoubleAdder();

    private final ConcurrentMap<String, ModelAccumulator> byModel = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, LongAdder> byProvider = new ConcurrentHashMap<>();

    /** A billed (cache-miss) completion actually served by a provider. */
    public void recordMiss(String model, String provider, Usage usage, double costUsd) {
        totalRequests.increment();
        cacheMisses.increment();
        addTokens(model, usage);
        totalCostUsd.add(costUsd);
        model(model).cost.add(costUsd);
        byProvider.computeIfAbsent(provider, p -> new LongAdder()).increment();
    }

    /** A completion served from cache: no provider cost, but we record what was saved. */
    public void recordHit(String model, Usage usage, double savedCostUsd) {
        totalRequests.increment();
        cacheHits.increment();
        addTokens(model, usage);
        costSavedUsd.add(savedCostUsd);
        byProvider.computeIfAbsent("cache", p -> new LongAdder()).increment();
    }

    public void recordRateLimited() {
        rateLimited.increment();
    }

    public void recordFallback() {
        fallbacks.increment();
    }

    private void addTokens(String model, Usage usage) {
        if (usage == null) {
            return;
        }
        promptTokens.add(usage.promptTokens());
        completionTokens.add(usage.completionTokens());
        ModelAccumulator acc = model(model);
        acc.requests.increment();
        acc.promptTokens.add(usage.promptTokens());
        acc.completionTokens.add(usage.completionTokens());
    }

    private ModelAccumulator model(String model) {
        return byModel.computeIfAbsent(model, m -> new ModelAccumulator());
    }

    public UsageSnapshot snapshot() {
        long hits = cacheHits.sum();
        long misses = cacheMisses.sum();
        long lookups = hits + misses;
        double hitRatio = lookups == 0 ? 0.0 : (double) hits / lookups;

        Map<String, ModelUsage> models = new ConcurrentHashMap<>();
        byModel.forEach((model, acc) -> models.put(model, new ModelUsage(
                acc.requests.sum(),
                acc.promptTokens.sum(),
                acc.completionTokens.sum(),
                round(acc.cost.sum()))));

        Map<String, Long> providers = new ConcurrentHashMap<>();
        byProvider.forEach((provider, count) -> providers.put(provider, count.sum()));

        long prompt = promptTokens.sum();
        long completion = completionTokens.sum();
        return new UsageSnapshot(
                totalRequests.sum(),
                hits,
                misses,
                round(hitRatio),
                rateLimited.sum(),
                fallbacks.sum(),
                prompt,
                completion,
                prompt + completion,
                round(totalCostUsd.sum()),
                round(costSavedUsd.sum()),
                models,
                providers);
    }

    private static double round(double value) {
        return Math.round(value * 1_000_000.0) / 1_000_000.0;
    }

    private static final class ModelAccumulator {
        private final LongAdder requests = new LongAdder();
        private final LongAdder promptTokens = new LongAdder();
        private final LongAdder completionTokens = new LongAdder();
        private final DoubleAdder cost = new DoubleAdder();
    }
}
