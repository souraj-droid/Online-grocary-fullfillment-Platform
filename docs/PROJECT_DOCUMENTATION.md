# FreshCart — Project Documentation

## 1. Problem Statement

Traditional grocery delivery systems often face challenges in real-time inventory visibility, order consistency, scalability, secure user authentication, and service availability. A monolithic implementation couples authentication, user management, product catalog, inventory, and order processing, making the platform difficult to scale, deploy, and maintain.

FreshCart addresses these challenges using a **microservice architecture** in which authentication, users, products, inventory, orders (including cart), and the gateway are independently managed, discovered, and deployed services.

## 2. Objectives

- Build a modular e-commerce platform decomposed into independently deployable microservices.
- Provide secure JWT-based authentication with role-based access control (RBAC).
- Implement service discovery (Eureka) and API Gateway routing with load balancing.
- Guarantee distributed consistency during order placement via an inventory reservation workflow with compensating transactions (Saga pattern).
- Achieve fault tolerance using circuit breakers (Resilience4j).
- Support automated deployment through Docker Compose.
- Expose observability (Actuator) and API documentation (Swagger/OpenAPI).

## 3. Functional Requirements

| FR  | Description |
| --- | ----------- |
| FR1 | User registration and login (BCrypt + JWT) |
| FR2 | JWT-based authentication and role-based authorization |
| FR3 | Product browsing, search, category, availability, price and expiry filtering |
| FR4 | Cart management (add / view / update / remove / clear) |
| FR5 | Inventory reservation before order confirmation |
| FR6 | Order placement with automatic stock reservation |
| FR7 | Order tracking and status lifecycle |
| FR8 | Inventory restocking and low-stock / expiry reporting |
| FR9 | Admin / store-manager administrative operations |
| FR10 | Service discovery (Eureka) and gateway routing / load balancing |

## 4. Non-Functional Requirements

- **Security** — JWT validation enforced at the gateway, BCrypt hashing, RBAC, secrets externalized via environment variables, internal ports unpublished in Docker.
- **Scalability** — each service scales independently via Eureka load balancing (`lb://`).
- **Availability** — circuit breakers prevent cascading failures.
- **Maintainability** — database-per-service, small focused codebases, clear API contracts.
- **Performance** — lightweight REST/WebClient inter-service calls, pagination for product listing.
- **Fault tolerance** — Resilience4j circuit breakers with fallbacks; compensating transactions on failure.
- **Observability** — Spring Boot Actuator health/info/metrics per service.

## 5. Constraints

- Java 21, Spring Boot 3.3.13, Spring Cloud 2023.0.3.
- H2 in-memory database for local development; PostgreSQL in Docker (database-per-service).
- Services communicate over HTTP via Eureka discovery (no shared database).
- Docker Compose is the deployment mechanism for the demonstration environment.

## 6. Use Cases

- As a **customer**, I can register, log in, browse products, manage a cart, place an order, pay, and track it.
- As an **admin**, I can manage products and users.
- As a **store manager**, I can view and restock inventory and see low-stock / expiring items.

## 7. Architecture

```
                CLIENT
                  |
                  v
          +----------------+
          |  API GATEWAY   |   JWT validation + RBAC
          |    :8080       |
          +-------+--------+
                  |
                  v
            +-----------+
            |  EUREKA   |   Service Discovery
            |   :8761   |
            +-----------+
                  |
     +------------+-------------+
     |            |             |
     v            v             v
 AUTH-SERVICE  USER-SERVICE  PRODUCT-SERVICE
    :8001         :8002          :8003
                                   ^
                         ORDER-SERVICE  :8004
                              |       |
                     +--------+       +--------+
                     v                          v
              INVENTORY-SERVICE          PRODUCT-SERVICE
                    :8005                    (read)
```

**Why each service is separate:**

- **auth-service** — owns credentials and token issuance; isolated so a breach or change of identity logic does not affect the rest of the platform.
- **user-service** — manages profile data; its lifecycle differs from authentication credentials.
- **product-service** — catalog data changes are decoupled from order/inventory workloads.
- **inventory-service** — high-frequency stock read/write with optimistic locking; isolating it prevents contention with order processing.
- **order-service** — orchestrates the purchase workflow (cart, order, payment state, and inventory coordination via WebClient).
- **api-gateway** — single entry point enforcing security and routing.
- **service-registry** — enables dynamic discovery and client-side load balancing.

## 8. Service Discovery & Load Balancing

All services register with Eureka. The gateway routes use `lb://SERVICE-NAME`, which resolves registered instances and load-balances requests across them (e.g., scaling PRODUCT-SERVICE to 3 instances needs no configuration change).

## 9. JWT Security

- On login, `auth-service` issues a JWT (HMAC-SHA256) containing `sub` (email), `role`, `userId`, `iat`, `exp` (1 hour).
- The **API Gateway** validates every request (except public routes), extracts claims, enforces **centralized RBAC**, and forwards trusted identity headers (`X-User-Id`, `X-User-Role`, `X-User-Email`) to downstream services.
- Downstream services additionally enforce **defense-in-depth** checks via interceptors and propagate trusted identity on internal WebClient calls.
- Passwords are hashed with BCrypt; sessions are stateless.
- Public self-registration always creates a `CUSTOMER` — elevated roles cannot be requested (privilege-escalation prevented).
- The signing secret is externalized (`JWT_SECRET` environment variable, with a dev-only default).

## 10. API Gateway

| Path | Target | Auth |
| ---- | ------ | ---- |
| `/api/auth/**` | AUTH-SERVICE | public |
| `GET /api/products/**` | PRODUCT-SERVICE | public |
| `/api/users/**` | USER-SERVICE | ADMIN only |
| POST/PUT/DELETE `/api/products/**` | PRODUCT-SERVICE | ADMIN only |
| `/api/inventory/**` | INVENTORY-SERVICE | ADMIN / STORE_MANAGER |
| `/api/cart/**`, `/api/orders/**` | ORDER-SERVICE | any authenticated user |

All routes use `StripPrefix=1` and `lb://` URIs. CORS origins are configurable via `FRESHCART_CORS_ORIGINS`.

## 11. Database Design

| Service | DB (Docker) | Key tables |
| ------- | ----------- | ---------- |
| auth-service | authdb | auth_user |
| user-service | userdb | users |
| product-service | productdb | products |
| inventory-service | inventorydb | inventory (with optimistic-lock `@Version`) |
| order-service | orderdb | orders, order_items, cart_items |

Database-per-service decouples persistence, allowing independent scaling and schema evolution.

## 12. Order Consistency (Saga / Compensation)

1. Order service fetches product price from PRODUCT-SERVICE.
2. It reserves stock via INVENTORY-SERVICE (`reserve`).
3. Order + items are saved locally as `CREATED`, then promoted to `CONFIRMED`.
4. On any failure, previously reserved stock is **released** (compensation), so no reservation leaks.

Cancelling an order also releases reserved stock. Payments start as `PENDING` and are completed via `PUT /api/orders/{id}/pay` (simulating the payment gateway).

## 13. Testing

Implemented (run with `mvnw test` from the project root):

- **Unit tests** — `AuthServiceTest`, `ProductServiceTest`, `InventoryServiceTest`, `OrderServiceTest` (JUnit 5 + Mockito).
  Cover registration role safety, duplicate email, login, CRUD, pagination/search/filter, stock reserve/release/restock, order saga **compensation**, cancel, and payment status.
- **Integration tests** — `AuthServiceIntegrationTest`, `ProductServiceIntegrationTest`, `InventoryServiceIntegrationTest`, `OrderServiceIntegrationTest` (Spring Boot + Testcontainers PostgreSQL). Require Docker; run in CI.
- **Contract tests** — `AuthApiContractTest`, `ProductApiContractTest` (MockMvc). Lock the published JSON request/response schema, HTTP status codes, and the ADMIN-only mutation rule without Docker.

Results: **53 test methods across 10 test classes** (23 unit + 23 integration + 7 contract). Unit and contract tests run locally; integration tests run in the GitHub Actions pipeline (`./mvnw test`). Full test pyramid: **unit + integration + contract**.

Demo verification steps are documented in the root README.

## 14. DTI Concepts

See `LINKEDIN_ARTICLE.md` — the article maps FreshCart to Digital Transformation & Innovation: automation (Docker/Eureka/Gateway), real-time inventory visibility, data-driven decisions (low-stock/expiring reports), improved customer experience, resilience (circuit breakers, compensating transactions), and security (JWT, BCrypt, RBAC).

## 15. Future Enhancements

- Dedicated payment-service with payment status lifecycle.
- Event-driven order/inventory synchronisation (Kafka / RabbitMQ) with sagas.
- Prometheus + Grafana observability stack.
- API rate limiting and refresh-token rotation.
- Frontend (React) consuming the gateway.