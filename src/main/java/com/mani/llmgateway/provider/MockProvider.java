package com.mani.llmgateway.provider;

import com.mani.llmgateway.api.dto.ChatCompletionRequest;
import com.mani.llmgateway.api.dto.ChatCompletionResponse;
import com.mani.llmgateway.api.dto.ChatMessage;
import com.mani.llmgateway.api.dto.Choice;
import com.mani.llmgateway.api.dto.Usage;
import com.mani.llmgateway.cost.TokenEstimator;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.function.Consumer;

/**
 * The default, always-on provider. It fabricates a deterministic completion
 * entirely offline, so the whole gateway (routing, caching, cost accounting,
 * rate limiting, metrics, streaming) can be demonstrated with <em>zero</em> API
 * keys and no network. Determinism also keeps the test suite hermetic.
 */
@Component
public class MockProvider implements LlmProvider {

    /** Small inter-token delay so the SSE demo visibly "types" in the browser. */
    private static final long STREAM_TOKEN_DELAY_MS = 15;

    @Override
    public String name() {
        return "mock";
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public boolean supportsStreaming() {
        return true;
    }

    @Override
    public ChatCompletionResponse complete(ChatCompletionRequest request) {
        String content = render(request);
        int promptTokens = TokenEstimator.estimateMessages(request.messages());
        int completionTokens = TokenEstimator.estimate(content);
        Usage usage = Usage.of(promptTokens, completionTokens);

        return new ChatCompletionResponse(
                completionId(content),
                "chat.completion",
                System.currentTimeMillis() / 1000,
                request.model(),
                List.of(new Choice(0, ChatMessage.assistant(content), "stop")),
                usage,
                null);
    }

    @Override
    public StreamResult stream(ChatCompletionRequest request, Consumer<String> onToken) {
        String content = render(request);
        for (String token : tokenize(content)) {
            onToken.accept(token);
            sleep();
        }
        int promptTokens = TokenEstimator.estimateMessages(request.messages());
        int completionTokens = TokenEstimator.estimate(content);
        return new StreamResult(Usage.of(promptTokens, completionTokens), "stop");
    }

    private String render(ChatCompletionRequest request) {
        String lastUser = lastUserMessage(request.messages());
        return "[mock] You said: \"" + lastUser + "\". "
                + "This is a deterministic, offline completion from llm-gateway's MockProvider — "
                + "no API key or network was used. Point gateway.router.primary "
                + "(env GATEWAY_ROUTER_PRIMARY) at openai, anthropic, or ollama for live model output.";
    }

    private String lastUserMessage(List<ChatMessage> messages) {
        if (messages == null || messages.isEmpty()) {
            return "";
        }
        for (int i = messages.size() - 1; i >= 0; i--) {
            ChatMessage m = messages.get(i);
            if ("user".equalsIgnoreCase(m.role()) && m.content() != null) {
                return m.content().strip();
            }
        }
        String content = messages.get(messages.size() - 1).content();
        return content == null ? "" : content.strip();
    }

    /** Split into whitespace-preserving tokens so the reassembled stream is loss-free. */
    private List<String> tokenize(String content) {
        return List.of(content.split("(?<= )"));
    }

    private String completionId(String content) {
        return "chatcmpl-mock-" + Integer.toHexString(content.hashCode());
    }

    private void sleep() {
        try {
            Thread.sleep(STREAM_TOKEN_DELAY_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
