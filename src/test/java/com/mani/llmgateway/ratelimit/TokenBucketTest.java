package com.mani.llmgateway.ratelimit;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class TokenBucketTest {

    @Test
    void allowsUpToCapacityThenRejects() {
        // capacity 2, no refill within the test window
        TokenBucket bucket = new TokenBucket(2, 1, Duration.ofHours(1).toNanos());

        assertThat(bucket.tryConsume().allowed()).isTrue();
        assertThat(bucket.tryConsume().allowed()).isTrue();

        TokenBucket.Decision rejected = bucket.tryConsume();
        assertThat(rejected.allowed()).isFalse();
        assertThat(rejected.retryAfterSeconds()).isGreaterThan(0);
        assertThat(rejected.remaining()).isZero();
    }

    @Test
    void refillsOverTime() throws InterruptedException {
        // capacity 1, refills 1 token every 50ms
        TokenBucket bucket = new TokenBucket(1, 1, Duration.ofMillis(50).toNanos());

        assertThat(bucket.tryConsume().allowed()).isTrue();
        assertThat(bucket.tryConsume().allowed()).isFalse();

        Thread.sleep(80);
        assertThat(bucket.tryConsume().allowed()).isTrue();
    }
}
