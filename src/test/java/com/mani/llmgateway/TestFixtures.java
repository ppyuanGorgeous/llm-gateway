package com.mani.llmgateway;

import com.mani.llmgateway.api.dto.ChatCompletionRequest;
import com.mani.llmgateway.api.dto.ChatMessage;
import com.mani.llmgateway.config.GatewayProperties;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/** Helpers for constructing config and request objects in unit tests. */
public final class TestFixtures {

    private TestFixtures() {
    }

    public static GatewayProperties.Providers providers() {
        return new GatewayProperties.Providers(
                new GatewayProperties.OpenAi("https://api.openai.com/v1", "", "gpt-4o-mini"),
                new GatewayProperties.Anthropic("https://api.anthropic.com/v1", "", "2023-06-01",
                        "claude-3-5-sonnet-20241022", 1024),
                new GatewayProperties.Ollama("http://localhost:11434", "llama3.1"));
    }

    public static GatewayProperties props(GatewayProperties.Cache cache,
                                          GatewayProperties.RateLimit rateLimit,
                                          Map<String, GatewayProperties.ModelPrice> pricing) {
        return new GatewayProperties(
                new GatewayProperties.Router("mock", List.of(), 2,
                        Duration.ofMillis(1), Duration.ofMillis(2), Duration.ofSeconds(5)),
                cache, rateLimit, pricing, providers());
    }

    public static ChatCompletionRequest request(String model, String content) {
        return new ChatCompletionRequest(model, List.of(ChatMessage.user(content)),
                null, null, false, null);
    }
}
