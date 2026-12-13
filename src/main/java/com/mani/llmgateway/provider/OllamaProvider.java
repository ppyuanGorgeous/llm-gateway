package com.mani.llmgateway.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.mani.llmgateway.api.dto.ChatCompletionRequest;
import com.mani.llmgateway.api.dto.ChatCompletionResponse;
import com.mani.llmgateway.api.dto.ChatMessage;
import com.mani.llmgateway.api.dto.Choice;
import com.mani.llmgateway.api.dto.Usage;
import com.mani.llmgateway.config.GatewayProperties;
import org.springframework.stereotype.Component;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

/**
 * Adapter for a local <a href="https://ollama.com">Ollama</a> server — the
 * "free, local, no-key" upstream. Ollama's {@code /api/chat} is close to the
 * OpenAI shape but reports token counts as {@code prompt_eval_count} /
 * {@code eval_count}, which are mapped back into {@link Usage} here.
 */
@Component
public class OllamaProvider extends AbstractHttpProvider {

    public OllamaProvider(java.net.http.HttpClient httpClient, ObjectMapper mapper, GatewayProperties props) {
        super(httpClient, mapper, props);
    }

    @Override
    public String name() {
        return "ollama";
    }

    @Override
    public boolean isEnabled() {
        // No API key needed; availability is a runtime concern handled by retries/fallback.
        return true;
    }

    @Override
    public ChatCompletionResponse complete(ChatCompletionRequest request) {
        String body = buildPayload(request).toString();
        HttpResponse<String> response = postJson(endpoint(), Map.of(), body);
        try {
            return translate(mapper.readTree(response.body()), request.model());
        } catch (ProviderException e) {
            throw e;
        } catch (Exception e) {
            throw ProviderException.retryable("failed to parse ollama response: " + e.getMessage(), e);
        }
    }

    private ObjectNode buildPayload(ChatCompletionRequest request) {
        ObjectNode payload = mapper.createObjectNode();
        payload.put("model", request.model());
        ArrayNode messages = mapper.createArrayNode();
        for (ChatMessage message : request.messages()) {
            ObjectNode m = mapper.createObjectNode();
            m.put("role", message.role());
            m.put("content", message.content());
            messages.add(m);
        }
        payload.set("messages", messages);
        payload.put("stream", false);
        return payload;
    }

    private ChatCompletionResponse translate(JsonNode node, String requestedModel) {
        String content = node.path("message").path("content").asText("");
        int promptTokens = node.path("prompt_eval_count").asInt();
        int completionTokens = node.path("eval_count").asInt();
        String model = node.path("model").asText(requestedModel);

        return new ChatCompletionResponse(
                "chatcmpl-ollama-" + Integer.toHexString(content.hashCode()),
                "chat.completion",
                System.currentTimeMillis() / 1000,
                model,
                List.of(new Choice(0, ChatMessage.assistant(content), "stop")),
                Usage.of(promptTokens, completionTokens),
                null);
    }

    private String endpoint() {
        return props.providers().ollama().baseUrl() + "/api/chat";
    }
}
