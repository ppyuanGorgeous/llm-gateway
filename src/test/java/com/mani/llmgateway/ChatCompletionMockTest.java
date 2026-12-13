package com.mani.llmgateway;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThan;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end tests of the OpenAI-compatible surface over the offline mock
 * provider: the happy path, token/cost accounting, and exact-match caching.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ChatCompletionMockTest {

    @Autowired
    private MockMvc mockMvc;

    private static String chatJson(String model, String content) {
        return """
                {"model":"%s","messages":[{"role":"user","content":"%s"}]}
                """.formatted(model, content);
    }

    @Test
    void contextLoads() {
        assertThat(mockMvc).isNotNull();
    }

    @Test
    void mockProviderReturnsDeterministicCompletionWithTokensAndCost() throws Exception {
        mockMvc.perform(post("/v1/chat/completions")
                        .contentType(APPLICATION_JSON)
                        .content(chatJson("gpt-4o-mini", "hello gateway")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.object").value("chat.completion"))
                .andExpect(jsonPath("$.choices[0].message.role").value("assistant"))
                .andExpect(jsonPath("$.choices[0].message.content", containsString("[mock]")))
                .andExpect(jsonPath("$.choices[0].finish_reason").value("stop"))
                .andExpect(jsonPath("$.usage.prompt_tokens", greaterThan(0)))
                .andExpect(jsonPath("$.usage.completion_tokens", greaterThan(0)))
                .andExpect(jsonPath("$.usage.total_tokens", greaterThan(0)))
                .andExpect(jsonPath("$.x_gateway.provider").value("mock"))
                .andExpect(jsonPath("$.x_gateway.cost_usd", greaterThan(0.0)))
                .andExpect(header().string("X-Gateway-Provider", "mock"))
                .andExpect(header().string("X-Cache", "MISS"))
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(header().exists("X-Total-Tokens"));
    }

    @Test
    void identicalRequestIsServedFromCacheOnSecondCall() throws Exception {
        String payload = chatJson("gpt-4o-mini", "cache me please");

        MvcResult first = mockMvc.perform(post("/v1/chat/completions")
                        .contentType(APPLICATION_JSON).content(payload))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Cache", "MISS"))
                .andExpect(jsonPath("$.x_gateway.cache").value("MISS"))
                .andReturn();

        MvcResult second = mockMvc.perform(post("/v1/chat/completions")
                        .contentType(APPLICATION_JSON).content(payload))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Cache", "HIT"))
                .andExpect(jsonPath("$.x_gateway.cache").value("HIT"))
                .andExpect(jsonPath("$.x_gateway.cost_usd").value(0.0))
                .andReturn();

        // Same completion content is returned from cache.
        assertThat(contentOf(second)).isEqualTo(contentOf(first));
    }

    @Test
    void usageEndpointAggregatesTokensAndCost() throws Exception {
        mockMvc.perform(post("/v1/chat/completions")
                        .contentType(APPLICATION_JSON)
                        .content(chatJson("gpt-4o-mini", "count my tokens")))
                .andExpect(status().isOk());

        mockMvc.perform(get("/v1/usage"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total_requests", greaterThan(0)))
                .andExpect(jsonPath("$.total_tokens", greaterThan(0)))
                .andExpect(jsonPath("$.total_cost_usd", greaterThan(0.0)))
                .andExpect(jsonPath("$.by_model['gpt-4o-mini']").exists());
    }

    @Test
    void validationRejectsEmptyMessages() throws Exception {
        mockMvc.perform(post("/v1/chat/completions")
                        .contentType(APPLICATION_JSON)
                        .content("{\"model\":\"gpt-4o-mini\",\"messages\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.type").value("invalid_request_error"));
    }

    @Test
    void healthzReportsProviders() throws Exception {
        mockMvc.perform(get("/healthz"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"))
                .andExpect(jsonPath("$.providers.mock").value(true));
    }

    private String contentOf(MvcResult result) throws Exception {
        return com.jayway.jsonpath.JsonPath.read(
                result.getResponse().getContentAsString(), "$.choices[0].message.content");
    }
}
