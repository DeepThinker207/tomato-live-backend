# Development progress

Use git log -1 and git merge-base --is-ancestor HEAD '@{upstream}' to check the latest push.
Verified upstream through d91b1c9 (G), 9c53e6d (F), fd72120 (E), da3f5c1 (D), fc7c2cd (C), 75db446 (includes f2f78c0, 430f555).

- M1 complete. JWT, roles and optional evaluator including 100 riders.
- M2 complete. Customer-scoped idempotency, paid lifecycle and transactional READY job.
- M3 complete, nearest-first GEO with a 60-second cutoff. Live Redis updates and one-minute PostgreSQL checkpoints.
- M4 complete. SKIP LOCKED claims, order then profile locks, reservations and unique assignments.
- M5 pending. SSE and ETA.
- M6 complete. Raw-byte HMAC, event uniqueness and payment under an order lock.
- M7 pending. Grounded support and delay classification.
- J/L pending. Deployment target unconfirmed, OpenAPI, documentation and smoke test.

One Spring application. PostgreSQL owns durable state, Redis owns live location.
Java 21, local PostgreSQL 5433 and Redis 6379. Tests use local services.
H passed 20 focused and 59 clean verify tests, no skips. Local Java jar smoke passed through DELIVERED.
Assessment key previously exposed in docs. Use separate private values outside evaluation.
Next I: track customer-owned orders with SSE and estimate pickup from rider and restaurant coordinates.
