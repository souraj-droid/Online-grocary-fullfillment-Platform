# FreshCart — Architecture

## 1. System Overview

```
                CLIENT
                  |
                  v
          +----------------+
          |  API GATEWAY   |
          |  JWT + RBAC    |  :8080
          +-------+--------+
                  |
                  v
          +----------------+
          |   EUREKA       |  :8761  (service discovery / registration)
          +---+--------+---+
              |        |
      +-------+        +----------+
      |                           |
      v                           v
 AUTH-SERVICE  USER-SERVICE  PRODUCT-SERVICE
   :8001          :8002          :8003
                                   ^
                                   |
                          ORDER-SERVICE  :8004
                             /     \
                            v       v
                  INVENTORY-SERVICE  PRODUCT-SERVICE (read)
                       :8005
```

Every business service registers with Eureka and is reached through the Gateway via `lb://SERVICE-NAME` (load-balanced across instances).

## 2. Services

| Service | Port | Responsibility |
|----------|------|----------------|
| service-registry | 8761 | Eureka server (discovery) |
| api-gateway | 8080 | Routing, JWT validation, central RBAC, CORS |
| auth-service | 8001 | Register, login, issue/validate JWT (BCrypt) |
| user-service | 8002 | Admin-managed customer profiles |
| product-service | 8003 | Product catalogue, search, discounts, expiry |
| order-service | 8004 | Cart module, orders, payment state, saga orchestration |
| inventory-service | 8005 | Stock, reservation, restock, low-stock/expiry reporting |

## 3. JWT Authentication & Authorization Flow

```mermaid
sequenceDiagram
    participant C as Client
    participant G as API Gateway
    participant A as Auth Service
    participant S as Business Service

    C->>A: POST /api/auth/login (email, password)
    A-->>C: JWT {email, role, userId, exp}
    C->>G: GET /api/orders (Authorization: Bearer JWT)
    G->>G: Validate signature + expiry (401 if invalid)
    G->>G: RBAC check on path+method (403 if role not allowed)
    G->>S: forward with X-User-Email, X-User-Role, X-User-Id
    S->>S: defense-in-depth role checks (interceptors)
    S-->>G: response
    G-->>C: response
```

Public routes (no token): `/api/auth/**`, `GET /api/products/**`, `OPTIONS`.

## 4. Order Placement (Saga / Compensating Transaction)

```mermaid
sequenceDiagram
    participant C as Client
    participant O as Order Service
    participant P as Product Service
    participant I as Inventory Service

    C->>O: POST /api/orders
    loop for each item
        O->>P: GET product {id} (price)
        O->>I: POST /inventory/reserve
    end
    O->>O: save order (CREATED, payment=PENDING)
    O->>O: promote to CONFIRMED
    O-->>C: order response
    Note over O,I: On ANY failure -> release previously reserved stock (compensation)
```

Cancelling an order also releases its reserved stock back to `available`.

## 5. Security Layers

1. **Gateway (edge)**: JWT validation + centralized role-based access control.
2. **Trust propagation**: identity headers (`X-User-Id`, `X-User-Role`) forwarded and re-propagated by Order Service on internal calls.
3. **Defense-in-depth**: product / inventory / user services re-check the role header in interceptors.

| Path | Allowed |
|------|---------|
| `/api/users/**` | ADMIN |
| POST/PUT/DELETE `/api/products/**` | ADMIN |
| `/api/inventory/**` | ADMIN, STORE_MANAGER |
| `/api/cart/**`, `/api/orders/**` | any authenticated user |

## 6. Database-Per-Service

| Service | DB (Docker) | Entities |
|----------|-------------|----------|
| auth-service | authdb | auth_user |
| user-service | userdb | users |
| product-service | productdb | products |
| inventory-service | inventorydb | inventory (@Version optimistic lock) |
| order-service | orderdb | orders, order_items, cart_items |

Services never share a database — they communicate only over HTTP via discovery, enabling independent scaling and schema evolution.

## 7. Resilience & Observability

- Resilience4j circuit breakers on `P`/`I`-service calls (`registerHealthIndicator: true`).
- `/actuator/health` reflects circuit-breaker state (flips `DOWN` under failure).
- `/actuator/metrics`, `/actuator/circuitbreakerevents` exposed on Order Service.
- Health-aware `docker-compose` (postgres `pg_isready`, services via TCP probes).