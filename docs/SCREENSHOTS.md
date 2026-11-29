# Review-1 Evidence Checklist (Screenshots)

Use this checklist to take screenshots that *prove* every rubric item during the viva / submission. Each row lists the exact URL or command and what to capture. Save them in a `screenshots/` folder alongside this file.

## Setup (all services running)

Start Eureka, then each service (or `docker compose up --build`), then:

| # | What to capture | How |
|---|-----------------|-----|
| 1 | Eureka dashboard showing all 6 services (GREEN) | Open `http://localhost:8761`. Screenshot the "Instances currently registered with Eureka" table. |
| 2 | Gateway is up | `http://localhost:8080/actuator/health` → `{"status":"UP"}` (or Eureka list incl. API-GATEWAY). |

## Authentication

| # | What to capture | How |
|---|-----------------|-----|
| 3 | Login as customer returns JWT | `POST http://localhost:8080/api/auth/login` `{"email":"raj@gmail.com","password":"123456"}` — show the `token` in response. |
| 4 | Registration forces CUSTOMER role (no escalation) | `POST /api/auth/register` with `"role":"ADMIN"` in body → response shows `"role": "CUSTOMER"`. |
| 5 | 401 without token | `GET http://localhost:8080/api/orders` (no Authorization header) → `401`. |
| 6 | 403 wrong role (RBAC) | Customer token on `POST http://localhost:8080/api/products` → `403`. |
| 7 | 403 customer on user management | Customer token on `GET http://localhost:8080/api/users` → `403`. |

## Products (public)

| # | What to capture | How |
|---|-----------------|-----|
| 8 | Product list + pagination | `GET http://localhost:8080/api/products` |
| 9 | Search / category / price | `GET /api/products/search?name=milk`, `/api/products/category/Dairy`, `/api/products/available` |
| 10 | Admin creates a product (200) | ADMIN token, `POST http://localhost:8080/api/products` |

## Cart & Orders (saga)

| # | What to capture | How |
|---|-----------------|-----|
| 11 | Add to cart | Customer token: `POST /api/cart/add` `{"userId":<id>,"productId":1,"quantity":2}` |
| 12 | View cart | `GET /api/cart/{userId}` |
| 13 | Place order → CONFIRMED, payment PENDING | `POST /api/orders` (customer token) |
| 14 | Pay order → PAID | `PUT /api/orders/{orderId}/pay` |
| 15 | Track order | `GET /api/orders/{orderId}/tracking` |
| 16 | Inventory decreased after order | Manager token: `GET /api/inventory/1` — note lower `availableQuantity`, higher `reservedQuantity`. |

## Inventory & RBAC

| # | What to capture | How |
|---|-----------------|-----|
| 17 | Restock | Manager token: `POST /api/inventory/restock` |
| 18 | Low stock / expiring | `GET /api/inventory/low-stock`, `GET /api/inventory/expiring?days=3` |
| 19 | Customer denied inventory (gateway 403) | Customer token: `GET /api/inventory/low-stock` → `403`. |

## Resilience / Observability

| # | What to capture | How |
|---|-----------------|-----|
| 20 | Circuit breaker kick-in | Stop Inventory Service, then place an order → `503 "Inventory service is currently unavailable"`. |
| 21 | Health reflects breaker state | `GET http://localhost:8004/actuator/health` → `"circuitBreaker"` health shows `DOWN`/`UP`. |
| 22 | Circuit breaker events | `GET http://localhost:8004/actuator/circuitbreakerevents` — show `CALL_NOT_PERMITTED` events. |
| 23 | Actuator health per service | `GET http://localhost:800X/actuator/health` for 8001–8005 and 8080. |
| 24 | Swagger UI | `http://localhost:8001/swagger-ui.html`, `:8003`, `:8004`, `:8005`. |

## Docker

| # | What to capture | How |
|---|-----------------|-----|
| 25 | Containers healthy | `docker compose ps` |
| 26 | Only gateway/eureka/postgres published | `docker compose ps` showing exposed ports (`8080`, `8761`, `5432` only). |

## Optional but impressive

| # | What to capture | How |
|---|-----------------|-----|
| 27 | Load balancing | Start 2–3 product-service instances (`mvnw spring-boot:run -Dserver.port=8013` etc.), hit `GET /api/products` repeatedly, show Eureka listing multiple PRODUCT-SERVICE instances. |
| 28 | Automated E2E | Run `scripts/demo.ps1` and screenshot the console output. |