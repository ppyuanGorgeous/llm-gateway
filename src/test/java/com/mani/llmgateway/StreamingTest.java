package com.mani.llmgateway;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Exercises the SSE streaming path against a real embedded server: the mock
 * provider must emit a sequence of {@code chat.completion.chunk} events and
 * terminate with {@code data: [DONE]}, reconstructing the full completion.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class StreamingTest {

    @LocalServerPort
    private int port;

    @Test
    void streamsChunksAndTerminatesWithDone() throws Exception {
        String body = """
                {"model":"gpt-4o-mini","messages":[{"role":"user","content":"stream this"}],"stream":true}
                """;

        HttpRequest request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/v1/chat/completions"))
                .header("Content-Type", "application/json")
                .header("Accept", "text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        HttpResponse<String> response = HttpClient.newHttpClient()
                .send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type").orElse(""))
                .contains("text/event-stream");

        String sse = response.body();
        assertThat(sse).contains("chat.completion.chunk");
        assertThat(sse).contains("\"role\":\"assistant\"");
        assertThat(sse).contains("[mock]");
        assertThat(sse).contains("[DONE]");
    }
}
