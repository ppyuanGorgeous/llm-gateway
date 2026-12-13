package com.mani.llmgateway.cache;

import com.mani.llmgateway.config.GatewayProperties;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * A bounded, TTL'd, in-process response cache.
 *
 * <p>Eviction is LRU (an access-ordered {@link LinkedHashMap} with a
 * {@code removeEldestEntry} bound) and each entry additionally expires after the
 * configured TTL, checked lazily on read. This is deliberately the simplest thing
 * that meaningfully cuts cost and latency for repeated prompts; the README
 * describes how to move it to Redis (shared, cross-instance) or a semantic cache.
 */
@Component
public class ResponseCache {

    private final GatewayProperties props;
    private final Map<String, CacheEntry> store;

    public ResponseCache(GatewayProperties props) {
        this.props = props;
        int maxEntries = Math.max(1, props.cache().maxEntries());
        this.store = Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, CacheEntry> eldest) {
                return size() > maxEntries;
            }
        });
    }

    public boolean isEnabled() {
        return props.cache().enabled();
    }

    public Optional<CacheEntry> get(String key) {
        if (!isEnabled()) {
            return Optional.empty();
        }
        long now = System.currentTimeMillis();
        synchronized (store) {
            CacheEntry entry = store.get(key);
            if (entry == null) {
                return Optional.empty();
            }
            if (entry.isExpired(now)) {
                store.remove(key);
                return Optional.empty();
            }
            return Optional.of(entry);
        }
    }

    public void put(String key, CacheEntry entry) {
        if (isEnabled()) {
            store.put(key, entry);
        }
    }

    public long ttlMillis() {
        return props.cache().ttl().toMillis();
    }

    public int size() {
        return store.size();
    }

    public void clear() {
        store.clear();
    }
}
