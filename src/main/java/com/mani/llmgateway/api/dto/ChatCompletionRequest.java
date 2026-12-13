package com.mani.llmgateway.api.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * OpenAI-compatible {@code POST /v1/chat/completions} request body.
 *
 * <p>Only the fields the gateway actually reasons about are modelled; any other
 * fields a client sends (for example {@code top_p}, {@code stop},
 * {@code presence_penalty}) are accepted and ignored so real OpenAI SDKs keep
 * working. With Jackson's snake_case strategy, {@code max_tokens} binds to
 * {@link #maxTokens()} automatically.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ChatCompletionRequest(
        @NotNull(message = "'model' is required")
        String model,

        @NotEmpty(message = "'messages' must contain at least one message")
        List<ChatMessage> messages,

        Double temperature,

        Integer maxTokens,

        Boolean stream,

        String user
) {
    public boolean streaming() {
        return Boolean.TRUE.equals(stream);
    }
}
