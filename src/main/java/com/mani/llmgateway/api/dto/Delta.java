package com.mani.llmgateway.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/** Incremental delta emitted on the streaming (SSE) path. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Delta(
        String role,
        String content
) {
    public static Delta role(String role) {
        return new Delta(role, null);
    }

    public static Delta content(String content) {
        return new Delta(null, content);
    }

    public static Delta empty() {
        return new Delta(null, null);
    }
}
