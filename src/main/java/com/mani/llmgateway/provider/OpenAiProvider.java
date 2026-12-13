package com.mani.llmgateway.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.mani.llmgateway.api.dto.ChatCompletionRequest;
import com.mani.llmgateway.api.dto.ChatCompletionResponse;
import com.mani.llmgateway.api.dto.Usage;
import com.mani.llmgateway.config.GatewayProperties;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Adapter for the OpenAI Chat Completions API. Because the gateway's own surface
 * is OpenAI-shaped, this adapter is nearly a pass-through: it forwards the request
 * and deserialises the response straight back into {@link ChatCompletionResponse}.
 * Enabled only when an API key is configured.
 */
@Component
public class OpenAiProvider extends AbstractHttpProvider {

    public OpenAiProvider(java.net.http.HttpClient httpClient, ObjectMapper mapper, GatewayProperties props) {
        super(httpClient, mapper, props);
    }

    @Override
    public String name() {
        return "openai";
    }

    @Override
    public boolean isEnabled() {
        return props.providers().openai().apiKey() != null
                && !props.providers().openai().apiKey().isBlank();
    }

    @Override
    public boolean supportsStreaming() {
        return true;
    }

    @Override
    public ChatCompletionResponse complete(ChatCompletionRequest request) {
        String body = buildPayload(request, false).toString();
        HttpResponse<String> response = postJson(endpoint(), authHeaders(), body);
        try {
            return mapper.readValue(response.body(), ChatCompletionResponse.class);
        } catch (Exception e) {
            throw ProviderException.retryable("failed to parse openai response: " + e.getMessage(), e);
        }
    }

    @Override
    public StreamResult stream(ChatCompletionRequest request, Consumer<String> onToken) {
        ObjectNode payload = buildPayload(request, true);
        payload.set("stream_options", mapper.createObjectNode().put("include_usage", true));
        HttpResponse<java.io.InputStream> response =
                postJsonStreaming(endpoint(), authHeaders(), payload.toString());

        Usage usage = null;
        String finishReason = "stop";
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.startsWith("data:")) {
                    continue;
                }
                String data = line.substring("data:".length()).strip();
                if (data.isEmpty()) {
                    continue;
                }
                if ("[DONE]".equals(data)) {
                    break;
                }
                JsonNode node = mapper.readTree(data);
                JsonNode choices = node.path("choices");
                if (choices.isArray() && !choices.isEmpty()) {
                    JsonNode first = choices.get(0);
                    String content = first.path("delta").path("content").asText(null);
                    if (content != null && !content.isEmpty()) {
                        onToken.accept(content);
                    }
                    String fr = first.path("finish_reason").asText(null);
                    if (fr != null && !fr.isEmpty()) {
                        finishReason = fr;
                    }
                }
                JsonNode usageNode = node.path("usage");
                if (usageNode.isObject()) {
                    usage = new Usage(
                            usageNode.path("prompt_tokens").asInt(),
                            usageNode.path("completion_tokens").asInt(),
                            usageNode.path("total_tokens").asInt());
                }
            }
        } catch (Exception e) {
            throw ProviderException.retryable("openai stream error: " + e.getMessage(), e);
        }
        return new StreamResult(usage, finishReason);
    }

    private ObjectNode buildPayload(ChatCompletionRequest request, boolean stream) {
        ObjectNode payload = mapper.createObjectNode();
        payload.put("model", request.model());
        payload.set("messages", mapper.valueToTree(request.messages()));
        if (request.temperature() != null) {
            payload.put("temperature", request.temperature());
        }
        if (request.maxTokens() != null) {
            payload.put("max_tokens", request.maxTokens());
        }
        payload.put("stream", stream);
        return payload;
    }

    private String endpoint() {
        return props.providers().openai().baseUrl() + "/chat/completions";
    }

    private Map<String, String> authHeaders() {
        return Map.of("Authorization", "Bearer " + props.providers().openai().apiKey());
    }
}
