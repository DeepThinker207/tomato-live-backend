# Development progress

Use git log -1 and git merge-base --is-ancestor HEAD '@{upstream}' to check the latest push.
Verified upstream through 2bc75ee, 28112d9 (L), 3a00625 (K), c37c976 (J), 1265574 (I), 844109d (H), d91b1c9 (G), 9c53e6d (F), fd72120 (E), da3f5c1 (D), fc7c2cd (C), 75db446 (includes f2f78c0, 430f555).

- M1 complete. JWT, roles and optional evaluator including 100 riders.
- M2 complete. Customer-scoped idempotency, paid lifecycle and transactional READY job.
- M3 complete, nearest-first GEO with a 60-second cutoff. Live Redis updates and one-minute PostgreSQL checkpoints.
- M4 complete. SKIP LOCKED claims, order then profile locks, reservations and unique assignments.
- M5 complete. SSE reads committed history each second. Only pickup ETA is possible.
- M6 complete. Raw-byte HMAC, event uniqueness and payment under an order lock.
- M7 implemented. Mocked provider tool exchange and grounded fallback. Live provider unverified.
- J ready locally. OpenAPI /docs, environment settings and Dockerfile. L docs and local smoke complete. Public smoke passed on Render.

One Spring application. PostgreSQL owns durable state, Redis owns live location.
Java 21, local PostgreSQL 5433 and Redis 6379. Tests use local services.
Post-L lock ordering: polling locks orders by UUID before profiles. Dispatch skips busy rider rows.
15 focused and 65 clean verify tests passed with zero skips. Rebuilt Docker image passed local /docs,
evaluation to delivery, SSE and support FALLBACK.
2026-12-26: Render smoke passed twice at https://tomato-live-backend-okrv.onrender.com.
Node 26 shared fetch queued support behind HTTP/2 SSE before sending headers. Tracking now uses
a dedicated HTTP/1.1 socket. Local and public streams delivered PICKED_UP and DELIVERED.
65 Maven tests and 2 Node parser tests passed. Next: rerun node --test scripts/sse.test.mjs
and the smoke script after transport changes. Live AI remains unverified.
Assessment signing value remains in older Git history. Never use it outside testing.

## 26 December - destination ETA
V7 adds optional paired coordinates. RIDER_SPEED_KMH defaults to 20. Java 21 clean verify passed 66 tests, Node passed 2, localhost smoke passed with SSE delivery seconds 600 to 200 to 0. Support used FALLBACK. Next implement support hardening and verify provider mocks. Public ETA has not been checked.

## 26 December - support
67 Maven and 2 Node tests passed. Local smoke passed. Mocked tool exchange only. Set AI_CHAT_URL, AI_MODEL and AI_API_KEY on Render to verify live AI_TOOL. Next review security and validation, then simulator. Public smoke pending.

## 26 December - defensive review
Strict JWT expiry, JSON 401, sanitized exception logs, null item and total guards. Basic retained for compatibility. Java clean verify 69 passed, Node 2 passed and localhost smoke passed. History pattern check was limited. Do not reuse the historical assessment webhook secret. Next build and test the local simulator, starting small.

## 26 December - simulator
69 Java and 4 Node tests passed. Local smoke and 4/6 expiry scenario passed. Local 100/200 delivered 200 in 57.863 s, zero failures, duplicate assignments or capacity violations observed. PostgreSQL confirmed 201 distinct completed assignments including smoke. Next measure 100/300 over two minutes, check resource use and tune dispatch.

## 26 December - dispatch performance
70 Maven tests, 2 Node tests and smoke passed. Both local 100/300 runs met the creation window and delivered all orders. See PERFORMANCE.md for checks and JVM caveats. Next rate limiting.

## 26 December - API limits
71 Maven tests, 2 Node parser tests, localhost smoke and 100/300 with quotas passed, 130.354 seconds including drain. Next route-compatible batching.

## 26 December - batching
DISPATCH_BATCHING=true checks known routes at offer time. Default off. Focused 18 and clean 74 Maven tests, Node 2 and local smoke passed. Race retry fixture now checks the deferred claim explicitly. Next surge.

## 26 December - surge
DISPATCH_SURGE=true enables a single wider search when normal supply is zero and shop demand reaches threshold. Default off. Focused 19, clean 75, Node 2 and local smoke with both flags passed. Next documentation and final checks.

## 26 December - quota test recovery
Replaced fixed sleep with bounded Redis expiry check. Focused, clean 75 Maven, Node 2 and local smoke passed. Documentation in progress. Public GET, HEAD, docs, actors, ping, order, support FALLBACK, SSE and cancellation passed. Public schema and snapshots still omit delivery ETA. No public signing secret available.

## 26 December - documentation and handoff
All nine development milestones implemented. Java 21 clean verify passed 75 with no skips. Node passed 9 including parser, simulator and docs. Local OpenAPI lists both destination fields and signed smoke passed. Next verify Render active commit and logs, then public schema and signed smoke with the current PAYMENT_WEBHOOK_SECRET. Live AI needs AI_CHAT_URL, AI_MODEL and AI_API_KEY. No assessment submitted.
