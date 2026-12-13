package com.mani.llmgateway.provider;

import com.mani.llmgateway.api.dto.Usage;

/**
 * Summary a provider returns once a stream has finished, so the gateway can do
 * cost/token accounting even on the streaming path. {@code usage} may be null if
 * the upstream did not report it, in which case the caller estimates it.
 */
public record StreamResult(Usage usage, String finishReason) {
}
