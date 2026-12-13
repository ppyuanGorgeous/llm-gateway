package com.mani.llmgateway.provider;

import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Index of every {@link LlmProvider} bean, keyed by {@link LlmProvider#name()}.
 * The router resolves provider names from configuration through this registry, so
 * adding a provider is just adding a bean — no wiring changes elsewhere.
 */
@Component
public class ProviderRegistry {

    private final Map<String, LlmProvider> byName = new LinkedHashMap<>();

    public ProviderRegistry(List<LlmProvider> providers) {
        for (LlmProvider provider : providers) {
            byName.put(provider.name(), provider);
        }
    }

    public LlmProvider get(String name) {
        return byName.get(name);
    }

    public boolean contains(String name) {
        return byName.containsKey(name);
    }

    public List<String> names() {
        return List.copyOf(byName.keySet());
    }

    public List<LlmProvider> all() {
        return List.copyOf(byName.values());
    }
}
