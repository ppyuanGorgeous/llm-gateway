package com.mani.llmgateway.api;

import com.mani.llmgateway.cache.ResponseCache;
import com.mani.llmgateway.config.GatewayProperties;
import com.mani.llmgateway.provider.ProviderRegistry;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Lightweight liveness endpoint at {@code GET /healthz} (in addition to the full
 * Actuator {@code /actuator/health}). Returns the configured primary provider,
 * which providers are registered/enabled, and the current cache size — enough to
 * eyeball gateway state at a glance.
 */
@RestController
public class HealthController {

    private final ProviderRegistry registry;
    private final GatewayProperties props;
    private final ResponseCache cache;

    public HealthController(ProviderRegistry registry, GatewayProperties props, ResponseCache cache) {
        this.registry = registry;
        this.props = props;
        this.cache = cache;
    }

    @GetMapping("/healthz")
    public Map<String, Object> healthz() {
        Map<String, Boolean> providers = new LinkedHashMap<>();
        registry.all().forEach(p -> providers.put(p.name(), p.isEnabled()));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "ok");
        body.put("primary", props.router().primary());
        body.put("fallbacks", props.router().fallbacks());
        body.put("providers", providers);
        body.put("cacheSize", cache.size());
        return body;
    }
}
