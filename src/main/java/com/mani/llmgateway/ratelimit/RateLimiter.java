package com.mani.llmgateway.ratelimit;

import com.mani.llmgateway.config.GatewayProperties;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Per-API-key rate limiting. Each key (bearer token, or {@code anonymous} when
 * unauthenticated) gets its own {@link TokenBucket}, so one noisy client cannot
 * starve the others. Buckets are created lazily and kept in memory.
 *
 * <p>For a multi-instance deployment this would move to a shared store (for
 * example Redis with a Lua token-bucket script) so the limit is global rather
 * than per-instance — noted as a tradeoff in the README.
 */
@Component
public class RateLimiter {

    private final GatewayProperties props;
    private final ConcurrentMap<String, TokenBucket> buckets = new ConcurrentHashMap<>();

    public RateLimiter(GatewayProperties props) {
        this.props = props;
    }

    public TokenBucket.Decision tryAcquire(String apiKey) {
        if (!props.rateLimit().enabled()) {
            return new TokenBucket.Decision(true, 0, Long.MAX_VALUE);
        }
        TokenBucket bucket = buckets.computeIfAbsent(apiKey, key -> newBucket());
        return bucket.tryConsume();
    }

    public int capacity() {
        return props.rateLimit().capacity();
    }

    private TokenBucket newBucket() {
        GatewayProperties.RateLimit config = props.rateLimit();
        return new TokenBucket(
                config.capacity(),
                config.refillTokens(),
                config.refillPeriod().toNanos());
    }
}
