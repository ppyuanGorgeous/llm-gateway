package com.mani.llmgateway.cost;

import com.mani.llmgateway.api.dto.ChatMessage;

import java.util.List;

/**
 * A dependency-free token estimator.
 *
 * <p>It uses OpenAI's well-known "~4 characters per token" rule of thumb for
 * English text. This is deliberately approximate: a production gateway would
 * plug in the real BPE tokenizer for each model family (for example
 * {@code tiktoken} / {@code jtokkit}) so pre-flight budgeting and cost estimates
 * match the provider's own accounting exactly. It is isolated behind this class
 * precisely so that swap is a one-file change.
 */
public final class TokenEstimator {

    private static final double CHARS_PER_TOKEN = 4.0;
    private static final int PER_MESSAGE_OVERHEAD = 3;

    private TokenEstimator() {
    }

    public static int estimate(String text) {
        if (text == null || text.isBlank()) {
            return 0;
        }
        return Math.max(1, (int) Math.ceil(text.length() / CHARS_PER_TOKEN));
    }

    /** Estimate prompt tokens across a conversation, mirroring OpenAI's per-message overhead. */
    public static int estimateMessages(List<ChatMessage> messages) {
        if (messages == null || messages.isEmpty()) {
            return 0;
        }
        int total = 0;
        for (ChatMessage m : messages) {
            total += estimate(m.role()) + estimate(m.content()) + PER_MESSAGE_OVERHEAD;
        }
        return total + PER_MESSAGE_OVERHEAD;
    }
}
