package com.mani.llmgateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Strongly-typed view of every {@code gateway.*} setting. All values have
 * defaults in {@code application.yaml}; any of them can be overridden by an
 * environment variable (for example {@code GATEWAY_ROUTER_PRIMARY=openai}),
 * which is how the gateway stays config-driven with no code changes.
 */
@ConfigurationProperties(prefix = "gateway")
public record GatewayProperties(
        @DefaultValue Router router,
        @DefaultValue Cache cache,
        @DefaultValue RateLimit rateLimit,
        @DefaultValue Map<String, ModelPrice> pricing,
        @DefaultValue Providers providers
) {

    /**
     * Routing policy: which provider to try first and, on failure, in what order
     * to fall back — plus the retry/backoff/timeout budget applied per provider.
     */
    public record Router(
            @DefaultValue("mock") String primary,
            @DefaultValue List<String> fallbacks,
            @DefaultValue("2") int maxRetries,
            @DefaultValue("200ms") Duration initialBackoff,
            @DefaultValue("2s") Duration maxBackoff,
            @DefaultValue("20s") Duration timeout
    ) {
    }

    /** Exact-match, in-memory response cache with a TTL and a bounded size. */
    public record Cache(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("5m") Duration ttl,
            @DefaultValue("1000") int maxEntries
    ) {
    }

    /** Per-API-key token bucket. {@code capacity} is the burst; the bucket refills
     *  {@code refillTokens} every {@code refillPeriod}. */
    public record RateLimit(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("60") int capacity,
            @DefaultValue("60") int refillTokens,
            @DefaultValue("60s") Duration refillPeriod
    ) {
    }

    /** Per-model price, expressed in USD per 1,000,000 tokens (OpenAI convention). */
    public record ModelPrice(
            @DefaultValue("0") double input,
            @DefaultValue("0") double output
    ) {
    }

    /** Upstream provider connection settings. Keys are read from the environment. */
    public record Providers(
            @DefaultValue OpenAi openai,
            @DefaultValue Anthropic anthropic,
            @DefaultValue Ollama ollama
    ) {
    }

    public record OpenAi(
            @DefaultValue("https://api.openai.com/v1") String baseUrl,
            @DefaultValue("") String apiKey,
            @DefaultValue("gpt-4o-mini") String model
    ) {
    }

    public record Anthropic(
            @DefaultValue("https://api.anthropic.com/v1") String baseUrl,
            @DefaultValue("") String apiKey,
            @DefaultValue("2023-06-01") String version,
            @DefaultValue("claude-3-5-sonnet-20241022") String model,
            @DefaultValue("1024") int maxTokens
    ) {
    }

    public record Ollama(
            @DefaultValue("http://localhost:11434") String baseUrl,
            @DefaultValue("llama3.1") String model
    ) {
    }
}
