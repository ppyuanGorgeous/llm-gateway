package com.mani.llmgateway;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies the per-API-key token bucket: with a burst capacity of 2 and no
 * refill during the test, the third request from the same key is rejected with
 * HTTP 429 and a {@code Retry-After} header.
 */
@SpringBootTest(properties = {
        "gateway.rate-limit.capacity=2",
        "gateway.rate-limit.refill-tokens=1",
        "gateway.rate-limit.refill-period=1h"
})
@AutoConfigureMockMvc
class RateLimitTest {

    @Autowired
    private MockMvc mockMvc;

    private static final String PAYLOAD =
            "{\"model\":\"gpt-4o-mini\",\"messages\":[{\"role\":\"user\",\"content\":\"limit me\"}]}";

    @Test
    void thirdRequestFromSameKeyIsRateLimited() throws Exception {
        String key = "Bearer rate-limit-test-key";

        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/v1/chat/completions")
                            .header(HttpHeaders.AUTHORIZATION, key)
                            .contentType(APPLICATION_JSON).content(PAYLOAD))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(post("/v1/chat/completions")
                        .header(HttpHeaders.AUTHORIZATION, key)
                        .contentType(APPLICATION_JSON).content(PAYLOAD))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.error.type").value("rate_limit_error"));
    }
}
