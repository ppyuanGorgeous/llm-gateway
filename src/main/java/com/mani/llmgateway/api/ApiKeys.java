package com.mani.llmgateway.api;

/**
 * Extracts the caller's API key from the standard {@code Authorization: Bearer}
 * header. Unauthenticated callers collapse to a single {@code anonymous} identity
 * so they share one rate-limit bucket.
 *
 * <p>The gateway deliberately does not validate keys (there is no user store);
 * in production this is where you would authenticate the key and derive the
 * caller's plan/limits. The key is treated as an opaque bucket identifier only.
 */
public final class ApiKeys {

    public static final String ANONYMOUS = "anonymous";

    private ApiKeys() {
    }

    public static String fromAuthorization(String authorizationHeader) {
        if (authorizationHeader == null || authorizationHeader.isBlank()) {
            return ANONYMOUS;
        }
        String value = authorizationHeader.strip();
        if (value.regionMatches(true, 0, "Bearer ", 0, 7)) {
            String token = value.substring(7).strip();
            return token.isEmpty() ? ANONYMOUS : token;
        }
        return value;
    }
}
