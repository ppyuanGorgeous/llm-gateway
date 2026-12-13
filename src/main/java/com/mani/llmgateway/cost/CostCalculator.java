package com.mani.llmgateway.cost;

import com.mani.llmgateway.api.dto.Usage;
import com.mani.llmgateway.config.GatewayProperties;
import org.springframework.stereotype.Component;

/**
 * Turns token counts into an estimated USD cost using the per-model prices in
 * {@code gateway.pricing.*} (USD per 1,000,000 tokens, the OpenAI convention).
 * Unknown models cost {@code 0} and are simply not billed, which keeps the mock
 * path honest while still letting you price real models realistically.
 */
@Component
public class CostCalculator {

    private static final double TOKENS_PER_UNIT = 1_000_000.0;

    private final GatewayProperties props;

    public CostCalculator(GatewayProperties props) {
        this.props = props;
    }

    public double costUsd(String model, Usage usage) {
        if (usage == null) {
            return 0.0;
        }
        GatewayProperties.ModelPrice price = props.pricing().get(model);
        if (price == null) {
            return 0.0;
        }
        return usage.promptTokens() / TOKENS_PER_UNIT * price.input()
                + usage.completionTokens() / TOKENS_PER_UNIT * price.output();
    }

    public boolean isPriced(String model) {
        return props.pricing().containsKey(model);
    }
}
