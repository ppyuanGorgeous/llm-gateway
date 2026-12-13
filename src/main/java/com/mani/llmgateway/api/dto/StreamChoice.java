package com.mani.llmgateway.api.dto;

/** One choice inside a streaming chunk. */
public record StreamChoice(
        int index,
        Delta delta,
        String finishReason
) {
}
