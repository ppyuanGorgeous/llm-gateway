package com.mani.llmgateway.cache;

import com.mani.llmgateway.api.dto.ChatCompletionRequest;
import com.mani.llmgateway.api.dto.ChatMessage;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Produces a stable cache key for a request via SHA-256 over the fields that
 * actually determine the completion: model, the ordered messages, temperature,
 * and max_tokens. Transport-only fields ({@code stream}, {@code user}) are
 * excluded so a streamed and non-streamed ask for the same thing share a key.
 *
 * <p>This is an <em>exact-match</em> key by design — see the README for how a
 * semantic cache (embed the prompt, nearest-neighbour lookup within a threshold)
 * would slot in alongside it.
 */
public final class RequestHasher {

    private RequestHasher() {
    }

    public static String hash(ChatCompletionRequest request) {
        StringBuilder canonical = new StringBuilder();
        canonical.append("v1|model=").append(request.model());
        canonical.append("|temp=").append(request.temperature());
        canonical.append("|max=").append(request.maxTokens());
        canonical.append("|msgs=");
        if (request.messages() != null) {
            for (ChatMessage message : request.messages()) {
                canonical.append('[').append(message.role()).append(']')
                        .append(message.content()).append('\u0001');
            }
        }
        return sha256(canonical.toString());
    }

    private static String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
