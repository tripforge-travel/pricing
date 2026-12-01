# pricing

The price of a flight, room or car for a customer: base fare, taxes, fees and loyalty discounts. Called by
`search` (a price for every result) and `booking` (the final price). Owned by the Shopping team.
Java 21, Spring Boot 3.3.

## How it works

For each item the caller sends the item's base fare per unit, the fare's currency and the number of units
(seats for a flight, room-nights for a hotel, car-days for a car). Quotes are in the request's optional
`currency` (booking sends the booking's currency), else in `pricing.currency` (USD); fees are set in USD and
converted like the fares.

```
unitPrice = fare converted into the quote currency (currency service, only if the fare is in another currency)
base      = unitPrice × units
discount  = base × tier discount               (loyalty tier: BLUE 0%, SILVER 2%, GOLD 5%, PLATINUM 10%)
taxes     = (base − discount) × tax rate       (FLIGHT 12%, HOTEL 14%, CAR 10%)
fees      = flat service fee per item          (FLIGHT 15, HOTEL 5, CAR 10 USD)
total     = base − discount + taxes + fees     (each amount rounded half-up to cents)
```

- Calls `currency` (`GET /rates?base=<quote currency>`) for fares (or fees) set in another currency, and `loyalty`
  (`GET /tiers/{customerId}`) when a `customerId` is given. Both answers are cached in Redis through Spring Cache
  (caches `rates` and `tiers`, `spring.cache.redis.time-to-live` 10 min, keys under `pricing:cache:`).
- If loyalty cannot be reached, the quote is made without a discount (`tier: null`); a customer without a
  loyalty account (404) has tier `NONE`. If currency cannot be reached, the request fails with `502`.
- Every quote is stored in Redis (`pricing:quote:<id>`) for `pricing.quote-ttl` (30 min) so it can be read
  back with `GET /quotes/{id}`.

## API

| Method | Path | Description |
|---|---|---|
| `POST` | `/quotes` | Prices one or many items (up to 500) → `201` quote |
| `GET` | `/quotes/{id}` | A quote made in the last 30 minutes; `404` after that |

```
POST /quotes
{"customerId":"c-1","currency":"USD","items":[
  {"type":"FLIGHT","itemId":"FL00001","fare":310.50,"currency":"GBP","units":1},
  {"type":"HOTEL","itemId":"HT00012","fare":410.00,"currency":"USD","units":7}]}

201
{"id":"…","customerId":"c-1","currency":"USD","tier":"GOLD","total":…,
 "lines":[{"type":"FLIGHT","itemId":"FL00001","units":1,"fare":310.50,"fareCurrency":"GBP",
           "unitPrice":393.04,"base":393.04,"discount":39.30,"taxes":42.45,"fees":15.00,"total":411.19}, …],
 "createdAt":"…","expiresAt":"…"}
```
`type` is `FLIGHT`, `HOTEL` or `CAR`; `units` defaults to 1. Errors are RFC 7807 problem details
(`400` invalid, `422` fare currency without a rate, `502` currency unavailable).

## Configuration

| Env / property | Meaning |
|---|---|
| `CURRENCY_URL` | `http://currency.tripforge-shopping.svc.cluster.local:8080` |
| `LOYALTY_URL` | `http://loyalty.tripforge-customer.svc.cluster.local:8080` |
| `REDIS_HOST`, `REDIS_PORT` | ElastiCache (TLS on via `spring.data.redis.ssl.enabled` in `deploy/values.yaml`) |
| `REDIS_PASSWORD` | secret `tripforge/perf/pricing/redis` |
| `pricing.currency`, `pricing.quote-ttl` | quote currency, how long quotes are kept |
| `pricing.rules.<TYPE>.tax-rate`, `.fee` | taxes and fee per item type |
| `pricing.tier-discounts.<TIER>` | discount per loyalty tier; must mirror loyalty's `loyalty.tiers` (loyalty owns the tiers) |
| `spring.cache.redis.time-to-live` | how long rates and tiers are cached |

Actuator (port 8080): `health` (liveness/readiness), `info` (git commit), `env`, `prometheus`.
Logs are JSON on stdout with the trace ID from the OpenTelemetry agent.

## Build

```
mvn -B -ntp verify     # target/app.jar
```
Deployed with the platform's `tripforge-service` chart and `deploy/values.yaml` + `deploy/values-perf.yaml`.
