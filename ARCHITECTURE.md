# Tomato Live — System Architecture

> **Project:** Tomato Live
> **Category:** Backend Engineering / Food Delivery Dispatch System
> **Architecture:** Modular Monolith
> **Language:** Java 21
> **Framework:** Spring Boot 4.2.1
> **Build Tool:** Maven
> **Project Status:** Architecture defined; implementation in progress
> **Last Updated:** December 21, 2026

---

# 1. Project Overview

## 1.1 What is Tomato Live?

Tomato Live is a backend system designed to manage food delivery operations, automate rider assignment, process payments, and provide real-time order tracking.

The system is designed around a food delivery platform operating in a single city with approximately 50,000 orders per day.

The primary objective is to assign the nearest available delivery rider to a restaurant's ready order within seconds.

The system must guarantee:

- An order must never be assigned to two riders simultaneously.
- A rider must never exceed their delivery capacity.
- Duplicate order requests must not create duplicate orders.
- Riders must be selected based on their latest location and availability.
- Orders must follow a valid lifecycle.
- Customers must receive real-time delivery updates.
- Payment webhooks must be securely verified.
- AI support must answer questions using actual application data instead of generating imaginary order information.

## 1.2 Primary Users

The application supports four roles:

| Role | Responsibility |
|---|---|
| CUSTOMER | Places orders and tracks deliveries. |
| RESTAURANT | Manages orders and updates preparation status. |
| RIDER | Receives delivery offers, accepts orders, and shares location. |
| ADMIN | Manages and monitors the platform. |

Each role has restricted access according to its responsibilities.

## 1.3 Main Functional Areas

The application is divided into the following modules:

1. Authentication and Authorization
2. Order Management
3. Payment Processing
4. Rider Management
5. Rider Location Management
6. Automated Dispatch
7. Live Order Tracking
8. AI-powered Customer Support
9. Evaluation and Testing Support

---

# 2. Technology Stack

The following technologies are planned for the project.

| Component | Technology | Purpose |
|---|---|---|
| Programming Language | Java 21 | Backend development |
| Backend Framework | Spring Boot 4.2.x | REST API and application framework |
| Build Tool | Maven | Dependency management and build |
| Security | Spring Security | Authentication and authorization |
| Authentication | JWT | Stateless API authentication |
| ORM | Hibernate | Object-relational mapping |
| Persistence | Spring Data JPA | Database operations |
| Primary Database | PostgreSQL | Persistent application data |
| Location Storage | Redis GEO | Rider geolocation and nearby searches |
| Background Processing | Spring background workers | Asynchronous dispatch |
| Durable Job Queue | PostgreSQL | Dispatch job persistence and coordination |
| Real-time Communication | Server-Sent Events (SSE) | Live order updates |
| API Documentation | OpenAPI / Swagger UI | API documentation |
| Unit Testing | JUnit 5 | Business logic testing |
| Mocking | Mockito | Dependency mocking |
| API Integration Testing | MockMvc / HTTP client | Endpoint testing |
| Integration Environment | Testcontainers | Database and Redis integration tests |
| Version Control | Git and GitHub | Source code management |
| Deployment | Cloud application hosting | Public application deployment |

### 2.1 Why Java and Spring Boot?

Java and Spring Boot provide a structured backend development environment with:

- Dependency injection.
- REST API development.
- Database transaction management.
- Spring Security.
- JPA and Hibernate.
- Scheduling and background processing.
- Testing support.

The application uses Java because it provides a familiar and maintainable development environment for implementing the project's backend requirements.

### 2.2 Why PostgreSQL?

PostgreSQL is the primary database because the application contains related entities and requires reliable transaction handling.

Examples include:

- Customers and their orders.
- Restaurants and their orders.
- Riders and their assignments.
- Payment transactions.
- Rider offers.
- Dispatch jobs.
- Order status history.

Database transactions and constraints are particularly important for preventing duplicate assignments and rider capacity violations.

### 2.3 Why Redis?

Rider locations are updated approximately every five seconds.

Saving every location ping directly into relational database tables would create unnecessary database writes.

Redis GEO provides geospatial operations that help identify nearby riders efficiently.

Redis is also used for temporary online-presence information.

### 2.4 Why Server-Sent Events?

Order tracking primarily requires server-to-client communication.

SSE allows the server to send events to connected customers without requiring the client to repeatedly poll the order endpoint.

Rider location updates enter through REST APIs, while tracking updates are delivered through SSE.

---

# 3. Architecture Style

## 3.1 Modular Monolithic Architecture

Tomato Live follows a Modular Monolithic Architecture.

All application modules run within a single Spring Boot deployment, but each module has a clearly defined responsibility.

We are not introducing multiple independently deployed microservices for this challenge.

This approach provides:

- Easier development and deployment.
- Lower infrastructure complexity.
- Centralized transaction management.
- Clear separation of business responsibilities.
- Easier debugging and testing.
- Flexibility to extract modules into separate services in the future.

## 3.2 High-Level Architecture Diagram

```mermaid
flowchart TB
    C[Customer]
    R[Restaurant]
    D[Rider]
    A[Admin]

    API[Spring Boot REST API]

    AUTH[Authentication and Authorization]
    ORDER[Order Management]
    PAYMENT[Payment Processing]
    RIDER[Rider Management]
    DISPATCH[Dispatch Management]
    TRACK[Live Tracking]
    AI[AI Support]

    QUEUE[(PostgreSQL Dispatch Jobs)]
    DB[(PostgreSQL Database)]
    REDIS[(Redis GEO and Presence)]

    WORKER[Background Dispatch Worker]
    SSE[SSE Tracking Gateway]
    LLM[AI Model Provider]

    C --> API
    R --> API
    D --> API
    A --> API

    API --> AUTH

    API --> ORDER
    API --> PAYMENT
    API --> RIDER
    API --> TRACK
    API --> AI

    ORDER --> DB
    PAYMENT --> DB
    RIDER --> DB
    DISPATCH --> DB
    TRACK --> DB

    ORDER --> QUEUE
    QUEUE --> WORKER
    WORKER --> DISPATCH

    DISPATCH --> REDIS
    DISPATCH --> DB

    RIDER --> REDIS

    TRACK --> SSE
    REDIS --> TRACK

    AI --> DB
    AI --> REDIS
    AI --> LLM
```

**Important:** The diagram represents the planned logical architecture. It does not imply that all modules have been implemented yet.

---

# 4. Project Package Structure

The application will maintain a feature-oriented package structure.

```text
src/main/java/com/deepesh/tomatolive/
│
├── TomatoLiveBackendApplication.java
│
├── security/
│   ├── config/
│   ├── jwt/
│   ├── controller/
│   ├── service/
│   └── dto/
│
├── user/
│   ├── entity/
│   ├── repository/
│   ├── service/
│   └── dto/
│
├── restaurant/
│   ├── entity/
│   ├── repository/
│   ├── service/
│   └── controller/
│
├── order/
│   ├── controller/
│   ├── entity/
│   ├── repository/
│   ├── service/
│   ├── dto/
│   ├── enums/
│   └── exception/
│
├── payment/
│   ├── controller/
│   ├── entity/
│   ├── repository/
│   ├── service/
│   ├── webhook/
│   └── dto/
│
├── rider/
│   ├── controller/
│   ├── entity/
│   ├── repository/
│   ├── service/
│   ├── location/
│   └── dto/
│
├── dispatch/
│   ├── entity/
│   ├── repository/
│   ├── service/
│   ├── worker/
│   ├── scheduler/
│   └── dto/
│
├── tracking/
│   ├── controller/
│   ├── service/
│   ├── sse/
│   └── dto/
│
├── support/
│   ├── controller/
│   ├── service/
│   ├── ai/
│   ├── tools/
│   └── dto/
│
├── evaluation/
│   ├── controller/
│   ├── service/
│   └── dto/
│
└── common/
    ├── config/
    ├── exception/
    ├── response/
    ├── enums/
    └── util/
```

### Package Responsibilities

| Package | Responsibility |
|---|---|
| security | JWT authentication and role-based access |
| user | User accounts and user information |
| restaurant | Restaurant information and operations |
| order | Order creation and lifecycle management |
| payment | Payment processing and webhook verification |
| rider | Rider profiles and location ingestion |
| dispatch | Background jobs, offers and assignments |
| tracking | Real-time order tracking and ETA |
| support | AI-powered customer support |
| evaluation | Automated evaluator test endpoints |
| common | Shared configurations, exceptions and utilities |

Controllers should handle HTTP requests and responses.

Services should contain business logic.

Repositories should handle persistence operations.

Entities should represent database records.

DTOs should define API request and response structures.

---

# 5. Database Architecture

PostgreSQL is the primary persistent storage layer.

Redis handles high-frequency location data and temporary rider availability information.

## 5.1 Planned Database Entities

### Users

Stores information about customers, restaurants, riders and administrators.

Important fields:

- id
- name
- email
- password_hash
- role
- created_at

Passwords must be stored as secure password hashes, never as plain text.

### Restaurants

Stores restaurant information.

Important fields:

- id
- name
- address
- latitude
- longitude
- active
- created_at

### Orders

Stores customer orders.

Important fields:

- id
- customer_id
- restaurant_id
- status
- payment_status
- total
- created_at
- updated_at

The order API response must always include:

- id
- status
- total

### Order Items

Stores individual items belonging to an order.

Important fields:

- id
- order_id
- item_name
- quantity
- unit_price
- subtotal

### Idempotency Records

Stores information associated with idempotent order creation requests.

Important fields:

- id
- customer_id
- idempotency_key
- request_hash
- order_id
- response_data
- created_at

A unique constraint will be applied to the appropriate customer and idempotency key combination.

### Payments

Stores payment information.

Important fields:

- id
- order_id
- amount
- status
- provider_reference
- created_at
- updated_at

### Payment Webhook Events

Stores processed webhook event information.

Important fields:

- id
- provider_event_id
- event_type
- payload_hash
- processing_status
- received_at
- processed_at

The provider event ID must be unique to prevent duplicate event processing.

### Rider Profiles

Stores rider-specific information.

Important fields:

- id
- user_id
- capacity
- active_order_count
- reserved_offer_count
- created_at

Rider last-seen and live location information will primarily be maintained in Redis.

### Rider Offers

Stores delivery offers sent to riders.

Important fields:

- id
- order_id
- rider_id
- status
- offered_at
- expires_at
- responded_at

### Order Assignments

Stores accepted rider assignments.

Important fields:

- id
- order_id
- rider_id
- assigned_at
- status

A database uniqueness constraint must prevent multiple current assignments for the same order.

### Dispatch Jobs

Stores background dispatch tasks.

Important fields:

- id
- order_id
- status
- attempts
- available_at
- locked_at
- created_at
- updated_at

### Order Status History

Stores the history of order state changes.

Important fields:

- id
- order_id
- previous_status
- new_status
- changed_by
- changed_at

This information will also help the AI support module understand why an order is delayed.

## 5.2 Database Relationship Diagram

```mermaid
erDiagram
    USERS ||--o{ ORDERS : places
    USERS ||--o| RIDER_PROFILES : has
    RESTAURANTS ||--o{ ORDERS : receives

    ORDERS ||--|{ ORDER_ITEMS : contains
    ORDERS ||--o{ PAYMENTS : has
    ORDERS ||--o{ ORDER_STATUS_HISTORY : records

    ORDERS ||--o{ RIDER_OFFERS : generates
    USERS ||--o{ RIDER_OFFERS : receives

    ORDERS ||--o| ORDER_ASSIGNMENTS : assigned
    USERS ||--o{ ORDER_ASSIGNMENTS : handles

    ORDERS ||--o{ DISPATCH_JOBS : creates
    ORDERS ||--o| IDEMPOTENCY_RECORDS : protects

    PAYMENTS ||--o{ PAYMENT_WEBHOOK_EVENTS : processes
```

This diagram represents the planned logical relationships. Actual foreign keys and cardinalities will be finalized during entity implementation.

## 5.3 What Belongs in PostgreSQL and Redis?

| Data | Storage |
|---|---|
| User accounts | PostgreSQL |
| Restaurant details | PostgreSQL |
| Orders | PostgreSQL |
| Order items | PostgreSQL |
| Payments | PostgreSQL |
| Rider offers | PostgreSQL |
| Rider assignments | PostgreSQL |
| Dispatch jobs | PostgreSQL |
| Rider latest location | Redis GEO |
| Rider last-seen timestamp | Redis |
| Temporary rider availability | Redis / PostgreSQL coordination |

The authoritative order, payment, offer and assignment records remain in PostgreSQL.

Redis must not become the only source of truth for an accepted delivery assignment.

---

# 6. Core Business Workflows

## 6.1 Order Creation Workflow

Endpoint:

`POST /api/orders`

A customer sends an order creation request with an `Idempotency-Key` header.

Processing flow:

1. Authenticate the customer.
2. Validate the request body.
3. Check the idempotency key.
4. Compare the request hash if the key already exists.
5. Create the order and its items.
6. Record the idempotency information.
7. Return the created order response.

Order creation must be transactionally consistent.

### Duplicate Request Behaviour

Consider the following situation:

A customer sends an order request, but the response is lost because of a network problem.

The customer retries the request using the same idempotency key.

The server must return the existing request result instead of creating another order.

Rules:

- Same key and same request: return the existing result.
- Same key and different request: reject with a conflict response.
- Different key: process as a new request.

The idempotency record and order creation must be coordinated using a database transaction.

## 6.2 Payment Processing Workflow

A newly created order must not be accepted by the restaurant until payment succeeds.

The payment lifecycle and delivery lifecycle are maintained separately.

The initial order can remain in a `PAYMENT_PENDING` state.

After a valid successful payment webhook, the order becomes `PLACED`.

The restaurant can then accept it.

Payment flow:

1. Order is created.
2. Payment is initiated through the mock payment integration.
3. Payment provider sends a webhook.
4. Backend verifies the webhook signature.
5. Backend checks event replay and duplicate processing.
6. Payment is marked successful.
7. Order becomes `PLACED`.
8. Restaurant can accept the order.

A failed or invalid payment event must not advance the order to an accepted state.

## 6.3 Order State Machine

Required primary order lifecycle:

```mermaid
stateDiagram-v2
    [*] --> PAYMENT_PENDING
    PAYMENT_PENDING --> PLACED: Payment successful

    PAYMENT_PENDING --> CANCELLED: Valid cancellation

    PLACED --> ACCEPTED: Restaurant accepts
    PLACED --> CANCELLED: Valid cancellation

    ACCEPTED --> READY: Food prepared
    ACCEPTED --> CANCELLED: Restaurant/Admin cancellation

    READY --> PICKED_UP: Rider picks up food
    READY --> CANCELLED: Authorized cancellation

    PICKED_UP --> DELIVERED: Delivery completed

    CANCELLED --> [*]
    DELIVERED --> [*]
```

Rules:

- Only valid transitions are allowed.
- Invalid transitions return a conflict response.
- Delivered orders cannot be moved back to earlier states.
- Cancelled orders cannot be reopened through normal status updates.
- Each transition must record its previous state, new state and actor.
- Cancellation must be role-authorized and include a reason.

Cancellation policy:

- Customers may cancel before restaurant acceptance.
- Restaurants or administrators may cancel an accepted or ready order before pickup, subject to authorization and cancellation rules.
- Normal cancellation is not permitted after pickup or delivery.

The order state machine will be enforced inside the service layer and protected with database transaction handling.

## 6.4 Rider Location Workflow

Endpoint:

`POST /api/riders/{id}/location`

Riders send GPS location updates approximately every five seconds.

Expected location information includes:

- Latitude
- Longitude

Processing flow:

1. Authenticate the rider.
2. Ensure the authenticated rider matches the requested rider ID.
3. Validate the location coordinates.
4. Update the rider's Redis GEO location.
5. Update the server-side last-seen timestamp.
6. Publish the location update for active tracking sessions.

Example Redis key design:

```text
tomato:riders:geo:{cityId}
tomato:riders:last_seen:{riderId}
```

The Redis GEO index contains the rider's latest longitude and latitude.

The last-seen timestamp determines whether the rider is online.

### Rider Offline Detection

A rider must be considered offline when no valid location ping has been received for 60 seconds.

The dispatch module must exclude offline riders from new offers.

A client-supplied timestamp must not be trusted as the authoritative last-seen time. The server records the receipt time.

## 6.5 Automated Rider Dispatch Workflow

This is the most important business component of Tomato Live.

When a restaurant marks an order as `READY`, the application creates a dispatch job.

The HTTP status update request must not perform the entire rider search and assignment workflow synchronously.

Dispatch must happen asynchronously.

### Dispatch Flow

```mermaid
flowchart TD
    A[Restaurant marks order READY]
    B[Update order status]
    C[Create dispatch job in same DB transaction]
    D[Background worker claims job]
    E[Find nearby riders using Redis GEO]
    F[Check online status]
    G[Check available capacity]
    H[Select nearest suitable rider]
    I[Create rider offer]
    J{Rider accepts within 30 seconds?}
    K[Confirm assignment]
    L[Expire offer]
    M[Release reserved capacity]
    N[Offer to next suitable rider]
    O[No rider available]

    A --> B
    B --> C
    C --> D
    D --> E
    E --> F
    F --> G
    G --> H
    H --> I
    I --> J
    J -->|Yes| K
    J -->|No| L
    L --> M
    M --> N
    N --> I
    G -->|No suitable rider| O
```

### Rider Selection

The dispatch worker will:

1. Read the latest order and restaurant location.
2. Find nearby riders using Redis GEO.
3. Remove offline riders.
4. Check rider capacity.
5. Exclude riders who already received an unsuitable or expired offer for this order.
6. Sort eligible riders by distance.
7. Offer the order to the nearest eligible rider.

The search radius should be configurable.

### Offer Timeout

A rider gets 30 seconds to accept the offer.

If the rider does not accept within the allowed time:

- The offer expires.
- Reserved capacity is released.
- The dispatch process continues with another eligible rider.

The acceptance endpoint must check the offer expiry using authoritative server/database time.

A delayed acceptance must be rejected even when the expiry scheduler has not yet processed that offer.

## 6.6 Concurrency and Assignment Safety

The dispatch system must work correctly when multiple orders and riders are processed simultaneously.

The evaluator may simulate:

- 100 riders.
- 300 orders.
- Two minutes of dispatch activity.

The expected outcome is zero double assignments.

The following safeguards are planned:

### A. Database Transactions

Critical state changes must execute inside database transactions.

### B. Row-Level Locking

Order and rider records will be locked while performing critical assignment and capacity operations.

PostgreSQL row-level locking will protect shared resources.

### C. Unique Database Constraints

The database must enforce one accepted assignment per order.

Application-level checks alone are not sufficient.

### D. Rider Capacity Reservation

A rider with capacity 2 must never be allowed to accept more than two concurrent deliveries.

Capacity accounting includes:

- Already accepted active orders.
- Pending offers with reserved capacity.

Capacity must be reserved atomically when the offer is created.

It must be released when an offer expires or is rejected.

When an offer is accepted, its reserved slot becomes an active assignment.

### E. Late Acceptance Protection

The acceptance operation must verify:

- Offer belongs to the requested rider.
- Offer belongs to the correct order.
- Offer is still pending.
- Offer has not expired.
- Order has not already been assigned.
- Rider still satisfies capacity rules.

Only then can the assignment be confirmed.

### F. Deterministic Lock Ordering

Where multiple records need locking, the service should follow a consistent lock acquisition order to reduce deadlock risk.

## 6.7 Dispatch Queue Architecture

The dispatch queue will initially use PostgreSQL rather than introducing an external message broker.

When an order transitions to `READY`, the corresponding dispatch job is inserted in the same database transaction.

This avoids a situation in which an order becomes READY but its dispatch request is lost.

Workers will claim available jobs using PostgreSQL transactions and `SELECT ... FOR UPDATE SKIP LOCKED`.

Job states:

- PENDING
- PROCESSING
- COMPLETED
- RETRY
- FAILED

The worker will retry recoverable failures.

Stale PROCESSING jobs must be recoverable after worker interruption.

An external message broker can be considered if future scale or operational requirements justify it.

---

# 7. Live Order Tracking and ETA

Endpoint:

`GET /api/orders/{id}/track`

The project will use Server-Sent Events (SSE).

SSE is selected because the primary requirement is continuous server-to-client tracking updates.

## 7.1 Tracking Workflow

1. Customer requests the tracking endpoint.
2. Backend verifies customer access to the order.
3. Backend sends the current order snapshot.
4. Rider submits location updates.
5. Tracking module receives the latest rider position.
6. ETA is recalculated.
7. Status and location events are sent to connected customers.

Example event categories:

```text
order-status
rider-location
eta-update
```

Illustrative SSE event:

```text
event: rider-location
data: {
  "order_id": "ORD-101",
  "latitude": 28.6139,
  "longitude": 77.2090,
  "updated_at": "2026-12-21T18:30:00Z"
}
```

The example values are illustrative, not actual live locations.

## 7.2 ETA Calculation

For the initial implementation, ETA will use the distance between the rider and delivery destination.

The calculation can use the Haversine distance formula.

A configurable average rider speed will be used to estimate remaining travel time.

```text
ETA in minutes =
(distance in kilometers / average speed in km/h) * 60
```

The estimate should be rounded up to a sensible number of minutes.

ETA will be recalculated when a new rider location arrives.

This is an approximate distance-based ETA, not a guarantee of road travel time. Traffic-aware routing can be added later through a routing provider.

## 7.3 Reconnection

When an SSE connection is interrupted:

- The customer reconnects to the tracking endpoint.
- The backend sends the latest order and rider snapshot.
- Subsequent updates continue through SSE.

Authorization must be checked for every tracking subscription.

---

# 8. Payment Webhook Security

Required endpoint:

`POST /api/payments/webhook`

The mock payment provider sends a signed event.

Expected JSON body:

```json
{
  "id": "evt_101",
  "type": "payment.succeeded",
  "data": {
    "order_id": "ORD-101",
    "amount": 499
  }
}
```

Required header:

```text
X-Signature: t=<unix seconds>,v1=<hex HMAC-SHA256>
```

The signature is calculated using:

```text
HMAC-SHA256(
    secret,
    "<timestamp>.<raw request body>"
)
```

Deployment must use this exact test secret:

```text
<set PAYMENT_WEBHOOK_SECRET in the runtime environment>
```

The secret must be supplied as an environment variable, never committed into Git.

## 8.1 Webhook Verification Flow

1. Read the original raw request body.
2. Extract the timestamp and signature.
3. Verify the timestamp is within the configured allowed time window.
4. Calculate HMAC-SHA256 using the configured secret.
5. Compare the supplied and calculated signatures using a constant-time comparison.
6. Check whether the event ID has already been processed.
7. Validate the event type and payment data.
8. Process the payment within a database transaction.
9. Record the webhook event.
10. Update the order to `PLACED` only after successful payment processing.

## 8.2 Replay Protection

A previously processed webhook event must not be processed again.

The database will enforce uniqueness on the provider event ID.

Invalid signatures, expired timestamps and replayed events must be rejected.

Repeated valid events should never create duplicate payment records or repeat the order transition.

The webhook implementation must verify the signature against the exact raw request bytes, not a re-serialized JSON representation.

---

# 9. AI-Powered Customer Support

Required endpoint:

`POST /api/support/ask`

The AI support module answers questions about actual customer orders and helps classify delivery delays for operations.

Example questions:

- Where is my order?
- Why is my order late?
- Has the rider picked up my food?
- What is the estimated delivery time?

## 9.1 AI Architecture

The AI support module will use tool calling.

The AI model must not independently invent order details.

Instead, it will request information through predefined backend tools.

Planned tools:

### getOrderDetails

Retrieves the actual order status, total and relevant order information.

### getOrderTimeline

Retrieves the order's recorded status transitions and timestamps.

### getLatestRiderLocation

Retrieves the latest available rider location for an assigned order.

### getOrderETA

Retrieves the latest calculated delivery estimate.

### getDelaySignals

Retrieves factual events that can explain delivery delays.

The tools will enforce customer authorization and order ownership.

The AI model will only receive information that the authenticated customer is allowed to access.

## 9.2 Grounded Answer Generation

Example:

Customer asks:

"Where is my order?"

The AI calls:

```text
getOrderDetails(orderId)
getLatestRiderLocation(orderId)
getOrderETA(orderId)
```

The response is generated using the returned information.

If no order is found, the AI must say that the order could not be found.

If rider location is unavailable, the AI must clearly state that the location is unavailable.

It must never fabricate:

- Order status.
- Rider location.
- Delivery confirmation.
- ETA.
- Restaurant preparation status.

## 9.3 Delay Reason Classification

The AI support module will also classify potential delay reasons for operations.

Example categories:

- RESTAURANT_PREPARATION_DELAY
- NO_RIDER_AVAILABLE
- RIDER_NOT_MOVING
- LOCATION_UPDATE_MISSING
- DISPATCH_TIMEOUT
- DELIVERY_DELAY
- UNKNOWN

Classification must be based on actual order history, rider data and dispatch events.

The result should contain the category, evidence and confidence where available.

AI classification is an operational aid, not an authoritative replacement for the underlying records.

## 9.4 AI Integration Safety

- Model API keys must be environment variables.
- The model must not receive unrestricted database access.
- All application data access must happen through controlled backend tools.
- Tool arguments must be validated.
- The model must not directly modify order status or payment state.
- If a tool fails, the assistant must communicate that information is unavailable.

---

# 10. API Contract

The following endpoints must preserve the exact paths and methods defined in the AccioJob brief.

In Spring Boot, route parameters will use `{id}` syntax.

## 10.1 Order APIs

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/api/orders` | Create an order |
| POST | `/api/orders/{id}/status` | Update order status |
| GET | `/api/orders/{id}` | Retrieve order details |
| GET | `/api/orders/{id}/track` | Subscribe to live tracking using SSE |

Order creation requires:

```text
Idempotency-Key
```

The response must include:

```json
{
  "id": "ORD-101",
  "status": "PLACED",
  "total": 499
}
```

The example represents a successfully paid order.

Additional response fields are permitted, but the three required fields must always be present.

## 10.2 Rider APIs

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/api/riders/{id}/location` | Submit rider GPS location |
| GET | `/api/riders/{id}/offers` | Retrieve rider offers |
| POST | `/api/riders/{id}/offers/{offerId}/accept` | Accept a delivery offer |

The offers endpoint must return this response structure:

```json
{
  "offers": [
    {
      "offer_id": "OFFER-101",
      "order_id": "ORD-101"
    }
  ]
}
```

## 10.3 Payment API

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/api/payments/webhook` | Receive and verify payment events |

The exact webhook header and payload contract must be preserved.

## 10.4 AI Support API

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/api/support/ask` | Ask order-related questions |

The answer must be grounded in actual application data retrieved through backend tools.

## 10.5 Evaluation API

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/api/eval/actors` | Generate evaluation actors and access tokens |

Request:

```json
{
  "riders": 100,
  "restaurants": 10,
  "customers": 100,
  "near": {
    "lat": 28.6139,
    "lng": 77.2090
  },
  "rider_capacity": 2
}
```

The example values are illustrative.

The evaluator endpoint must preserve the supplied request contract and return:

```json
{
  "riders": [
    {
      "id": "rider-1",
      "token": "JWT_TOKEN",
      "capacity": 2
    }
  ],
  "restaurants": [
    {
      "id": "restaurant-1",
      "token": "JWT_TOKEN"
    }
  ],
  "customers": [
    {
      "id": "customer-1",
      "token": "JWT_TOKEN"
    }
  ]
}
```

The endpoint must be controlled through an environment flag.

It must return an appropriate unavailable response when evaluation access is disabled.

Evaluation tokens must have the appropriate role claims.

---

# 11. Authentication and Authorization

The application uses Spring Security and JWT-based authentication.

Authentication identifies the current user.

Authorization determines what operations that user can perform.

## 11.1 Role Responsibilities

### CUSTOMER

- Create orders.
- View their own orders.
- Subscribe to their own order tracking.
- Ask AI support about their own orders.
- Cancel an order when cancellation rules permit.

### RESTAURANT

- View orders belonging to the restaurant.
- Accept eligible paid orders.
- Mark accepted orders as READY.
- Request authorized cancellation.

### RIDER

- Update their own location.
- View their own offers.
- Accept their own pending offers.
- Update permitted delivery statuses.

### ADMIN

- Access authorized administration operations.
- Monitor the dispatch system.
- Investigate operational problems.

## 11.2 Security Rules

- Passwords must be hashed.
- JWT must be validated on protected APIs.
- Role checks must be enforced server-side.
- A customer cannot access another customer's order.
- A rider cannot submit location updates on behalf of another rider.
- A restaurant cannot update another restaurant's orders.
- Evaluation APIs must be disabled unless explicitly enabled.
- Payment webhooks must authenticate through signature verification rather than normal customer JWT authentication.

---

# 12. Error Handling

The application will use one consistent error response format.

Planned response structure:

```json
{
  "timestamp": "2026-12-21T18:30:00Z",
  "status": 409,
  "error": "CONFLICT",
  "code": "INVALID_ORDER_TRANSITION",
  "message": "This order cannot be moved to the requested status.",
  "path": "/api/orders/ORD-101/status",
  "fieldErrors": []
}
```

HTTP status conventions:

| Status | Meaning |
|---|---|
| 200 | Successful operation |
| 201 | Resource created |
| 400 | Invalid request or validation error |
| 401 | Authentication required or invalid |
| 403 | Insufficient permissions |
| 404 | Resource not found |
| 409 | State conflict, duplicate or invalid transition |
| 429 | Rate limit exceeded |
| 500 | Unexpected server error |

All controller exceptions should be translated into this consistent format through centralized exception handling.

Sensitive implementation details must never be exposed in error messages.

---

# 13. Testing Strategy

Testing is critical because the evaluation includes live API calls and concurrent dispatch scenarios.

## 13.1 Unit Tests

JUnit 5 and Mockito will be used for isolated business logic tests.

Planned test areas:

- Order creation.
- Idempotency validation.
- Order state transitions.
- Payment signature validation.
- Webhook replay prevention.
- Rider capacity checks.
- Rider offer expiration.
- ETA calculation.
- AI tool authorization.

## 13.2 Integration Tests

Integration tests will verify interactions among:

- Spring Boot application.
- PostgreSQL.
- Redis.
- Dispatch worker.
- Payment webhook.
- SSE tracking.

Testcontainers can provide realistic PostgreSQL and Redis environments.

## 13.3 Dispatch Concurrency Tests

The most important concurrency scenarios:

1. Two workers attempt to dispatch the same order.
2. Two orders attempt to reserve the same rider's final available slot.
3. Two riders attempt to accept the same order.
4. A rider accepts an expired offer.
5. A rider accepts an offer while another dispatch operation is executing.
6. A dispatch worker fails while processing a job.
7. A previously expired offer is processed again.

Expected result:

- No duplicate accepted order assignment.
- No rider capacity violation.
- No acceptance after offer expiration.
- Recoverable jobs are not silently lost.

## 13.4 Evaluation Load Scenario

The application must be tested against the specified workload:

- 100 riders.
- 300 orders.
- Two-minute dispatch window.
- Zero double assignments.

The implementation must be measured rather than assuming it can handle the workload.

## 13.5 Simulator

A simulator may be added to:

- Generate test riders.
- Generate orders.
- Simulate rider GPS movement.
- Accept and reject offers.
- Produce concurrent dispatch activity.

The optional target is a simulator with 200 orders and 100 moving riders.

---

# 14. Deployment Architecture

The application will be deployed as one Spring Boot backend.

PostgreSQL and Redis will be provided through managed or persistent infrastructure.

## 14.1 Runtime Components

```mermaid
flowchart TD
    USER[Evaluator / API Client]
    APP[Deployed Spring Boot Application]
    DB[(PostgreSQL)]
    REDIS[(Redis)]
    AI[AI Model Provider]

    USER --> APP
    APP --> DB
    APP --> REDIS
    APP --> AI
```

The deployed application must remain accessible independently of the developer's local computer.

The live service must remain available through January 31, 2027, according to the project submission requirement.

## 14.2 Required Environment Variables

The following variables are planned:

```env
SPRING_PROFILES_ACTIVE=prod

SERVER_PORT=8080

DB_URL=
DB_USERNAME=
DB_PASSWORD=

REDIS_HOST=
REDIS_PORT=
REDIS_PASSWORD=

JWT_SECRET=

PAYMENT_WEBHOOK_SECRET=

EVAL_ENDPOINT_ENABLED=true

AI_API_KEY=
AI_MODEL=
```

Actual variable names must remain consistent between the application configuration and deployment platform.

`.env` files containing actual secrets must never be committed.

The repository should include `.env.example` with placeholders only.

The deployment must use the exact webhook test secret supplied in the challenge:

```text
<set PAYMENT_WEBHOOK_SECRET in the runtime environment>
```

## 14.3 Health and Documentation

The deployed application should expose a health-check endpoint through Spring Boot Actuator.

Required documentation locations:

- API documentation: `/docs`
- Application health check: `/actuator/health`

Swagger UI must be explicitly configured to use `/docs` if the library's default path differs.

## 14.4 Deployment Verification

Before submission, verify:

- Application starts successfully.
- Database connection works.
- Redis connection works.
- Required APIs respond correctly.
- JWT authentication works.
- Payment webhook signature verification works.
- Evaluation endpoint works when enabled.
- AI support works with deployed credentials.
- SSE connections remain functional.
- The deployed backend works from an incognito browser or external HTTP client.

---

# 15. Important Architectural Decisions and Trade-offs

## 15.1 Modular Monolith Instead of Microservices

**Decision:** Use one Spring Boot deployment with separate business modules.

**Reason:** The challenge has a short development window. A modular monolith reduces deployment complexity while preserving logical separation.

**Trade-off:** Modules share one deployment and database. Independent scaling of each module is not immediately available.

## 15.2 PostgreSQL for Durable Dispatch Jobs

**Decision:** Use a database-backed dispatch queue initially.

**Reason:** It avoids adding another external infrastructure dependency and allows dispatch job creation to be transactionally coordinated with order status changes.

**Trade-off:** A database-backed queue is not a complete replacement for a dedicated high-throughput message broker in every production system.

## 15.3 Redis GEO for Rider Locations

**Decision:** Store the latest rider coordinates in Redis GEO.

**Reason:** Rider locations arrive frequently and nearby searches are essential to dispatch.

**Trade-off:** Redis is optimized for the current location view, not for permanent historical location storage.

## 15.4 SSE Instead of WebSockets

**Decision:** Use SSE for customer tracking.

**Reason:** Tracking primarily requires one-way server-to-client updates.

**Trade-off:** SSE is not designed for bidirectional communication. WebSockets would be more suitable if extensive two-way live communication were required.

## 15.5 Distance-Based ETA

**Decision:** Initially calculate ETA using geographical distance and a configurable average speed.

**Reason:** It avoids depending on an external routing service during the initial implementation.

**Trade-off:** It cannot fully account for road networks, traffic, weather or route restrictions.

## 15.6 Tool-Based AI Support

**Decision:** AI retrieves application information through controlled tools.

**Reason:** Order status, rider location and payment information must come from real backend records.

**Trade-off:** AI answers depend on the availability of the model provider and the reliability of application tools.

---

# 16. Implementation Roadmap

Implementation will be performed incrementally.

| Milestone | Planned Work |
|---|---|
| M0 | Repository and Spring Boot initialization |
| M1 | Authentication, JWT, roles, validation and error handling |
| M2 | Order creation, idempotency and state machine |
| M3 | Rider location ingestion and Redis GEO |
| M4 | Background dispatch, offer generation and concurrency protection |
| M5 | SSE tracking and ETA calculation |
| M6 | Payment webhook verification and idempotency |
| M7 | AI customer support and delay classification |
| G1 | Dispatch concurrency integration tests |
| G2 | Order and rider simulation |
| Final | Deployment, testing and documentation |

Core mandatory requirements M1–M7 take priority over optional features.

Bonus features such as delivery batching, surge-aware assignment and rate limiting will only be attempted after mandatory functionality is working.

---

# 17. Git and Development Workflow

The repository will use incremental commits.

Each meaningful implementation milestone must be committed separately.

Example commit messages:

```text
docs: add initial system architecture

chore: initialize Spring Boot backend

feat: implement JWT authentication

feat: implement order creation API

feat: add idempotency handling

feat: implement order state machine

feat: integrate Redis GEO location storage

feat: implement asynchronous rider dispatch

feat: add rider offer acceptance

feat: implement SSE order tracking

feat: verify payment webhooks

feat: add AI-powered customer support

test: add dispatch concurrency tests

docs: update deployment and API documentation
```

Commit messages must reflect actual completed work.

The repository must remain public as required by the challenge.

Secrets, credentials and private configuration must not be included in the repository or Git history.

---

# 18. Current Implementation Status

This section distinguishes planned architecture from verified implementation.

| Component | Current Status |
|---|---|
| GitHub repository | Created |
| Initial README | Initialized |
| Architecture documentation | Initial version |
| Spring Boot project | Generated |
| Spring Boot build | Pending verification |
| Authentication | Not implemented |
| Order management | Not implemented |
| PostgreSQL integration | Not implemented |
| Redis integration | Not implemented |
| Dispatch worker | Not implemented |
| Rider location tracking | Not implemented |
| SSE | Not implemented |
| Payment webhook | Not implemented |
| AI support | Not implemented |
| Automated tests | Not implemented |
| Public deployment | Not implemented |

This table will be updated whenever a feature is implemented and tested.

A feature must not be marked as completed merely because its classes or endpoints have been created.

---

# 19. Final Objective

The goal of Tomato Live is to build a reliable backend capable of managing the complete food delivery workflow.

The most important engineering challenges are:

1. Maintaining a valid and consistent order lifecycle.
2. Preventing duplicate order creation.
3. Selecting nearby available riders.
4. Handling concurrent dispatch operations safely.
5. Enforcing rider capacity limits.
6. Processing payment webhooks securely.
7. Delivering live tracking updates.
8. Providing AI answers grounded in real application data.

The final application must be deployed, testable and documented.

Every important implementation decision must be understandable and explainable during the AI walkthrough.

**Tomato Live is being developed with a focus on backend correctness, concurrency safety, data consistency and reliable real-time operations.**