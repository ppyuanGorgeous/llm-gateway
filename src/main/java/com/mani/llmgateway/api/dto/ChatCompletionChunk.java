package com.mani.llmgateway.api.dto;

import java.util.List;

/**
 * OpenAI-compatible streaming chunk ({@code object=chat.completion.chunk}).
 * A stream is a sequence of these {@code data:} events terminated by
 * {@code data: [DONE]}.
 */
public record ChatCompletionChunk(
        String id,
        String object,
        long created,
        String model,
        List<StreamChoice> choices
) {
    public static ChatCompletionChunk of(String id, String model, StreamChoice choice) {
        return new ChatCompletionChunk(id, "chat.completion.chunk",
                System.currentTimeMillis() / 1000, model, List.of(choice));
    }
}
