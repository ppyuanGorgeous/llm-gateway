# LLM Gateway

A Java 17 and Spring Boot gateway with an OpenAI-compatible chat-completions API and a browser playground. It routes requests to a deterministic mock, OpenAI, Anthropic, or a local Ollama service.

## Features

- JSON responses and Server-Sent Events through `POST /v1/chat/completions`.
- Configurable primary and fallback providers, transient-error retries, and exponential backoff with jitter.
- A bounded, in-memory exact-request cache with a configurable TTL for non-streaming responses.
- Request-based token-bucket rate limiting by caller identifier, returning HTTP 429 when exhausted.
- Token/cost accounting, request IDs, response metadata, health endpoints, and Prometheus metrics.
- A static playground for buffered and streaming requests, plus an optional Prometheus/Grafana Compose stack.

```text
HTTP / Playground -> rate limit -> response cache -> provider router
                                                   -> provider adapters
                  -> usage accounting and metrics
```

Streaming responses bypass the cache. Retries and fallback stop after the first content token has been emitted; a later provider failure ends the stream. Cache, rate-limit, and usage state are process-local and reset when the application restarts.

## Run locally

Install Java 17 or later, then run from the repository root:

```bash
bash ./mvnw spring-boot:run
```

Open **http://localhost:8090** for the playground. The default `mock` provider runs without an upstream API key.

Send a JSON request:

```bash
curl http://localhost:8090/v1/chat/completions \
  -H 'Content-Type: application/json' \
  -H 'Authorization: Bearer demo-caller' \
  -d '{"model":"mock-echo-1","messages":[{"role":"user","content":"Hello"}]}'
```

For streaming, use `curl -N` and add `"stream":true` to the JSON body. Events contain chat-completion chunks followed by `[DONE]`.

## Provider and policy configuration

Configuration lives in [application.yaml](src/main/resources/application.yaml).

| Environment variable | Purpose / default |
| --- | --- |
| `GATEWAY_ROUTER_PRIMARY` | Primary provider; `mock` |
| `GATEWAY_ROUTER_FALLBACKS` | Ordered fallback provider names |
| `GATEWAY_MAX_RETRIES` | Retries per provider; `2` |
| `GATEWAY_INITIAL_BACKOFF`, `GATEWAY_MAX_BACKOFF` | Backoff bounds; `200ms`, `2s` |
| `GATEWAY_TIMEOUT` | Upstream request timeout; `20s` |
| `GATEWAY_CACHE_ENABLED`, `GATEWAY_CACHE_TTL` | Cache switch and TTL; `true`, `5m` |
| `GATEWAY_CACHE_MAX_ENTRIES` | Cache bound; `1000` |
| `GATEWAY_RATE_LIMIT_CAPACITY` | Request burst capacity per caller; `60` |
| `GATEWAY_RATE_LIMIT_REFILL_TOKENS`, `GATEWAY_RATE_LIMIT_REFILL_PERIOD` | Bucket refill; `60`, `60s` |
| `OPENAI_API_KEY`, `OPENAI_BASE_URL`, `OPENAI_MODEL` | OpenAI connection and model |
| `ANTHROPIC_API_KEY`, `ANTHROPIC_BASE_URL`, `ANTHROPIC_MODEL` | Anthropic connection and model |
| `OLLAMA_HOST`, `OLLAMA_MODEL` | Local Ollama endpoint and model |

For example, set `GATEWAY_ROUTER_PRIMARY=openai` and supply `OPENAI_API_KEY` before starting the application. Provider keys belong to the server environment. The router skips disabled providers and can fall back to the mock when none of the configured providers are usable.

Caller `Authorization` values are opaque rate-limit identifiers, not validated authentication credentials. Requests without a value share the `anonymous` bucket. Each admission consumes one request unit, rather than a number of model tokens.

The `gateway.pricing` configuration drives estimated USD accounting. Update it for the models and prices you use; an unpriced model contributes zero configured cost. Usage may be estimated when an upstream response omits token counts.

## API entry points

| Method | Path | Purpose |
| --- | --- | --- |
| POST | `/v1/chat/completions` | Buffered JSON or SSE completion |
| GET | `/v1/providers` | Provider availability and routing roles |
| GET | `/v1/models` | Configured model IDs |
| GET | `/v1/usage` | Aggregate usage, cost, cache, and provider statistics |
| GET | `/healthz` | Lightweight gateway state |
| GET | `/actuator/health` | Spring Boot health |
| GET | `/actuator/prometheus` | Prometheus scrape endpoint |

Buffered responses include gateway metadata and headers such as `X-Gateway-Provider`, `X-Cache`, `X-Cost-Usd`, and rate-limit capacity/remaining values.

## Build, test, and observability

```bash
bash ./mvnw test
bash ./mvnw package
```

The tests cover mock completions, streaming, fallback, rate limiting, caching, and cost calculation.

To run the gateway with its monitoring stack:

```bash
docker compose up --build
```

The gateway is on port `8090`, Prometheus on `9090`, and Grafana on `3000`. The Compose gateway defaults to mock mode; pass provider settings in its environment section to use another provider. Grafana's bundled `admin`/`admin` account is a local-development default.
