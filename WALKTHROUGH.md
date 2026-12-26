# 20-minute walkthrough

Open these files under `src/main/java/com/deepesh/tomatolive/`. Spend two minutes on setup, twelve on the code, four on the smoke test and two on limitations.

1. **Modular monolith** — `order/service/OrderStatusService.java`, `updateStatus`. “I kept orders, payments and dispatch in separate Java packages inside one application. When the restaurant marks an order ready, one transaction saves the change and queues the job.”
2. **JWT** — `security/config/JwtConfig.java`, `jwtDecoder`, then `security/AuthenticatedActorResolver.java`, `resolve`. “Spring verifies the signature, issuer and expiry. I look up the user from the token subject and use the database role for access checks.”
3. **Idempotency** — `order/service/OrderCreationService.java`, `createOrder`. “I lock the customer and key together. A retry gets the stored response. If the body changes under the same key, I return a conflict.”
4. **Payment** — `payment/service/PaymentWebhookSignatureVerifier.java`, `verify`, then `payment/service/PaymentWebhookService.java`, `handle`. “I check the timestamp and sign the exact request bytes. A unique event ID, the payment and the order change commit together.”
5. **Redis GEO** — `rider/location/RiderLocationStore.java`, `update`, `findNearby` and `isOnline`. “Redis lets me find nearby riders in distance order. I check when the server last heard from each rider because old coordinates can remain in the index.”
6. **Async dispatch** — `dispatch/worker/DispatchWorker.java`, `poll`, then `dispatch/service/DispatchService.java`, `processNextJob`. “The restaurant request finishes after queuing work. Workers skip locked rows, and another worker can reclaim a stale job after a crash.”
7. **Expiry** — `dispatch/service/DispatchService.java`, `processClaimedJob`. “Each offer lasts thirty seconds. The next run releases the old reservation and prioritizes riders who haven’t been offered this order yet.”
8. **Double assignment** — `dispatch/service/RiderOfferService.java`, `acceptOffer`. “I lock the order before checking the offer and current assignment. PostgreSQL also allows only one assignment for each order.”
9. **Capacity** — `rider/entity/RiderProfile.java`, `canReserve` and `activateReservation`, then `order/service/OrderStatusService.java`, `releaseAssignment`. “A pending offer holds one slot. Accepting converts the reservation into an active order. Delivery or cancellation releases the slot.”
10. **Live tracking** — `tracking/TrackingController.java`, `open` and `refresh`, then `tracking/TrackingReader.java`, `kilometers`. “I authenticate the owner and send a snapshot. The stream reads committed history every second. I estimate travel via the restaurant at twenty kilometers per hour. After pickup I use the remaining distance to the customer.”
11. **Support** — `support/SupportController.java`, `ask` and `classify`, then `support/SupportProvider.java`, `ask`. “The model can request one predefined lookup. My server checks ownership again, supplies the facts and renders the selected answer. The fallback works without a model and is labeled separately.”

For the demo, run the README smoke command and show the READY, tracking and DELIVERED checks. Open `src/test/java/com/deepesh/tomatolive/dispatch/DispatchOfferIntegrationTest.java` and show `twoOrdersRaceForLastReservationThenReleaseOnce`. Explain that a local mock verified tool calling and that the live provider remains unverified. Open the public Swagger link from README.

## Interview practice

**How do you prevent double assignment?**

RiderOfferService.acceptOffer locks the order. It checks the offer and the existing assignment. A unique database constraint allows only one assignment per order.

**What happens after an offer expires?**

DispatchService.processClaimedJob calls RiderOfferService.retainLiveOffer. It releases an expired reservation and tries another eligible rider. The old offer stays in history.

**How do you prevent capacity violations?**

I reserve a slot before showing an offer. Acceptance moves that slot to the active count. The database checks the sum. I release one slot on delivery or cancellation.

**How do location writes scale?**

RiderLocationStore.update writes the live position to Redis. I checkpoint in PostgreSQL roughly once per minute. At five-second intervals, 100 riders send about 20 pings per second.

**Why PostgreSQL for the queue?**

I can save READY and its job together. A crash cannot leave a committed READY transition without its job. Idle polling costs database queries.

**Why Redis GEO?**

RiderLocationStore.findNearby gives me riders in distance order. I still check freshness and capacity.

**Why SSE instead of WebSocket?**

The customer mainly listens. Riders already use HTTP for updates. TrackingController.refresh sends a new snapshot when facts change. Each live subscription costs database reads.

**How is ETA calculated?**

I divide straight-line distance by a configurable speed. Before pickup I include the trip to the shop. After pickup I use the fresh rider location. I show unavailable when data is missing.

**How do you prevent duplicate payments?**

PaymentWebhookService.handle checks the signed delivery and amount. A unique event ID and locked order protect the transition. A retry cannot apply the same payment twice.

**How does idempotency work?**

OrderCreationService.createOrder locks the customer and key. The same request gets the saved response. A different destination under that key gets a conflict.

**How does AI avoid inventing order status?**

SupportProvider.ask accepts one fixed tool with no arguments. The model chooses the answer focus. SupportController.render fills in the facts. If the model sends a made-up status, I use fallback.

**How would you scale to 50,000 orders per day?**

That averages about 0.58 orders per second. Lunch peaks matter more. I would measure queue age and p95 latency, add workers using the same locking rules, share tracking events across replicas, and size the database pool against peak load. I have only measured a local workload.

**How can I demonstrate the bonuses?**

Show RateLimits.bucket and the Redis expiry test. Then show RouteCompatibility.canPair and DispatchService.reserveFirst. Explain the extra distance limit and the wider search when three orders are waiting and no rider is eligible nearby.
