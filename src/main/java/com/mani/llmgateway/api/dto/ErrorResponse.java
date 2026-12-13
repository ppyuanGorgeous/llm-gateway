package com.mani.llmgateway.api.dto;

/**
 * OpenAI-compatible error envelope:
 * <pre>{ "error": { "message": ..., "type": ..., "code": ... } }</pre>
 */
public record ErrorResponse(ErrorBody error) {

    public record ErrorBody(String message, String type, String code) {
    }

    public static ErrorResponse of(String message, String type, String code) {
        return new ErrorResponse(new ErrorBody(message, type, code));
    }
}
