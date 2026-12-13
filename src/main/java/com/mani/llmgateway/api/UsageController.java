package com.mani.llmgateway.api;

import com.mani.llmgateway.cost.UsageSnapshot;
import com.mani.llmgateway.cost.UsageTracker;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Cost & token accounting endpoint: {@code GET /v1/usage} returns live aggregates
 * (requests, tokens, USD cost, cache hit ratio, estimated cost saved, and
 * per-model / per-provider breakdowns). The same figures are also exported as
 * Prometheus metrics; this endpoint is the human-friendly view.
 */
@RestController
public class UsageController {

    private final UsageTracker usageTracker;

    public UsageController(UsageTracker usageTracker) {
        this.usageTracker = usageTracker;
    }

    @GetMapping({"/v1/usage", "/admin/usage"})
    public UsageSnapshot usage() {
        return usageTracker.snapshot();
    }
}
