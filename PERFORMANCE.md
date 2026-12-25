# Local performance, 26 December 2026

Windows Java 21.0.2, local Docker PostgreSQL 16 and Redis 7, one dispatch worker. Run with the local signing secret and evaluation enabled.

```sh
node scripts/simulator.mjs --riders 100 --orders 300 --spread-ms 120000 --duration 180 --seed 71
```

| Build | DB creation span | Total with drain | Orders/s | Mean / p50 / p95 / p99 READY to acceptance (ms) | Peak process working set |
|---|---:|---:|---:|---|---:|
| be754e6, default JVM | 116.285 s | 130.801 s | 2.29 | 2025 / 1957 / 3258 / 4011 | 508.2 MiB |
| Reduced polling and offer reads, -Xmx192m -XX:+UseSerialGC | 117.742 s | 129.665 s | 2.31 | 1862 / 1816 / 3175 / 3575 | 478.8 MiB |

Both delivered 300/300 with zero failed requests, retries, duplicate assignments or observed capacity violations. Orders were created within two minutes. Delivery drained afterward. PostgreSQL time-window counts confirmed 300 assignment rows, 300 distinct order IDs and 300 completions per run. No over-capacity profiles or unfinished jobs remained. Database deadlock count was zero. No pool timeout was observed. These checks complement the database constraints and concurrent claim, last-slot, replay, expiry and release tests. They do not trace every intermediate state.

A separate 100/200 burst delivered 200 in 57.863 s with p95 14852 ms. Queueing is significant under bursts. The worker processes up to ten jobs per tick. Dispatch now reuses the locked order and pending offer read. Ten empty polls trigger one check every four ticks, reducing nominal idle queries from 172800 to 43200 per day at 500 ms. This can add roughly two seconds to the first dispatch and can still prevent Neon suspension. Offer validity stays 30 seconds and presence stays 60 seconds.

Baseline Redis command counters increased by 2700 GEOADD, 2700 PUBLISH and 1120 GET. Each ping also writes two strings. Full or stale riders can add sequential Redis and SQL checks. SSE rereads each subscriber's order, assignment and history every second plus location checks, so fan-out remains a scaling limit. No high-fan-out test was run.

The two runs changed JVM flags and code and differed in warmup. They cannot establish a causal speedup. Windows working set differs from container memory. Even the capped run leaves little margin against 512 MB. Trial the flags via JAVA_TOOL_OPTIONS with monitoring before adopting. No Render, Neon or Upstash resource metrics were measured and no public load was generated.
