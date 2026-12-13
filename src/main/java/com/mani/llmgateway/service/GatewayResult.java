package com.mani.llmgateway.service;

import com.mani.llmgateway.api.dto.ChatCompletionResponse;
import com.mani.llmgateway.api.dto.GatewayMeta;

/**
 * What the gateway service hands back to the controller for a non-streaming call:
 * the OpenAI-shaped body (with {@code x_gateway} attached), the same metadata for
 * headers, and the caller's remaining rate-limit budget.
 */
public record GatewayResult(
        ChatCompletionResponse response,
        GatewayMeta meta,
        long rateLimitRemaining,
        int rateLimitCapacity
) {
}
