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
 * Adapter for Anthropic's Messages API. This is where the "OpenAI-compatible
 * facade over heterogeneous providers" idea earns its keep: Anthropic hoists the
 * system prompt to a top-level field, requires {@code max_tokens}, and returns a
 * content-block array with {@code input_tokens}/{@code output_tokens}. All of
 * that is translated here so callers keep speaking pure OpenAI.
 */
@Component
public class AnthropicProvider extends AbstractHttpProvider {

    public AnthropicProvider(java.net.http.HttpClient httpClient, ObjectMapper mapper, GatewayProperties props) {
        super(httpClient, mapper, props);
    }

    @Override
    public String name() {
        return "anthropic";
    }

    @Override
    public boolean isEnabled() {
        return props.providers().anthropic().apiKey() != null
                && !props.providers().anthropic().apiKey().isBlank();
    }

    @Override
    public ChatCompletionResponse complete(ChatCompletionRequest request) {
        String body = buildPayload(request).toString();
        HttpResponse<String> response = postJson(endpoint(), authHeaders(), body);
        try {
            return translate(mapper.readTree(response.body()), request.model());
        } catch (ProviderException e) {
            throw e;
        } catch (Exception e) {
            throw ProviderException.retryable("failed to parse anthropic response: " + e.getMessage(), e);
        }
    }

    private ObjectNode buildPayload(ChatCompletionRequest request) {
        ObjectNode payload = mapper.createObjectNode();
        payload.put("model", request.model());
        int maxTokens = request.maxTokens() != null
                ? request.maxTokens()
                : props.providers().anthropic().maxTokens();
        payload.put("max_tokens", maxTokens);
        if (request.temperature() != null) {
            payload.put("temperature", request.temperature());
        }

        StringBuilder system = new StringBuilder();
        ArrayNode messages = mapper.createArrayNode();
        for (ChatMessage message : request.messages()) {
            if ("system".equalsIgnoreCase(message.role())) {
                if (system.length() > 0) {
                    system.append("\n\n");
                }
                system.append(message.content());
            } else {
                ObjectNode m = mapper.createObjectNode();
                m.put("role", message.role());
                m.put("content", message.content());
                messages.add(m);
            }
        }
        if (system.length() > 0) {
            payload.put("system", system.toString());
        }
        payload.set("messages", messages);
        return payload;
    }

    private ChatCompletionResponse translate(JsonNode node, String requestedModel) {
        StringBuilder text = new StringBuilder();
        JsonNode content = node.path("content");
        if (content.isArray()) {
            for (JsonNode block : content) {
                if ("text".equals(block.path("type").asText())) {
                    text.append(block.path("text").asText());
                }
            }
        }
        int inputTokens = node.path("usage").path("input_tokens").asInt();
        int outputTokens = node.path("usage").path("output_tokens").asInt();
        String finishReason = mapStopReason(node.path("stop_reason").asText("end_turn"));
        String model = node.path("model").asText(requestedModel);
        String id = node.path("id").asText("chatcmpl-anthropic");

        return new ChatCompletionResponse(
                id,
                "chat.completion",
                System.currentTimeMillis() / 1000,
                model,
                List.of(new Choice(0, ChatMessage.assistant(text.toString()), finishReason)),
                Usage.of(inputTokens, outputTokens),
                null);
    }

    private String mapStopReason(String stopReason) {
        return switch (stopReason) {
            case "max_tokens" -> "length";
            case "tool_use" -> "tool_calls";
            default -> "stop";
        };
    }

    private String endpoint() {
        return props.providers().anthropic().baseUrl() + "/messages";
    }

    private Map<String, String> authHeaders() {
        return Map.of(
                "x-api-key", props.providers().anthropic().apiKey(),
                "anthropic-version", props.providers().anthropic().version());
    }
}
