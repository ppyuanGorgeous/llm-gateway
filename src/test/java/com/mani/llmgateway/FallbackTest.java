package com.mani.llmgateway;

import com.mani.llmgateway.api.dto.ChatCompletionRequest;
import com.mani.llmgateway.api.dto.ChatCompletionResponse;
import com.mani.llmgateway.provider.LlmProvider;
import com.mani.llmgateway.provider.ProviderException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.greaterThan;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Registers a provider named {@code failing} that always throws a retryable
 * error, configures it as the primary with {@code mock} as the fallback, and
 * asserts the request is transparently served by the fallback provider.
 */
@SpringBootTest(properties = {
        "gateway.router.primary=failing",
        "gateway.router.fallbacks[0]=mock",
        "gateway.router.max-retries=1",
        "gateway.router.initial-backoff=1ms",
        "gateway.router.max-backoff=2ms"
})
@AutoConfigureMockMvc
class FallbackTest {

    @Autowired
    private MockMvc mockMvc;

    @TestConfiguration
    static class FailingProviderConfig {
        @Bean
        LlmProvider failingProvider() {
            return new LlmProvider() {
                @Override
                public String name() {
                    return "failing";
                }

                @Override
                public boolean isEnabled() {
                    return true;
                }

                @Override
                public ChatCompletionResponse complete(ChatCompletionRequest request) {
                    throw ProviderException.retryable("simulated primary outage",
                            new RuntimeException("boom"));
                }
            };
        }
    }

    @Test
    void primaryFailureFallsBackToSecondaryProvider() throws Exception {
        mockMvc.perform(post("/v1/chat/completions")
                        .contentType(APPLICATION_JSON)
                        .content("{\"model\":\"gpt-4o-mini\",\"messages\":[{\"role\":\"user\",\"content\":\"fall back please\"}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.x_gateway.provider").value("mock"))
                .andExpect(header().string("X-Gateway-Provider", "mock"));

        mockMvc.perform(get("/v1/usage"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fallbacks", greaterThan(0)));
    }
}
