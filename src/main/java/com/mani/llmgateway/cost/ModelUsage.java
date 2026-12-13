package com.mani.llmgateway.cost;

/** Per-model rollup returned by the usage endpoint. */
public record ModelUsage(
        long requests,
        long promptTokens,
        long completionTokens,
        double costUsd
) {
}
