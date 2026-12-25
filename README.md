# Tomato Live

Customer tracking uses GET /api/orders/{id}/track with a bearer token. SSE snapshots
include pickupEtaSeconds based on straight-line distance to the restaurant at 20 km/h.
It is null without fresh coordinates or after pickup. No destination coordinates are
collected, so delivery ETA is unavailable. Reconnect after the five-minute stream timeout.

Tomato Live is a backend system for food delivery order
management, automated rider dispatch, and live delivery tracking.

## Tech Stack

- Java
- Spring Boot
- Spring Security
- PostgreSQL
- Redis
- Maven

## Core Modules

- Authentication and Authorization
- Order Management
- Payment Processing
- Rider Management
- Automated Dispatch
- Live Order Tracking
- AI-powered Customer Support

## Project Status

Initial repository setup completed.
Implementation is in progress.

## Documentation

- README.md
- ARCHITECTURE.md
