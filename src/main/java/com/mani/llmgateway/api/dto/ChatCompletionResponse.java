package com.mani.llmgateway.api.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * OpenAI-compatible {@code POST /v1/chat/completions} response body.
 *
 * <p>{@link #xGateway()} is a gateway-specific extension (see {@link GatewayMeta})
 * that is populated per-request by the controller and is deliberately <em>not</em>
 * stored in the response cache, so a cached body always reflects the current
 * request's provider/cache/cost decision.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ChatCompletionResponse(
        String id,
        String object,
        long created,
        String model,
        List<Choice> choices,
        Usage usage,
        @JsonProperty("x_gateway") GatewayMeta xGateway
) {
    /** Returns a copy of this response with fresh gateway metadata attached. */
    public ChatCompletionResponse withGateway(GatewayMeta meta) {
        return new ChatCompletionResponse(id, object, created, model, choices, usage, meta);
    }

    public String firstContent() {
        if (choices == null || choices.isEmpty() || choices.get(0).message() == null) {
            return "";
        }
        return choices.get(0).message().content();
    }
}
