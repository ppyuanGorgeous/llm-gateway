package com.mani.llmgateway.observability;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Central place where all custom Micrometer metrics are emitted, so the metric
 * names/tags live in one auditable spot and show up on {@code /actuator/prometheus}.
 *
 * <p>Note on cardinality: {@code model} is used as a tag, which is fine for a
 * handful of models but would need bucketing/allow-listing before exposing an
 * open proxy to arbitrary model names — called out as a tradeoff in the README.
 */
@Component
public class GatewayMetrics {

    private final MeterRegistry registry;

    public GatewayMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public void recordRequest(String provider, String model, String status, String cache) {
        registry.counter("gateway_requests_total",
                "provider", provider, "model", model, "status", status, "cache", cache).increment();
    }

    public void recordTokens(String model, int promptTokens, int completionTokens) {
        registry.counter("gateway_tokens_total", "model", model, "type", "prompt").increment(promptTokens);
        registry.counter("gateway_tokens_total", "model", model, "type", "completion").increment(completionTokens);
    }

    public void recordCost(String model, double costUsd) {
        registry.counter("gateway_cost_usd_total", "model", model).increment(costUsd);
    }

    public void recordCostSaved(double costUsd) {
        registry.counter("gateway_cost_saved_usd_total").increment(costUsd);
    }

    public void recordCacheHit() {
        registry.counter("gateway_cache_events_total", "result", "hit").increment();
    }

    public void recordCacheMiss() {
        registry.counter("gateway_cache_events_total", "result", "miss").increment();
    }

    public void recordRateLimited() {
        registry.counter("gateway_rate_limited_total").increment();
    }

    public void recordRetry(String provider) {
        registry.counter("gateway_provider_retries_total", "provider", provider).increment();
    }

    public void recordFallback(String from, String to) {
        registry.counter("gateway_provider_fallbacks_total", "from", from, "to", to).increment();
    }

    public void recordProviderFailure(String provider) {
        registry.counter("gateway_provider_failures_total", "provider", provider).increment();
    }

    public void recordLatency(String provider, String cache, Duration duration) {
        Timer.builder("gateway_request_latency_seconds")
                .description("End-to-end latency of chat-completion requests")
                .tag("provider", provider)
                .tag("cache", cache)
                .publishPercentileHistogram()
                .register(registry)
                .record(duration);
    }
}
