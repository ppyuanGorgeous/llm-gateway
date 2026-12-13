package com.mani.llmgateway.api.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * OpenAI-compatible token accounting block. Serialised as
 * {@code prompt_tokens} / {@code completion_tokens} / {@code total_tokens}.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record Usage(
        int promptTokens,
        int completionTokens,
        int totalTokens
) {
    public static Usage of(int prompt, int completion) {
        return new Usage(prompt, completion, prompt + completion);
    }
}
