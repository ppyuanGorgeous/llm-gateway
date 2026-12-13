package com.mani.llmgateway.provider;

/**
 * Raised when a provider call fails.
 *
 * <p>{@link #isRetryable()} lets the router distinguish transient failures
 * (timeouts, 5xx, 429, connection resets) — which are worth retrying and then
 * falling back — from client errors (4xx other than 429) that will fail
 * identically on every provider and should be surfaced to the caller immediately.
 */
public class ProviderException extends RuntimeException {

    private final boolean retryable;
    private final int statusCode;

    public ProviderException(String message, boolean retryable, int statusCode, Throwable cause) {
        super(message, cause);
        this.retryable = retryable;
        this.statusCode = statusCode;
    }

    public static ProviderException retryable(String message, Throwable cause) {
        return new ProviderException(message, true, 0, cause);
    }

    public static ProviderException retryable(String message, int statusCode) {
        return new ProviderException(message, true, statusCode, null);
    }

    public static ProviderException permanent(String message, int statusCode) {
        return new ProviderException(message, false, statusCode, null);
    }

    public boolean isRetryable() {
        return retryable;
    }

    public int getStatusCode() {
        return statusCode;
    }
}
