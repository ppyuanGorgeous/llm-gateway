package com.mani.llmgateway.cost;

import com.mani.llmgateway.TestFixtures;
import com.mani.llmgateway.api.dto.Usage;
import com.mani.llmgateway.config.GatewayProperties;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class CostCalculatorTest {

    private CostCalculator calculatorWith(Map<String, GatewayProperties.ModelPrice> pricing) {
        GatewayProperties props = TestFixtures.props(
                new GatewayProperties.Cache(true, java.time.Duration.ofMinutes(5), 1000),
                new GatewayProperties.RateLimit(true, 60, 60, java.time.Duration.ofSeconds(60)),
                pricing);
        return new CostCalculator(props);
    }

    @Test
    void computesCostFromPerMillionTokenPricing() {
        CostCalculator calc = calculatorWith(Map.of(
                "gpt-4o-mini", new GatewayProperties.ModelPrice(0.15, 0.60)));

        // 1000 prompt tokens @ $0.15/1M + 500 completion tokens @ $0.60/1M
        double cost = calc.costUsd("gpt-4o-mini", Usage.of(1000, 500));

        assertThat(cost).isCloseTo(0.00015 + 0.00030, within(1e-9));
        assertThat(calc.isPriced("gpt-4o-mini")).isTrue();
    }

    @Test
    void unknownModelsCostZero() {
        CostCalculator calc = calculatorWith(Map.of());
        assertThat(calc.costUsd("mystery-model", Usage.of(1000, 1000))).isZero();
        assertThat(calc.isPriced("mystery-model")).isFalse();
    }
}
