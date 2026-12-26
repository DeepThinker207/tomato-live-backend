# Tomato Live

[Live API](https://tomato-live-backend-okrv.onrender.com) | [Swagger UI](https://tomato-live-backend-okrv.onrender.com/docs) | [Health](https://tomato-live-backend-okrv.onrender.com/actuator/health) | [Performance report](PERFORMANCE.md)

Java 21 and Spring Boot power a food delivery backend with asynchronous rider dispatch and live order tracking. [Architecture and data model](ARCHITECTURE.md).

**Live verification, 26 December 2026.** The public smoke test passed on Render build `4646bc9`. It created test actors, sent a rider location, created an order, processed a signed payment and accepted a rider offer. The customer received the initial SSE snapshot, pickup and delivery events. After the rider moved, the delivery ETA fell from 600 to 200 seconds. Support returned `AI_TOOL` for “Where is my order?” and the final order read succeeded.

**Reviewer access.** Use [Swagger UI](https://tomato-live-backend-okrv.onrender.com/docs) and the test login example under **HTTP examples** below. Each test actor gets its own bearer token. No shared password is required. The 100-rider load tests ran locally.

The Spring Boot 4.2.1 application uses PostgreSQL (version 16 locally) for orders, payment events and the dispatch queue. Redis 7 handles live rider locations. Maven, Flyway, Spring Security, JPA and Docker Compose support development and deployment.

## Run locally

Install JDK 21 and Docker with Compose. In PowerShell run the following commands from the project root.

```powershell
Copy-Item .env.example .env  # only if .env does not exist
# Fill the required settings described below before starting.
docker compose up -d postgres redis
docker compose ps
./mvnw -v
./mvnw spring-boot:run
```

Use [Swagger UI](http://localhost:8081/docs), [OpenAPI JSON](http://localhost:8081/v3/api-docs) and [health](http://localhost:8081/actuator/health). Stop the app with Ctrl+C and use `docker compose stop` to keep volumes. Compose runs the two data services. It leaves 8080 and 5432 free.

### Configuration

The app imports the local .env file. Environment variables take precedence. See [.env.example](.env.example) for all defaults.

- Set POSTGRES_DB, POSTGRES_USER and POSTGRES_PASSWORD to match your volume. Flyway applies migrations on startup. Local JDBC uses port 5433. For hosting supply JDBC_DATABASE_URL including any required TLS options and set the database user and password separately.
- PORT defaults to 8081. Set REDIS_HOST, REDIS_PORT, REDIS_USERNAME, REDIS_PASSWORD and REDIS_TLS for managed Redis. Local Redis uses localhost port 6379.
- JWT_SECRET_BASE64 needs at least 32 random bytes encoded in Base64. Generate with `openssl rand -base64 32`. Set PAYMENT_WEBHOOK_SECRET separately. Use the assessment value only for evaluation. PAYMENT_WEBHOOK_TOLERANCE_SECONDS defaults to 300.
- EVAL_ENABLED defaults to false. Enable it only for assessment or local smoke runs. Anyone can create actors when it is enabled.
- The worker normally polls every 500 ms and backs off to two seconds after ten empty polls. Configure DISPATCH_SEARCH_RADIUS_KM (10), RIDER_OFFLINE_SECONDS (60), DISPATCH_OFFER_TIMEOUT_SECONDS (30), DISPATCH_RETRY_DELAY_SECONDS (5) and DISPATCH_STALE_JOB_SECONDS (60).
- Optional AI_CHAT_URL is a full HTTPS chat completions endpoint with function calling. Set AI_MODEL and AI_API_KEY together. In Render, open the web service Environment settings and set AI_CHAT_URL to the full HTTPS endpoint such as https://generativelanguage.googleapis.com/v1beta/openai/chat/completions, AI_MODEL to a model ID supporting required tool calls, and AI_API_KEY to its secret bearer key. Save and redeploy. The provider receives the question, order ID, status history, payment, assignment and location freshness flags, ETAs and classification. Precise coordinates and rider IDs stay in the customer response. Each call has a six-second timeout. Leave unset to use deterministic support.

## Verify

Run `./mvnw clean verify` with PostgreSQL and Redis running. Use dedicated development services, stop the app first and keep the dispatch queue free of unrelated jobs. Tests run real migrations, create temporary actors, process jobs and clean up their fixtures. For a focused run use `./mvnw "-Dtest=DispatchOfferIntegrationTest" test`.

With Node 22+ and a running evaluator-enabled server, provide PAYMENT_WEBHOOK_SECRET in the shell environment. Node can load it from the local file.

```sh
node --env-file=.env scripts/smoke.mjs http://localhost:8081
```

Replace the URL with an authorized HTTPS target to test hosting. When AI is enabled the smoke test sends a support request to the configured provider. The script creates real actors and a delivered order, polls at most 40 times and leaves the data for inspection. It prints no signatures or tokens.

## HTTP examples

POST /api/eval/actors with Content-Type application/json.

```json
{"riders":2,"restaurants":1,"customers":1,"near":{"lat":28.61,"lng":77.21},"rider_capacity":2}
```

The response contains riders, restaurants and customers with IDs and tokens. Use the corresponding token as Authorization Bearer for each request. For POST /api/orders send the customer token, a unique Idempotency-Key and this JSON.

```json
{"restaurantId":"<restaurant UUID>","items":[{"itemName":"Dosa","quantity":1,"unitPrice":99}]}
```

POST /api/payments/webhook with X-Signature computed over the timestamp, a dot and the exact bytes. See [the smoke script](scripts/smoke.mjs) for signing.

```json
{"id":"<unique event>","type":"payment.succeeded","data":{"order_id":"<order UUID>","amount":99}}
```

1. Restaurant posts `{"status":"ACCEPTED"}` then `{"status":"READY"}` to /api/orders/{id}/status.
2. Rider posts `{"latitude":28.61,"longitude":77.21}` every five seconds to /api/riders/{id}/location. GET /api/riders/{id}/offers, then POST /api/riders/{id}/offers/{offerId}/accept.
3. Assigned rider posts PICKED_UP then DELIVERED to the order status endpoint.
4. Customer can GET /api/orders/{id} or GET /api/orders/{id}/track with Accept text/event-stream. Reconnect after five minutes. Include both deliveryLatitude and deliveryLongitude in the order body for delivery estimates. SSE snapshots provide pickupEtaSeconds and deliveryEtaSeconds. Unavailable estimates are null. RIDER_SPEED_KMH defaults to 20.
5. Customer can POST `{"orderId":"<order UUID>","question":"Why is it late?"}` to /api/support/ask. AI_TOOL indicates a successful provider tool exchange. FALLBACK indicates deterministic output.

## Measured results

The local 100-rider run created 300 orders in 117.742 seconds and completed delivery in 129.665 seconds including setup. READY to acceptance p50, p95 and p99 were 1.816, 3.175 and 3.575 seconds. PostgreSQL confirmed 300 distinct completed assignments. No capacity violations were observed. A later run with rate limits enabled delivered all 300 in 130.354 seconds. Batching and surge are opt-in and were exercised separately. See [test conditions and limitations](PERFORMANCE.md).

## Deployment and status

Create a Render web service from the repository's main branch, select Docker and use the root Dockerfile. Set JDBC_DATABASE_URL to the Neon JDBC connection with TLS, POSTGRES_USER and POSTGRES_PASSWORD separately. Supply REDIS_HOST, REDIS_PORT, REDIS_USERNAME, REDIS_PASSWORD and REDIS_TLS=true for Upstash. Use secret environment settings for JWT_SECRET_BASE64 and PAYMENT_WEBHOOK_SECRET. Set EVAL_ENABLED=true for assessment access. Set the health path to /actuator/health. Let Render supply PORT. Verify startup and Flyway logs before smoke testing. UptimeRobot can check HEAD on the same path.


Build with `docker build -t tomato-live-backend:local .`. The multi-stage image compiles the application and runs Java as a non-root user. Run the verification command separately before building. Configure the host to supply the runtime settings above, route HTTPS to PORT, allow SSE without buffering and probe /actuator/health. A container needs network-accessible database and Redis addresses. Inside a container, localhost refers to the container itself.

| Scope | Evidence |
| --- | --- |
| M1 JWT and evaluator, M2 orders, M6 payment | Integration tested, including 100 riders and concurrent replay |
| M3 locations and M4 dispatch | Redis GEO, expiry, reservations, assignment and capacity tested |
| M5 tracking | SSE events and pickup and delivery ETA tested |
| M7 support | Live Gemini tool call verified for order tracking. Fallback and mock provider tested separately |
| Hosting | Render with Neon PostgreSQL, Upstash Redis and UptimeRobot |

Use bearer tokens from the actor endpoint. The API checks the issuer, signature and expiry and loads roles from PostgreSQL. HTTP Basic remains available for existing clients over TLS. An invalid or expired token returns 401. Authenticated callers with insufficient permissions receive 403 or a resource-hiding 404.

Prices come from the order request for evaluator compatibility. The server checks quantities, monetary precision and total range and compares the signed payment amount against that stored total. This cannot establish the menu price. A production checkout should resolve item IDs against a restaurant catalogue and snapshot those prices.

Known limits include client-supplied prices, straight-line travel estimates, per-subscriber polling and dependence on provider quotas. Protect evaluator access outside the assessment. The assessment signing value appeared in earlier Git history and must never protect real payments.

See [architecture](ARCHITECTURE.md) for transaction boundaries and [progress](DEVELOPMENT_PROGRESS.md) for verified checkpoints.

## AI usage log

ChatGPT was used during project development and review. OpenCode implemented earlier backend modules and drafted dispatch. Codex recovered the working tree, corrected concurrency and test issues, implemented tracking, deployment configuration and support, and ran verification. Codex also implemented destination ETA, support safeguards, security checks, simulation, tuning, quotas, route pairing and surge logic, and drafted the recovery and documentation notes. The runtime AI provider is configured independently. OpenCode also assisted with SSE disconnect handling and Docker build troubleshooting. ChatGPT helped review the deployment results and update this README. During the public smoke test, Gemini selected the answer focus using the order tool. The server rendered the response from the retrieved facts.

## Local delivery simulator

Start the app with EVAL_ENABLED=true and set the same PAYMENT_WEBHOOK_SECRET in the Node process. Use a dedicated local database and Redis instance. Runs leave actors, orders and offer history in place. Use a new seed or wait for earlier riders to go offline before repeating.

```sh
node --test scripts/simulator.test.mjs scripts/sse.test.mjs
node scripts/simulator.mjs --riders 4 --orders 6 --restaurants 1 --customers 2 --expire 1 --duration 70
node scripts/simulator.mjs --riders 100 --orders 200
node scripts/simulator.mjs --riders 100 --orders 300 --spread-ms 120000 --duration 180 --seed 71
```

The default --base-url is http://localhost:8081. Keep load tests local. Other defaults are --restaurants 4, --customers 20, --capacity 2, --duration 180 (seconds including setup), --concurrency 12, --ping-ms 5000, --poll-ms 2000, --seed 42, --expire 0 and --spread-ms 0. Spread schedules submissions over the given window after actor creation. Duration caps the whole run. A deadline can leave unfinished orders. Seed controls starting coordinates and circular rider paths. IDs, signatures and scheduling vary. Pickup and delivery use short simulated waits.

Each order uses one idempotency key. A transient failure can retry creation, the same signed event or polling once. Failed request attempts and retries are separate from unique order counts. Assignment latency runs from the READY response through the acceptance response. Throughput includes setup and drain time. Expirations count deliberately skipped offers followed by a replacement. Duplicate and capacity counters track observed successful responses and cannot prove database invariants by themselves.

## API quotas

Redis atomically increments a fixed window starting with the first request. RATE_WINDOW_SECONDS defaults to 60. Per actor, RATE_SUPPORT allows 30 questions, RATE_ORDERS allows 300 creations and RATE_TRACK allows 60 SSE opens per window. RATE_EVAL allows 120 actor creation calls per anonymous peer address. Reverse proxies can share that address. Set a quota to zero to disable it. HTTP 429 includes RATE_LIMITED and Retry-After in seconds. Redis failure lets requests through. Health, payment callbacks, offer polling and location pings do not consume these quotas.

## Two-order routes

DISPATCH_BATCHING defaults to false. When enabled the worker checks the rider's existing pending offer or active assignment under the profile lock. For two known destinations both orders must be READY, pickups within 500 metres and drops within 1 km. Visiting both shops then both drops in original order may add at most 30 percent of the first direct trip and at most 1 km. The worker preserves distance ranking among eligible riders. This is an offer-time estimate. It does not enforce waypoint order after acceptance. Missing destinations use ordinary capacity dispatch. A known-destination pair cannot take a third known destination even when profile capacity is larger.

## Surge dispatch

DISPATCH_SURGE defaults to false. When the usual radius yields zero eligible riders, the worker counts uncovered READY orders at the same restaurant up to DISPATCH_SURGE_THRESHOLD (default 3, minimum 2). At threshold it searches once out to DISPATCH_SURGE_RADIUS_KM (default 15). The outer ring uses the same retry rotation, distance order, freshness, capacity and route checks. This local indicator excludes other shops and can treat temporarily locked riders as unavailable.
