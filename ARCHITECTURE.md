# Tomato Live architecture

## Runtime

```mermaid
flowchart LR
    Actors[Customer, restaurant, rider] --> Security[Spring Security]
    Security --> Orders[Orders]
    Security --> Riders[Rider locations and offers]
    Security --> Tracking[SSE and support]
    Provider[Payment sender] --> HMAC[Payment verification]
    HMAC --> PG[(PostgreSQL)]
    Orders --> PG
    Riders --> PG
    Riders --> Redis[(Redis)]
    Worker[Scheduled dispatch] --> PG
    Worker --> Redis
    Tracking --> PG
    Tracking --> Redis
    Tracking --> AI[Optional chat provider]
```

All application modules run in one Java process. Domain packages separate responsibilities. One transaction can update order history, dispatch jobs and reservations without a distributed transaction. This simplifies deployment at the cost of scaling these modules together.

## Authentication

Spring Security verifies bearer JWT signatures, issuer and lifetime. AuthenticatedActorResolver.resolve looks up the JWT subject and uses the stored role. The existing HTTP Basic route is also supported. The application enforces resource ownership in services. Use TLS for all remote traffic. GET /, /actuator/health and documentation are public. Payment has its own HMAC check. POST /api/eval/actors is public only when EVAL_ENABLED is true. The restaurant token represents the owner while the returned restaurant ID identifies the shop.

## PostgreSQL

Flyway migrations V1 through V6 define these relationships.

```mermaid
erDiagram
    users ||--o{ restaurants : owns
    users ||--o| rider_profiles : has
    rider_profiles ||--o| rider_locations : checkpoints
    users ||--o{ orders : places
    restaurants ||--o{ orders : receives
    orders ||--|{ order_items : contains
    orders ||--o{ order_status_history : records
    orders ||--o| idempotency_records : replay
    orders ||--o{ payment_webhook_events : confirms
    orders ||--o| dispatch_jobs : queues
    orders ||--o{ rider_offers : attempts
    users ||--o{ rider_offers : receives
    orders ||--o| order_assignments : assigns
    users ||--o{ order_assignments : delivers
```

OrderCreationService.createOrder takes a PostgreSQL transaction advisory lock on the customer and key. A matching request hash returns the recorded response. A different hash conflicts. A unique customer/key constraint backs the lock. Totals use decimal arithmetic. Item names and unit prices come from the request. There is no catalog or payment capture service.

## State and payments

```text
PAYMENT_PENDING → PLACED → ACCEPTED → READY → PICKED_UP → DELIVERED
```

The signed webhook advances the first step. The restaurant advances the next two. The assigned rider performs pickup and delivery. Customer cancellation is limited to PAYMENT_PENDING or PLACED. Restaurants can also cancel ACCEPTED and READY. Cancellation needs a reason. Administrators retain privileged transitions under the state machine.

PaymentWebhookSignatureVerifier.verify checks X-Signature (t=unix-seconds,v1=hex). It feeds the decimal timestamp, dot and raw body bytes to HMAC-SHA256, then uses constant-time comparison. PaymentWebhookService.handle locks the order, validates amount and stores a unique event ID with a body hash. Matching duplicates return success, conflicting reuse fails. The payment update and PLACED history commit together. The published assessment key is for testing only.

## Redis and dispatch

| Redis key | Data |
| --- | --- |
| tomato:riders:geo:default | GEO index by rider UUID, longitude before latitude |
| tomato:riders:last_seen:{id} | Server epoch seconds |
| tomato:riders:location:{id} | Latest JSON coordinates and time |
| tomato:riders:location:channel:{id} | Pub/Sub notification channel |

Every ping updates Redis. PostgreSQL checkpoints at roughly one-minute intervals. Stale GEO entries can remain. Eligibility checks presence at lookup time. The default cutoff is 60 seconds. Latitude is restricted to the supported GEO range. Redis writes and PostgreSQL commits are separate. A fresh ping restores live data after Redis loss.

OrderStatusService.updateStatus saves READY and one unique dispatch job atomically. DispatchWorker.poll processes up to ten jobs per tick. DispatchService.processNextJob claims a row with FOR UPDATE SKIP LOCKED and commits a lease. A second transaction locks the order, verifies job ownership and checks for an existing assignment or pending offer. Abandoned PROCESSING jobs are reclaimable after 60 seconds.

Candidates come from Redis within 10 km of the restaurant, nearest first. Fresh riders with capacity who have never received this order take priority. Later rounds favor the least recently offered. No candidate means a five-second retry. A pending offer reserves capacity for 30 seconds and schedules the next check. The worker expires offers even when riders never poll. Polling and late acceptance can also expire them. History stays in PostgreSQL. A partial unique index permits only one pending offer per order.

RiderOfferService.acceptOffer reads the order ID before locking the order, rider profile and offer. It verifies ownership, status, expiry and capacity under lock. A late request returns a conflict and commits the expired state and reservation release. Acceptance changes a reservation into an active count, inserts a unique assignment and completes the job. Delivery or cancellation releases capacity under the order lock. Database checks require nonnegative counts and a combined count within capacity. Reserving during dispatch prevents two valid offers for a final slot but ties up capacity until expiry.

Polling several expired offers locks all affected orders in UUID order before updating the rider profile. Workers skip busy profiles during selection to avoid waiting on candidates in opposite distance order.

## Tracking and support

TrackingController.open checks the customer before opening SSE. TrackingReader.read uses a repeatable-read snapshot of order, assignment and history plus the last fresh Redis position. Once a second, refresh emits missed status entries followed by changed snapshots. Location pings between reads can coalesce. Heartbeats run every 15 seconds. Terminal states, errors, completion and the five-minute timeout remove subscribers. Reconnect for a new snapshot. Polling per subscriber keeps this implementation simple for small loads.

TrackingReader.read sums Haversine distances from the fresh rider position through the restaurant to the optional destination. After pickup it uses only the direct remaining leg. Divide kilometres by RIDER_SPEED_KMH (default 20) and multiply by 3600 to get seconds. Missing or stale data yields null for the affected estimate. Delivery completes at zero. Traffic, street routes and preparation time are excluded. V7 stores paired coordinates. Omitting both keeps the original serialized idempotency payload.

SupportController.ask validates customer ownership before contacting a provider. SupportProvider.ask accepts only a single get_order call with no arguments. The server binds the caller and order, checks ownership again and returns a structured snapshot with payment, assignment, position, ETA and delay evidence. There is no SQL or model-selected order ID. The second provider response selects SUMMARY, TRACKING or DELAY. The server renders sentences from the facts so generated text cannot supply status or time values. AI_TOOL means both calls completed. Missing configuration, invalid responses or network failure produce FALLBACK.

Delay classification is deterministic. Missing fresh location for an active rider gives LOCATION_UPDATE_MISSING. An expired offer on an unassigned READY order gives DISPATCH_TIMEOUT. A worker report that no eligible rider was available gives NO_RIDER_AVAILABLE. Over 20 minutes in ACCEPTED gives RESTAURANT_PREPARATION_DELAY, a heuristic. Otherwise the result is UNKNOWN. These signals describe observations, not a promised delivery deadline.
