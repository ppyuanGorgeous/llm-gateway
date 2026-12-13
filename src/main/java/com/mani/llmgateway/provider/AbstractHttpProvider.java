package com.mani.llmgateway.provider;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mani.llmgateway.config.GatewayProperties;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Map;

/**
 * Shared plumbing for HTTP-backed providers: a JSON POST helper with per-request
 * timeouts and a consistent mapping of transport/HTTP failures onto
 * {@link ProviderException} (transient vs. permanent). Subclasses only translate
 * the OpenAI-shaped request/response to and from their vendor's wire format.
 */
public abstract class AbstractHttpProvider implements LlmProvider {

    protected final HttpClient httpClient;
    protected final ObjectMapper mapper;
    protected final GatewayProperties props;

    protected AbstractHttpProvider(HttpClient httpClient, ObjectMapper mapper, GatewayProperties props) {
        this.httpClient = httpClient;
        this.mapper = mapper;
        this.props = props;
    }

    protected Duration timeout() {
        return props.router().timeout();
    }

    protected HttpResponse<String> postJson(String url, Map<String, String> headers, String body) {
        HttpRequest request = baseBuilder(url, headers)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                return response;
            }
            throw classify(response.statusCode(), response.body());
        } catch (HttpTimeoutException e) {
            throw ProviderException.retryable(name() + " timed out after " + timeout(), e);
        } catch (IOException e) {
            throw ProviderException.retryable(name() + " transport error: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw ProviderException.retryable(name() + " interrupted", e);
        }
    }

    protected HttpResponse<java.io.InputStream> postJsonStreaming(String url, Map<String, String> headers, String body) {
        HttpRequest request = baseBuilder(url, headers)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        try {
            HttpResponse<java.io.InputStream> response =
                    httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                return response;
            }
            throw classify(response.statusCode(), "<streaming body>");
        } catch (HttpTimeoutException e) {
            throw ProviderException.retryable(name() + " timed out after " + timeout(), e);
        } catch (IOException e) {
            throw ProviderException.retryable(name() + " transport error: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw ProviderException.retryable(name() + " interrupted", e);
        }
    }

    private HttpRequest.Builder baseBuilder(String url, Map<String, String> headers) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                .timeout(timeout())
                .header("Content-Type", "application/json");
        headers.forEach(builder::header);
        return builder;
    }

    /** 429 and 5xx are transient (retry + fall back); other 4xx are the caller's fault. */
    protected ProviderException classify(int status, String body) {
        String message = name() + " returned HTTP " + status + ": " + truncate(body);
        if (status == 429 || status >= 500) {
            return ProviderException.retryable(message, status);
        }
        return ProviderException.permanent(message, status);
    }

    protected static String truncate(String body) {
        if (body == null) {
            return "";
        }
        return body.length() > 300 ? body.substring(0, 300) + "…" : body;
    }
}
