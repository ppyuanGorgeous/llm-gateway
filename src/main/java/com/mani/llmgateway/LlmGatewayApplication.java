package com.mani.llmgateway;

import com.mani.llmgateway.config.GatewayProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * Entry point for the LLM Gateway.
 *
 * <p>A small, provider-agnostic proxy that speaks the OpenAI chat-completions
 * protocol and adds the cross-cutting concerns an AI platform needs in front of
 * model providers: routing with fallback, caching, rate limiting, cost/token
 * accounting, and Prometheus metrics. It runs out of the box against an offline
 * {@code mock} provider so it needs zero API keys to demo.
 */
@SpringBootApplication
@EnableConfigurationProperties(GatewayProperties.class)
public class LlmGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(LlmGatewayApplication.class, args);
    }
}
