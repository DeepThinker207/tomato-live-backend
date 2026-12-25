# Development progress

Use git log -1 and git merge-base --is-ancestor HEAD '@{upstream}' to check the latest push.
Verified upstream through 844109d (H), d91b1c9 (G), 9c53e6d (F), fd72120 (E), da3f5c1 (D), fc7c2cd (C), 75db446 (includes f2f78c0, 430f555).

- M1 complete. JWT, roles and optional evaluator including 100 riders.
- M2 complete. Customer-scoped idempotency, paid lifecycle and transactional READY job.
- M3 complete, nearest-first GEO with a 60-second cutoff. Live Redis updates and one-minute PostgreSQL checkpoints.
- M4 complete. SKIP LOCKED claims, order then profile locks, reservations and unique assignments.
- M5 complete. SSE reads committed history each second. Only pickup ETA is possible.
- M6 complete. Raw-byte HMAC, event uniqueness and payment under an order lock.
- M7 pending. Grounded support and delay classification.
- J/L pending. Deployment target unconfirmed, OpenAPI, documentation and smoke test.

One Spring application. PostgreSQL owns durable state, Redis owns live location.
Java 21, local PostgreSQL 5433 and Redis 6379. Tests use local services.
I passed 21 focused and 60 clean verify tests, no skips. H HTTP smoke passed through delivery.
Tests scope replay counts by customer and backdate retries for clock skew. Use dedicated services.
Next J: deployable configuration, Docker and OpenAPI. No hosting project configured.
