# Development progress

Use git log -1 and git merge-base --is-ancestor HEAD '@{upstream}' to check the latest push.
Verified upstream through fc7c2cd (C), 75db446 (includes f2f78c0, 430f555).

- M1 complete. JWT, roles and optional evaluator including 100 riders.
- M2 complete. Customer-scoped idempotency, paid lifecycle and transactional READY job.
- M3 ingestion complete. Live Redis updates and one-minute PostgreSQL checkpoints.
- M4 in working tree. OpenCode worker, expiry, reservations and acceptance need verification and commits.
- M5 pending. SSE and ETA.
- M6 complete. Raw-byte HMAC, event uniqueness and payment under an order lock.
- M7 pending. Grounded support and delay classification.
- J/L pending. Deployment target unconfirmed, OpenAPI, documentation and smoke test.

One Spring application. PostgreSQL owns durable state, Redis owns live location.
Java 21, local PostgreSQL 5433 and Redis 6379. Tests use local services.
Recovery ran 53 tests with four dispatch failures. Working tree fixes include expiry rollback,
stale JPA reads, offer history filtering and deterministic test ownership.
D passed 9 focused and 54 clean verify tests with dispatch changes. No skips.
Next E: sort GEO distances and verify the offline boundary and fresh recovery.
