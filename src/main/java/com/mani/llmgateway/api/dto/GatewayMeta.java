package com.mani.llmgateway.api.dto;

/**
 * Non-standard gateway metadata attached to responses under the {@code x_gateway}
 * key (and mirrored into {@code X-*} response headers).
 *
 * <p>OpenAI clients ignore unknown top-level fields, so surfacing this here keeps
 * the response OpenAI-compatible while making the gateway's routing/caching/cost
 * decisions visible to humans and to the bundled playground UI.
 */
public record GatewayMeta(
        String provider,
        String cache,
        double costUsd,
        long latencyMs,
        String requestId
) {
}
