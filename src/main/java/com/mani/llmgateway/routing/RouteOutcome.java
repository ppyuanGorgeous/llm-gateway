package com.mani.llmgateway.routing;

/**
 * Result of a routed provider call: which provider ultimately served it and
 * whether that required falling back from the configured primary.
 */
public record RouteOutcome<T>(String provider, T value, boolean fellBack) {
}
