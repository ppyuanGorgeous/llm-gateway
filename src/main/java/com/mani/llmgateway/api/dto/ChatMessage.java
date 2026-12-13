package com.mani.llmgateway.api.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * A single message in an OpenAI-style conversation.
 *
 * <p>Content is modelled as a plain string. The real OpenAI API also accepts an
 * array of content parts (for multimodal input); that is intentionally out of
 * scope here and would be a natural extension of this record.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ChatMessage(
        String role,
        String content
) {
    public static ChatMessage user(String content) {
        return new ChatMessage("user", content);
    }

    public static ChatMessage assistant(String content) {
        return new ChatMessage("assistant", content);
    }
}
