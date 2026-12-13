package com.mani.llmgateway.provider;

import com.mani.llmgateway.api.dto.ChatCompletionRequest;
import com.mani.llmgateway.api.dto.ChatCompletionResponse;

import java.util.function.Consumer;

/**
 * A single upstream model provider (OpenAI, Anthropic, Ollama, or the offline
 * Mock). Implementations are thin adapters over an HTTP API; all cross-cutting
 * concerns (routing, retries, caching, cost, rate limiting) live in the gateway,
 * not here, so adding a new provider is small and local.
 */
public interface LlmProvider {

    /** Stable identifier used in config ({@code gateway.router.primary}) and metrics. */
    String name();

    /**
     * Whether this provider is usable in the current configuration (for example,
     * a real provider is only enabled when its API key is present). Disabled
     * providers are skipped by the router.
     */
    boolean isEnabled();

    /** Perform a blocking, non-streaming completion. */
    ChatCompletionResponse complete(ChatCompletionRequest request) throws ProviderException;

    /** Whether {@link #stream} is natively token-by-token for this provider. */
    default boolean supportsStreaming() {
        return false;
    }

    /**
     * Stream a completion, invoking {@code onToken} for each content delta and
     * returning a {@link StreamResult} when finished.
     *
     * <p>The default implementation adapts a non-streaming provider by performing
     * a normal completion and emitting its whole content as a single token, so
     * every provider can be consumed through the streaming API.
     */
    default StreamResult stream(ChatCompletionRequest request, Consumer<String> onToken)
            throws ProviderException {
        ChatCompletionResponse response = complete(request);
        String content = response.firstContent();
        if (!content.isEmpty()) {
            onToken.accept(content);
        }
        String finish = response.choices() != null && !response.choices().isEmpty()
                ? response.choices().get(0).finishReason() : "stop";
        return new StreamResult(response.usage(), finish);
    }
}
