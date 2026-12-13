package com.mani.llmgateway.cache;

import com.mani.llmgateway.TestFixtures;
import com.mani.llmgateway.api.dto.ChatCompletionResponse;
import com.mani.llmgateway.config.GatewayProperties;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ResponseCacheTest {

    private ResponseCache cacheWith(GatewayProperties.Cache config) {
        return new ResponseCache(TestFixtures.props(config,
                new GatewayProperties.RateLimit(true, 60, 60, Duration.ofSeconds(60)),
                Map.of()));
    }

    private CacheEntry entry(long expiresAt) {
        ChatCompletionResponse response = new ChatCompletionResponse(
                "id", "chat.completion", 0, "gpt-4o-mini", java.util.List.of(), null, null);
        return new CacheEntry(response, "mock", 0.001, expiresAt);
    }

    @Test
    void returnsStoredEntryBeforeExpiry() {
        ResponseCache cache = cacheWith(new GatewayProperties.Cache(true, Duration.ofMinutes(5), 100));
        cache.put("k", entry(System.currentTimeMillis() + 60_000));
        assertThat(cache.get("k")).isPresent();
    }

    @Test
    void expiresEntriesAfterTtl() {
        ResponseCache cache = cacheWith(new GatewayProperties.Cache(true, Duration.ofMillis(1), 100));
        cache.put("k", entry(System.currentTimeMillis() - 1)); // already expired
        assertThat(cache.get("k")).isEmpty();
    }

    @Test
    void evictsLeastRecentlyUsedWhenOverCapacity() {
        ResponseCache cache = cacheWith(new GatewayProperties.Cache(true, Duration.ofMinutes(5), 2));
        long future = System.currentTimeMillis() + 60_000;
        cache.put("a", entry(future));
        cache.put("b", entry(future));
        cache.get("a");                 // touch 'a' so 'b' becomes least-recently-used
        cache.put("c", entry(future));  // exceeds capacity -> evicts 'b'

        assertThat(cache.get("a")).isPresent();
        assertThat(cache.get("c")).isPresent();
        assertThat(cache.get("b")).isEmpty();
    }

    @Test
    void disabledCacheStoresNothing() {
        ResponseCache cache = cacheWith(new GatewayProperties.Cache(false, Duration.ofMinutes(5), 100));
        cache.put("k", entry(System.currentTimeMillis() + 60_000));
        assertThat(cache.get("k")).isEmpty();
    }
}
