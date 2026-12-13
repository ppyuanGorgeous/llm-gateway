package com.mani.llmgateway.api.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** One completion choice in a non-streaming response. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record Choice(
        int index,
        ChatMessage message,
        String finishReason
) {
}
