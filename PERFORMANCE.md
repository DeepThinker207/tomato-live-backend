# Performance Evaluation

## Test Environment

Local measurements from 26 December 2026 used Windows, Java 21.0.2, Docker PostgreSQL 16 and Redis 7, and one dispatch worker. No public load was generated. No Render, Neon or Upstash resource metrics were measured.

## Workload and Methodology

The simulator scheduled 300 orders across two minutes with 100 riders. The database creation span covers the first through last order creation. Total time and throughput include setup and the time to finish outstanding deliveries. Dispatch latency measures elapsed time from the READY response to the acceptance response.

## Reproduction Commands

Follow the [local setup](README.md) with dedicated data services and EVAL_ENABLED=true. Use Node 22+ and supply the same local PAYMENT_WEBHOOK_SECRET in the shell. The simulator leaves test data in place.

```sh
node scripts/simulator.mjs --riders 100 --orders 300 --spread-ms 120000 --duration 180 --seed 71
```

## Benchmark Results

| Local run | DB creation span | Total with drain | Orders/s | Delivered |
|---|---:|---:|---:|---:|
| A (be754e6, default JVM) | 116.285 s | 130.801 s | 2.29 | 300/300 |
| B (reduced polling and offer reads, `-Xmx192m -XX:+UseSerialGC`) | 117.742 s | 129.665 s | 2.31 | 300/300 |

Both runs created all orders within two minutes. A separate run with rate limits enabled delivered 300/300 in 130.354 seconds including drain.

## Dispatch Latency

| Run | Mean (ms) | p50 (ms) | p95 (ms) | p99 (ms) |
|---|---:|---:|---:|---:|
| A | 2025 | 1957 | 3258 | 4011 |
| B | 1862 | 1816 | 3175 | 3575 |

A separate burst with 100 riders and 200 orders delivered all 200 in 57.863 s. Its p95 dispatch latency was 14852 ms.

## Correctness Observations

Runs A and B recorded zero failed requests, retries, duplicate assignments or observed capacity violations. PostgreSQL time-window counts confirmed 300 assignment rows, 300 distinct order IDs and 300 completions per run. No over-capacity profiles or unfinished jobs remained. Database deadlock count was zero. No pool timeout was observed. These checks complement the database constraints and concurrent claim, last-slot, replay, expiry and release tests. They do not trace every intermediate state.

## Resource Usage

Peak process working set was 508.2 MiB in run A and 478.8 MiB in run B. Windows working set differs from container memory. Even the capped run leaves little margin against 512 MB. Heap and collector settings supplied via JAVA_TOOL_OPTIONS need validation under container monitoring.

Baseline Redis command counters increased by 2700 GEOADD, 2700 PUBLISH and 1120 GET. Each ping also writes two strings.

## Bottlenecks

Burst traffic can queue behind the worker, which processes up to ten jobs per tick. Dispatch reuses the locked order and pending offer read. Full or stale riders can add sequential Redis and SQL checks.

After ten empty polls the worker checks every fourth tick. At 500 ms, nominal idle queries fall from 172800 to 43200 per day. This can add roughly two seconds to the first dispatch and can still prevent Neon suspension. Offer validity stays 30 seconds and presence stays 60 seconds.

## Limitations and Scaling Considerations

The two runs changed JVM flags and code and differed in warmup. They cannot establish a causal speedup or predict hosted performance.

SSE rereads each subscriber's order, assignment and history on each refresh, with location checks for active riders. The one-second delay between passes makes fan-out a scaling concern. No high-fan-out test was run.
