package com.mani.llmgateway.cost;

import java.util.Map;

/** Immutable point-in-time view of all gateway usage aggregates. */
public record UsageSnapshot(
        long totalRequests,
        long cacheHits,
        long cacheMisses,
        double cacheHitRatio,
        long rateLimited,
        long fallbacks,
        long promptTokens,
        long completionTokens,
        long totalTokens,
        double totalCostUsd,
        double estimatedCostSavedUsd,
        Map<String, ModelUsage> byModel,
        Map<String, Long> byProvider
) {
}
