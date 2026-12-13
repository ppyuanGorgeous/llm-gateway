package com.mani.llmgateway.ratelimit;

/**
 * A classic token bucket. Tokens refill continuously at
 * {@code refillTokens / refillPeriod} and are capped at {@code capacity} (the
 * allowed burst). Each admitted request consumes one token. Thread-safe via a
 * single monitor, which is plenty for a per-key bucket.
 */
public class TokenBucket {

    private final double capacity;
    private final double tokensPerNano;

    private double tokens;
    private long lastRefillNanos;

    public TokenBucket(double capacity, int refillTokens, long refillPeriodNanos) {
        this.capacity = capacity;
        this.tokensPerNano = refillPeriodNanos <= 0 ? 0 : (double) refillTokens / refillPeriodNanos;
        this.tokens = capacity;
        this.lastRefillNanos = System.nanoTime();
    }

    public synchronized Decision tryConsume() {
        refill();
        if (tokens >= 1.0) {
            tokens -= 1.0;
            return new Decision(true, 0, (long) Math.floor(tokens));
        }
        double deficit = 1.0 - tokens;
        long retryAfterSeconds = tokensPerNano <= 0
                ? Long.MAX_VALUE
                : (long) Math.ceil(deficit / (tokensPerNano * 1_000_000_000L));
        return new Decision(false, Math.max(1, retryAfterSeconds), 0);
    }

    private void refill() {
        long now = System.nanoTime();
        long elapsed = now - lastRefillNanos;
        if (elapsed > 0) {
            tokens = Math.min(capacity, tokens + elapsed * tokensPerNano);
            lastRefillNanos = now;
        }
    }

    /** Outcome of an admission check: whether it was allowed, a suggested
     *  {@code Retry-After}, and tokens remaining in the burst. */
    public record Decision(boolean allowed, long retryAfterSeconds, long remaining) {
    }
}
