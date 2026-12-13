package com.mani.llmgateway.cache;

import com.mani.llmgateway.api.dto.ChatCompletionResponse;

/**
 * A cached completion plus the accounting context needed to report savings on a
 * hit. {@code response} is stored without any per-request {@code x_gateway}
 * metadata; that is re-attached freshly on each hit.
 */
public record CacheEntry(
        ChatCompletionResponse response,
        String provider,
        double costUsd,
        long expiresAtMillis
) {
    public boolean isExpired(long nowMillis) {
        return nowMillis >= expiresAtMillis;
    }
}
