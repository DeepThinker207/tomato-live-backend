# Development progress

Use git log -1 and git merge-base --is-ancestor HEAD '@{upstream}' to check the latest push.
Verified upstream through 9c53e6d (F), fd72120 (E), da3f5c1 (D), fc7c2cd (C), 75db446 (includes f2f78c0, 430f555).

- M1 complete. JWT, roles and optional evaluator including 100 riders.
- M2 complete. Customer-scoped idempotency, paid lifecycle and transactional READY job.
- M3 complete, nearest-first GEO with a 60-second cutoff. Live Redis updates and one-minute PostgreSQL checkpoints.
- M4 partial. F worker, reservation, acceptance and expiry baseline. G rotates expired offers. H races pending.
- M5 pending. SSE and ETA.
- M6 complete. Raw-byte HMAC, event uniqueness and payment under an order lock.
- M7 pending. Grounded support and delay classification.
- J/L pending. Deployment target unconfirmed, OpenAPI, documentation and smoke test.

One Spring application. PostgreSQL owns durable state, Redis owns live location.
Java 21, local PostgreSQL 5433 and Redis 6379. Tests use local services.
G passed 11 focused and 57 clean verify tests without skips. V5 retains the one-pending-offer index.
Next H: race for the last slot, test late acceptance versus redispatch and smoke the live server.
