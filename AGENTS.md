# AGENTS.md — Home Energy Tracker

This file provides instructions for AI agents (Claude Code, Copilot, etc.) working in this repository.

---

## Project Overview

**Home Energy Tracker (HET)** is a microservices-based system that ingests IoT device energy consumption data, aggregates it, fires threshold alerts, and provides AI-powered energy-saving insights.

All services are Spring Boot 4.1.0 / Java 21, built with Maven. Infrastructure is orchestrated via Docker Compose.

---

## Repository Layout

```
home-energy-tracker/
├── api-gateway/        # Port 9000 — OAuth2 gateway, routing, circuit breakers
├── user-service/       # Port 8080 — User CRUD (MySQL)
├── device-service/     # Port 8081 — Device CRUD, validates users via REST (MySQL)
├── ingestion-service/  # Port 8082 — Receives energy readings → Kafka
├── usage-service/      # Port 8083 — Kafka consumer → InfluxDB, threshold eval → Kafka
├── alert-service/      # Port 8084 — Kafka consumer → email via Mailpit (MySQL)
├── insight-service/    # Port 8085 — Usage history + Google GenAI insights
├── docker/             # Infrastructure configs (MySQL init, Prometheus, Grafana, Keycloak)
└── docker-compose.yml  # Full infra stack
```

---

## Microservice Responsibilities

| Service | Role | Databases | Messaging |
|---------|------|-----------|-----------|
| api-gateway | Routing, JWT validation (Keycloak), circuit breakers | — | — |
| user-service | User accounts & profiles | MySQL `user_db` | — |
| device-service | IoT device registry | MySQL `device_db` | — |
| ingestion-service | Receives POST readings, publishes events | — | Producer: `energy-usage` |
| usage-service | Stores time-series, aggregates per-user, fires alerts | InfluxDB `usage-bucket` | Consumer: `energy-usage` · Producer: `energy-alerts` |
| alert-service | Emails users when thresholds are exceeded | MySQL `alert_db` | Consumer: `energy-alerts` |
| insight-service | AI tips via Spring AI + Google GenAI | — | — |

---

## Data Flow

```
POST /api/v1/ingestion
        │
        ▼
  ingestion-service ──► Kafka: energy-usage ──► usage-service ──► InfluxDB
                                                      │ (every 10s threshold eval)
                                                      ▼
                                               Kafka: energy-alerts ──► alert-service ──► SMTP → User
GET /api/v1/insights/{userId}
        │
        ▼
  insight-service ──► usage-service (3-day history) ──► Google GenAI ──► response
```

---

## Kafka Topics

| Topic | Producer | Consumer |
|-------|----------|----------|
| `energy-usage` | ingestion-service | usage-service |
| `energy-alerts` | usage-service | alert-service |

**Shared event classes** (duplicated across services — no shared lib yet):
- `com.chrisdev.kafka.event.EnergyUsageEvent` (Java record)
- `com.chrisdev.kafka.event.AlertingEvent` (POJO)

---

## Build Commands

Run from each service directory or from the root with `-f <service>/pom.xml`.

```bash
# Compile
mvn clean compile

# Run all tests
mvn test

# Package (skip tests)
mvn clean package -DskipTests

# Package with tests
mvn clean package
```

---

## Running the Infrastructure

```bash
# Start all infra (MySQL, Kafka, InfluxDB, Keycloak, Prometheus, Grafana, Mailpit)
docker compose up -d

# Stop and remove containers
docker compose down

# Stop and remove containers + volumes
docker compose down -v
```

Services must be started manually (`mvn spring-boot:run` or run from IDE) unless Dockerfiles are added.

---

## Testing

### Strategy
- **Primary:** Integration tests with Testcontainers
- **No unit tests currently** — prefer integration-level coverage

### Base Classes
- `MySqlTestContainersBase` — shared MySQL Testcontainer setup (user-service, device-service, alert-service)
- Active test profile: `test` (`application-test.properties`)

### Test Dependencies
- `spring-boot-test`, JUnit 5, AssertJ
- `testcontainers` (MySQL, Kafka, InfluxDB) v2.0.5
- WireMock (HTTP mocking for inter-service clients)
- Awaitility (async assertions)

### Running Tests
```bash
# Requires Docker daemon running (Testcontainers spins up containers)
mvn test
```

### Coverage
- JaCoCo configured in each service's `pom.xml`
- Reports: `target/site/jacoco/index.html`

---

## Code Conventions

### Package Structure (per service)
```
com.chrisdev.<service_name>/
├── controller/     # REST controllers
├── service/        # Business logic
├── repository/     # Spring Data JPA repositories
├── entity/         # JPA entities
├── dto/            # Request/response DTOs
├── client/         # RestClient-based HTTP clients
├── config/         # Spring configuration
├── exception/      # Custom exceptions + global handler
└── kafka/
    └── event/      # Shared Kafka event POJOs/records
```

### Key Patterns
- **RestClient** (Spring Boot 4.x) for all synchronous inter-service HTTP calls — do NOT use RestTemplate or Feign
- **Spring Data JPA** for MySQL persistence
- **Flyway** for all database migrations — migration files in `src/main/resources/db/migration/V<n>__<description>.sql`
- **Lombok** throughout — use `@Data`, `@Builder`, `@RequiredArgsConstructor`, etc.
- **AspectJ** aspects for cross-cutting concerns (logging, execution timing) in user-service
- **Records** for immutable Kafka events (prefer over POJO where the event is immutable)

### Naming Conventions
- Controller methods: verb + noun (e.g., `createUser`, `getUserById`)
- DTOs: `<Entity>Request` / `<Entity>Response`
- Kafka events: `<Domain>Event` (record or POJO)
- Clients: `<Service>Client` (e.g., `UserClient`, `DeviceClient`)

---

## API Endpoints Reference

All routes go through the gateway at port **9000** (JWT required except actuator/swagger).

| Method | Path | Service | Description |
|--------|------|---------|-------------|
| POST | `/api/v1/users` | user-service | Create user |
| GET | `/api/v1/users/{id}` | user-service | Get user |
| GET | `/api/v1/users/{id}/exists` | user-service | Check existence |
| PUT | `/api/v1/users/{id}` | user-service | Update user |
| DELETE | `/api/v1/users/{id}` | user-service | Delete user |
| POST | `/api/v1/users/batch` | user-service | Batch fetch users |
| POST | `/api/v1/devices/create` | device-service | Create device |
| GET | `/api/v1/devices/{id}` | device-service | Get device |
| PUT | `/api/v1/devices/{id}` | device-service | Update device |
| DELETE | `/api/v1/devices/{id}` | device-service | Delete device |
| GET | `/api/v1/devices/user/{userId}` | device-service | Devices by user |
| POST | `/api/v1/devices/batch` | device-service | Batch fetch devices |
| POST | `/api/v1/ingestion` | ingestion-service | Ingest energy reading |
| GET | `/api/v1/usage/{userId}?days=N` | usage-service | Get N-day usage |
| GET | `/api/v1/insights/saving-tips/{userId}` | insight-service | AI saving tips |
| GET | `/api/v1/insights/overview/{userId}` | insight-service | AI usage overview |

---

## Infrastructure Ports

| Component | Port | UI / Notes |
|-----------|------|------------|
| api-gateway | 9000 | Swagger UI: `http://localhost:9000/swagger-ui.html` |
| user-service | 8080 | |
| device-service | 8081 | |
| ingestion-service | 8082 | |
| usage-service | 8083 | |
| alert-service | 8084 | |
| insight-service | 8085 | |
| MySQL | 3306 | |
| Kafka | 9092 / 9094 | 9094 = external bootstrap |
| Kafka UI | 8070 | `http://localhost:8070` |
| InfluxDB | 8072 | Token: `my-token`, Org: `chrisdev`, Bucket: `usage-bucket` |
| Mailpit SMTP | 1025 | Web UI: `http://localhost:8025` |
| Keycloak | 8091 | Realm: `het-security-realm` |
| Prometheus | 9090 | |
| Grafana | 3000 | admin/admin |

---

## Security

- **Auth:** OAuth2 JWT via Keycloak (`het-security-realm`)
- **Validation:** API Gateway acts as OAuth2 Resource Server; validates JWK from Keycloak
- **Excluded from auth:** `/actuator/**`, `/swagger-ui/**`, `/docs/**`, `/v3/api-docs/**`
- **Service-to-service calls** are unauthenticated (internal network only)

---

## Observability

- **Actuator** exposed on all services: `/actuator/health`, `/actuator/prometheus`, `/actuator/info`
- **Prometheus** scrapes all services every 15 seconds
- **Grafana** dashboards provisioned from `/docker/grafana/provisioning/`
- Custom **AspectJ aspects** (user-service): `ExecutionTimeAspect`, `LoggingAspect`

---

## Database Migrations

Use **Flyway** for all schema changes. Never modify existing migration files.

```
src/main/resources/db/migration/
├── V1__<description>.sql   # existing
└── V2__<description>.sql   # new migration (increment version)
```

---

## Environment Variables

| Variable | Used By | Description |
|----------|---------|-------------|
| `AI_API_KEY` | insight-service | Google GenAI API key |
| `AI_MODEL` | insight-service | Google GenAI model name |

All other config is in `application.properties` per service.

---

## Agent Guidelines

### When adding a new microservice
1. Use `com.chrisdev.<service>_service` package root
2. Follow the standard package structure above
3. Add Flyway migrations if MySQL is needed
4. Register Prometheus scrape target in `/docker/prometheus/prometheus.yml`
5. Add routes to api-gateway with a circuit breaker configuration
6. Expose `/actuator/health` and `/actuator/prometheus`

### When modifying a Kafka event
- Update the event class in **every service** that produces or consumes it (they are duplicated)
- Prefer Java records for immutable events

### When writing tests
- Extend `MySqlTestContainersBase` for MySQL-backed services
- Use `@ActiveProfiles("test")` and provide `application-test.properties`
- Use WireMock to stub downstream HTTP clients
- Docker daemon must be running for Testcontainers

### When adding inter-service communication
- Use **Spring RestClient** (not RestTemplate or Feign)
- Create a `<Service>Client` class in the `client/` package
- Handle 4xx/5xx with explicit error handling in the client

### Do NOT
- Use RestTemplate or Feign — use RestClient
- Modify existing Flyway migration files — always add a new version
- Commit secrets or API keys — use environment variables
- Add shared libraries/modules without discussion — events are currently duplicated intentionally
- Skip Testcontainers for database-backed integration tests
