package com.mani.llmgateway.api;

import com.mani.llmgateway.api.dto.ChatCompletionRequest;
import com.mani.llmgateway.observability.RequestIdFilter;
import com.mani.llmgateway.service.GatewayResult;
import com.mani.llmgateway.service.GatewayService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.UUID;
import java.util.concurrent.ExecutorService;

/**
 * The OpenAI-compatible entry point: {@code POST /v1/chat/completions}. Any
 * OpenAI SDK can point its base URL here. When {@code stream=true} the response
 * is an SSE event stream of {@code chat.completion.chunk}s; otherwise it is a
 * single JSON body. All the interesting behavior lives in {@link GatewayService}.
 */
@RestController
public class ChatController {

    private static final long SSE_TIMEOUT_MS = 120_000L;

    private final GatewayService gatewayService;
    private final ExecutorService streamExecutor;

    public ChatController(GatewayService gatewayService, ExecutorService streamExecutor) {
        this.gatewayService = gatewayService;
        this.streamExecutor = streamExecutor;
    }

    @PostMapping(value = "/v1/chat/completions", produces = {
            MediaType.APPLICATION_JSON_VALUE, MediaType.TEXT_EVENT_STREAM_VALUE})
    public Object chatCompletions(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestAttribute(value = RequestIdFilter.ATTRIBUTE, required = false) String requestId,
            @Valid @RequestBody ChatCompletionRequest request) {

        String apiKey = ApiKeys.fromAuthorization(authorization);
        String rid = requestId != null ? requestId : UUID.randomUUID().toString();

        if (request.streaming()) {
            // Enforce the limit before opening the stream so a 429 can still be returned.
            gatewayService.enforceRateLimit(apiKey);
            SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
            streamExecutor.execute(() -> gatewayService.streamInto(rid, request, emitter));
            return emitter;
        }

        GatewayResult result = gatewayService.complete(apiKey, rid, request);
        return ResponseEntity.ok().headers(metaHeaders(result)).body(result.response());
    }

    private HttpHeaders metaHeaders(GatewayResult result) {
        HttpHeaders headers = new HttpHeaders();
        headers.add("X-Gateway-Provider", result.meta().provider());
        headers.add("X-Cache", result.meta().cache());
        headers.add("X-Cost-Usd", String.format("%.6f", result.meta().costUsd()));
        headers.add("X-Latency-Ms", String.valueOf(result.meta().latencyMs()));
        if (result.response().usage() != null) {
            headers.add("X-Prompt-Tokens", String.valueOf(result.response().usage().promptTokens()));
            headers.add("X-Completion-Tokens", String.valueOf(result.response().usage().completionTokens()));
            headers.add("X-Total-Tokens", String.valueOf(result.response().usage().totalTokens()));
        }
        headers.add("X-RateLimit-Limit", String.valueOf(result.rateLimitCapacity()));
        if (result.rateLimitRemaining() != Long.MAX_VALUE) {
            headers.add("X-RateLimit-Remaining", String.valueOf(result.rateLimitRemaining()));
        }
        return headers;
    }
}
