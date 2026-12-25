# Development progress

Use git log -1 and git merge-base --is-ancestor HEAD '@{upstream}' to check the latest push.
Verified upstream through 28112d9 (L), 3a00625 (K), c37c976 (J), 1265574 (I), 844109d (H), d91b1c9 (G), 9c53e6d (F), fd72120 (E), da3f5c1 (D), fc7c2cd (C), 75db446 (includes f2f78c0, 430f555).

- M1 complete. JWT, roles and optional evaluator including 100 riders.
- M2 complete. Customer-scoped idempotency, paid lifecycle and transactional READY job.
- M3 complete, nearest-first GEO with a 60-second cutoff. Live Redis updates and one-minute PostgreSQL checkpoints.
- M4 complete. SKIP LOCKED claims, order then profile locks, reservations and unique assignments.
- M5 complete. SSE reads committed history each second. Only pickup ETA is possible.
- M6 complete. Raw-byte HMAC, event uniqueness and payment under an order lock.
- M7 implemented. Mocked provider tool exchange and grounded fallback. Live provider unverified.
- J ready locally. OpenAPI /docs, environment settings and Dockerfile. L docs and local smoke complete. Public smoke pending.

One Spring application. PostgreSQL owns durable state, Redis owns live location.
Java 21, local PostgreSQL 5433 and Redis 6379. Tests use local services.
Post-L lock ordering: polling locks orders by UUID before profiles. Dispatch skips busy rider rows.
15 focused and 65 clean verify tests passed with zero skips. Rebuilt Docker image passed local /docs,
evaluation to delivery, SSE and support FALLBACK. No live provider or authorized host configured.
Next: configure an authorized host with PostgreSQL, Redis, runtime keys and evaluation flag,
then run scripts/smoke.mjs against HTTPS. Set AI_CHAT_URL, AI_MODEL and AI_API_KEY for AI_TOOL.
Assessment signing value remains in older Git history. Never use it outside testing.
