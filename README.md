# FreshCart — E-commerce Microservices Platform

A production-style microservices e-commerce platform for a grocery/quick-commerce (dark store) business, built with **Spring Boot**, **Spring Cloud**, **Eureka**, **API Gateway**, **JWT Security**, **Load Balancing**, and **Resilience4j**.

## Architecture

```
                          ┌──────────────────────┐
                          │  FreshCart Client    │
                          └──────────┬───────────┘
                                     ▼
                        ┌─────────────────────────┐
                        │      API GATEWAY :8080  │
                        │  Routing • JWT • CORS   │
                        └───────────┬─────────────┘
                                    │
                     ┌──────────────┼──────────────┐
                     │              │              │
                     ▼              ▼              ▼
              ┌───────────┐  ┌───────────┐  ┌───────────┐
              │   AUTH    │  │   USER    │  │  PRODUCT  │
              │ :8001     │  │  :8002    │  │  :8003    │
              └───────────┘  └───────────┘  └─────┬─────┘
                                                  │
                     ┌────────────────────────────┘
                     ▼
              ┌───────────┐   ┌───────────┐
              │   ORDER   │──►│ INVENTORY │
              │  :8004    │   │  :8005    │
              └───────────┘   └───────────┘
                               (dark store)

                EUREKA SERVER :8761 (service discovery)
```

## Services & Ports

| Service | Port | Responsibility |
|---------|------|----------------|
| Service Registry (Eureka) | 8761 | Service discovery |
| API Gateway | 8080 | Single entry point, routing, JWT, CORS |
| Auth Service | 8001 | Register, login, JWT generation/validation |
| User Service | 8002 | Customer profile management |
| Product Service | 8003 | Catalogue, search, categories, discounts |
| Order Service | 8004 | Cart module + orders + status lifecycle |
| Inventory Service | 8005 | Stock, reservation, low-stock, expiry |

## Tech Stack

- Java 21
- Spring Boot 3.3.13
- Spring Cloud 2023.0.3 (Eureka, Gateway, LoadBalancer)
- Spring Security + JWT (jjwt 0.12.6)
- Spring Data JPA (H2 for local dev, PostgreSQL for prod)
- Resilience4j circuit breaker
- Springdoc OpenAPI / Swagger
- Spring Boot Actuator
- Docker / docker-compose

## Getting Started (local)

### Prerequisites
- JDK 21
- Maven 3.9+
- (Optional) Docker

Each project includes a Maven wrapper, so you can use `./mvnw` (or `mvnw` on Windows) instead of a global Maven install. A root aggregator pom also lets you build/test everything at once:

```
mvnw test             # compiles + runs unit, contract and Testcontainers integration tests
mvnw package          # builds every runnable JAR
```

> Integration tests need Docker. For a Docker-free local run:
> ```
> mvnw "-Dtest=*ServiceTest,*ApiContractTest" "-Dsurefire.failIfNoSpecifiedTests=false" test
> ```

## Tests

Full test pyramid — **53 test methods across 10 classes**:

| Layer | Tests | Covers |
|-------|-------|--------|
| Unit (23) | `AuthServiceTest`, `ProductServiceTest`, `InventoryServiceTest`, `OrderServiceTest` | JUnit 5 + Mockito: registration safety, CRUD, stock, saga compensation, payment |
| Integration (23) | `*ServiceIntegrationTest` | Spring Boot + Testcontainers PostgreSQL (run in CI) |
| Contract (7) | `AuthApiContractTest`, `ProductApiContractTest` | MockMvc: JSON schema, status codes, ADMIN-only mutation rule |

Run locally without Docker with the command above; see `docs/PROJECT_DOCUMENTATION.md` §13 for details.

## Documentation & Demo Aids

- `docs/PROJECT_DOCUMENTATION.md` — problem statement, FR/NFR, use cases, security, DB design, DTI.
- `docs/ARCHITECTURE.md` — architecture + JWT flow + order saga diagrams (Mermaid).
- `docs/SCREENSHOTS.md` — Review-1 evidence checklist (28 screenshots mapped to rubric items).
- `docs/LINKEDIN_ARTICLE.md` — publishable DTI article.
- `scripts/demo.ps1` — automated end-to-end demo (register, RBAC checks, cart, order, pay, tracking, inventory):
  ```
  powershell -ExecutionPolicy Bypass -File scripts\demo.ps1
  ```
- `scripts/start-all.ps1` — starts all 7 services in the correct order (Eureka first, Gateway last), one window per service:
  ```
  powershell -ExecutionPolicy Bypass -File scripts\start-all.ps1
  ```
- `scripts/stop-all.ps1` — stops everything started by start-all.ps1:
  ```
  powershell -ExecutionPolicy Bypass -File scripts\stop-all.ps1
  ```

### 1. Start Eureka

```
cd service-registry
mvnw spring-boot:run
```
http://localhost:8761

### 2. Start each service (separate terminals, in order)

```
cd auth-service      && mvnw spring-boot:run
cd user-service      && mvnw spring-boot:run
cd product-service   && mvnw spring-boot:run
cd inventory-service && mvnw spring-boot:run
cd order-service     && mvnw spring-boot:run
cd api-gateway       && mvnw spring-boot:run
```

All services register with Eureka automatically.

### 3. Everything through the Gateway

```
http://localhost:8080/api/products   # sample endpoint (gateway root / is a 404 by design)
```

## End-to-End Demo Flow

1. **Register** — public self-registration always creates a `CUSTOMER` (role cannot be chosen, preventing privilege escalation)
```
POST /api/auth/register
{
  "name": "Raj",
  "email": "raj@gmail.com",
  "password": "123456"
}
```

2. **Login** → receive JWT
```
POST /api/auth/login
{ "email": "raj@gmail.com", "password": "123456" }
```
Response includes `token`, `type`, `expiresIn`, `role`.

3. **Browse products** (public)
```
GET /api/products
GET /api/products/search?name=milk
GET /api/products/category/Dairy
GET /api/products/available
```

4. **Add to cart** (Bearer token required)
```
POST /api/cart/add
{ "userId": 3, "productId": 1, "quantity": 2 }
```

5. **View cart**
```
GET /api/cart/3
```

6. **Place order** → Order Service contacts Inventory Service to reserve stock
```
POST /api/orders
{
  "userId": 3,
  "items": [
    { "productId": 1, "quantity": 2 },
    { "productId": 4, "quantity": 1 }
  ],
  "deliveryAddress": "Vijayawada"
}
```
The order is created as `PENDING` payment.

7. **Simulate payment** (gateway simulation of the payment provider)
```
PUT /api/orders/{orderId}/pay
```

8. **Track order**
```
GET /api/orders/{orderId}/tracking
```

9. **Check inventory after ordering**
```
GET /api/inventory/1
```
Notice `availableQuantity` decreased and `reservedQuantity` increased.

10. **Inventory endpoints**
```
GET  /api/inventory/low-stock
GET  /api/inventory/expiring?days=3
POST /api/inventory/reserve
POST /api/inventory/restock
```
Inventory management endpoints require **ADMIN / STORE_MANAGER**.

## Swagger UI

Each service exposes its own docs:
```
http://localhost:8001/swagger-ui.html   (Auth)
http://localhost:8003/swagger-ui.html   (Products)
http://localhost:8004/swagger-ui.html   (Orders)
http://localhost:8005/swagger-ui.html   (Inventory)
```

## Actuator / Monitoring

Each service exposes:
```
/actuator/health
/actuator/info
/actuator/metrics
```

## Role-Based Access Control

| Role | Permissions |
|------|-------------|
| CUSTOMER | Browse products, manage cart, place orders, track orders |
| ADMIN | Create/update/delete products, manage users |
| STORE_MANAGER | Manage inventory, restock, view low-stock |

**How enforcement works (three layers):**
1. **API Gateway (centralized)** — the `JwtAuthenticationFilter` GlobalFilter validates every JWT on non-public routes, then applies **RBAC** (ADMIN for `/api/users` + product writes; ADMIN/STORE_MANAGER for `/api/inventory`; any authenticated user for cart/orders).
2. **Trusted identity propagation** — the gateway forwards `X-User-Id`, `X-User-Role`, `X-User-Email` headers; Order Service forwards them on internal WebClient calls so downstream services never trust a client-supplied `userId`.
3. **Defense-in-depth** — product/inventory/user services run `RoleCheckInterceptor`s that re-check the role header on direct calls too.

Cart and order controllers prefer the `X-User-Id` header (set from the validated JWT) over a `userId` in the request body, so a customer cannot act on another user's cart/orders.

Default seeded accounts:
```
admin@freshcart.com   / admin123     (ADMIN)
manager@freshcart.com / manager123   (STORE_MANAGER)
raj@gmail.com         / 123456       (CUSTOMER)
```

## Load Balancing Demo

Start multiple instances of Product Service with different ports (each already has `spring.application.name: PRODUCT-SERVICE`):
```
mvnw spring-boot:run
mvnw spring-boot:run -Dspring-boot.run.arguments=--server.port=8013
mvnw spring-boot:run -Dspring-boot.run.arguments=--server.port=8023
```
Eureka shows all instances. The Gateway load-balances requests across them via Spring Cloud LoadBalancer.

## Resilience

If Inventory Service is down when you place an order, the circuit breaker kicks in and returns:
```json
{
  "status": 503,
  "message": "Inventory service is currently unavailable. Please try again."
}
```

**Distributed consistency (Saga / compensating transaction):** if order creation fails after stock was reserved, the reserved stock is automatically released (compensation). Cancelling an order also releases its reserved stock.

## Security Notes

- JWT signing secret and CORS origins are externalized as environment variables: `JWT_SECRET`, `FRESHCART_CORS_ORIGINS` (dev-only defaults provided). Override both in any deployed environment — the embedded values are for local demo only.
- In Docker, only the Gateway (8080) and Eureka dashboard (8761) are published to the host; business service ports (8001–8005) are **internal** so clients cannot bypass the gateway. Direct access to those ports is possible only in local (non-Docker) development.
- Passwords are BCrypt-hashed; sessions are stateless.

## Docker

```
docker compose up --build
```
This starts the full ecosystem (PostgreSQL, Eureka, Gateway, all services) with healthchecks and automatic registration. Use `docker compose ps` to verify healthy containers.

## Project Structure

```
FreshCart/
├── pom.xml                  # root aggregator (build/test everything with mvnw)
├── mvnw / mvnw.cmd          # root Maven wrapper
├── service-registry/
├── api-gateway/
├── auth-service/
├── user-service/
├── product-service/
├── order-service/
├── inventory-service/
├── docs/
│   ├── PROJECT_DOCUMENTATION.md
│   ├── ARCHITECTURE.md
│   ├── SCREENSHOTS.md
│   └── LINKEDIN_ARTICLE.md
├── scripts/
│   └── demo.ps1             # automated end-to-end demo
├── docker-compose.yml
└── README.md
```
Each service folder has its own `pom.xml`, `Dockerfile`, `.dockerignore`, and `mvnw` wrapper.
