package com.mani.llmgateway.api;

import com.mani.llmgateway.config.GatewayProperties;
import com.mani.llmgateway.provider.LlmProvider;
import com.mani.llmgateway.provider.ProviderRegistry;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Discovery endpoints. {@code GET /v1/providers} exposes gateway-specific
 * routing state; {@code GET /v1/models} mirrors OpenAI's model-listing shape so
 * OpenAI SDKs and tools that call {@code /v1/models} keep working.
 */
@RestController
public class ProviderController {

    private final ProviderRegistry registry;
    private final GatewayProperties props;

    public ProviderController(ProviderRegistry registry, GatewayProperties props) {
        this.registry = registry;
        this.props = props;
    }

    @GetMapping("/v1/providers")
    public Map<String, Object> providers() {
        String primary = props.router().primary();
        List<String> fallbacks = props.router().fallbacks();

        List<Map<String, Object>> list = new ArrayList<>();
        for (LlmProvider provider : registry.all()) {
            Map<String, Object> info = new LinkedHashMap<>();
            info.put("name", provider.name());
            info.put("enabled", provider.isEnabled());
            info.put("streaming", provider.supportsStreaming());
            info.put("role", provider.name().equals(primary) ? "primary"
                    : fallbacks.contains(provider.name()) ? "fallback" : "available");
            list.add(info);
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("primary", primary);
        body.put("fallbacks", fallbacks);
        body.put("providers", list);
        return body;
    }

    @GetMapping("/v1/models")
    public Map<String, Object> models() {
        TreeSet<String> ids = new TreeSet<>(props.pricing().keySet());
        ids.add(props.providers().openai().model());
        ids.add(props.providers().anthropic().model());
        ids.add(props.providers().ollama().model());

        List<Map<String, Object>> data = new ArrayList<>();
        for (String id : ids) {
            Map<String, Object> model = new LinkedHashMap<>();
            model.put("id", id);
            model.put("object", "model");
            model.put("owned_by", "llm-gateway");
            data.add(model);
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("object", "list");
        body.put("data", data);
        return body;
    }
}
