# Home Energy Tracker

A microservices-based system for tracking IoT home energy consumption, triggering usage alerts, and delivering AI-powered saving insights.

---

## Architecture Overview

The system is composed of 7 Spring Boot services communicating via REST and Kafka, backed by MySQL, InfluxDB, and secured through Keycloak.

```
                          ┌─────────────────────────────────────────────────────────────┐
                          │                     API Gateway :9000                        │
                          │          OAuth2 JWT · Circuit Breaker · Swagger UI           │
                          └──────────┬──────────┬──────────────┬───────────────┬─────────┘
                                     │          │              │               │
                              :8080  │   :8081  │       :8082  │        :8085  │
                                     ▼          ▼              ▼               ▼
                             ┌──────────┐ ┌──────────┐ ┌────────────┐ ┌─────────────┐
                             │  user-   │ │ device-  │ │ ingestion- │ │  insight-   │
                             │ service  │ │ service  │ │  service   │ │   service   │
                             └────┬─────┘ └────┬─────┘ └─────┬──────┘ └──────┬──────┘
                                  │            │              │               │
                               user_db     device_db    Kafka: energy-usage   │
                              (MySQL)      (MySQL)            │          usage-service
                                                              ▼
                                                      ┌──────────────┐
                                                      │ usage-service│ :8083
                                                      │  (InfluxDB)  │
                                                      └──────┬───────┘
                                                             │  Kafka: energy-alerts
                                                             ▼
                                                      ┌──────────────┐
                                                      │ alert-service│ :8084
                                                      │   (MySQL)    │──► SMTP → Email
                                                      └──────────────┘
```

### Data Flow

```
POST /api/v1/ingestion
        │
        ▼
  ingestion-service ──► Kafka: energy-usage ──► usage-service ──► InfluxDB
                                                      │ (threshold eval every 10s)
                                                      ▼
                                               Kafka: energy-alerts ──► alert-service ──► User email

GET /api/v1/insights/{userId}
        │
        ▼
  insight-service ──► usage-service (3-day history) ──► Google GenAI ──► AI insights
```

---

## Services

| Service | Port | Role | Storage |
|---------|------|------|---------|
| api-gateway | 9000 | Routing, JWT auth, circuit breakers | — |
| user-service | 8080 | User accounts & profiles | MySQL `user_db` |
| device-service | 8081 | IoT device registry | MySQL `device_db` |
| ingestion-service | 8082 | Receives readings → Kafka | — |
| usage-service | 8083 | Time-series storage, aggregation, alerting | InfluxDB |
| alert-service | 8084 | Email notifications on threshold breach | MySQL `alert_db` |
| insight-service | 8085 | AI-powered energy saving tips | — |

---

## Tech Stack

| Layer | Technology |
|-------|-----------|
| Language | Java 21 |
| Framework | Spring Boot 4.1.0 |
| Build | Maven 3 |
| Databases | MySQL 9.4 · InfluxDB 2.9 |
| Messaging | Apache Kafka (KRaft mode) |
| Security | Keycloak 26.6.4 · OAuth2 / JWT |
| Migrations | Flyway |
| AI | Spring AI + Google Generative AI |
| Resilience | Resilience4j Circuit Breaker |
| Observability | Prometheus · Grafana · Spring Actuator |
| Testing | Testcontainers · WireMock · JUnit 5 · JaCoCo |
| Container | Docker Compose |

---

## Prerequisites

- **Docker** & **Docker Compose**
- **Java 21**
- **Maven 3.x**
- A **Google GenAI API key** (for insight-service)

---

## Quick Start

### 1. Start infrastructure

```bash
docker compose up -d
```

This starts: MySQL, Kafka, InfluxDB, Keycloak, Prometheus, Grafana, Mailpit, Kafka UI.

### 2. Configure environment variables

```bash
export AI_API_KEY=<your-google-genai-key>
export AI_MODEL=<model-name>   # e.g. gemini-1.5-flash
```

### 3. Run the services

From each service directory:

```bash
mvn spring-boot:run
```

Or start all services from your IDE. Recommended startup order:

1. `user-service`
2. `device-service`
3. `ingestion-service`
4. `usage-service`
5. `alert-service`
6. `insight-service`
7. `api-gateway`

### 4. Access

| UI | URL |
|----|-----|
| Swagger UI (all APIs) | http://localhost:9000/swagger-ui.html |
| Kafka UI | http://localhost:8070 |
| InfluxDB | http://localhost:8072 |
| Mailpit (email inbox) | http://localhost:8025 |
| Keycloak Admin | http://localhost:8091 |
| Prometheus | http://localhost:9090 |
| Grafana | http://localhost:3000 (admin / admin) |

---

## API Reference

All requests go through the gateway at **`:9000`**. A valid JWT (from Keycloak) is required on all routes except `/actuator/**` and `/swagger-ui/**`.

### Users

| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/v1/users` | Create user |
| GET | `/api/v1/users/{id}` | Get user by ID |
| GET | `/api/v1/users/{id}/exists` | Check user existence |
| PUT | `/api/v1/users/{id}` | Update user |
| DELETE | `/api/v1/users/{id}` | Delete user |
| POST | `/api/v1/users/batch` | Batch fetch users |

### Devices

| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/v1/devices/create` | Register device |
| GET | `/api/v1/devices/{id}` | Get device by ID |
| PUT | `/api/v1/devices/{id}` | Update device |
| DELETE | `/api/v1/devices/{id}` | Delete device |
| GET | `/api/v1/devices/user/{userId}` | List devices for user |
| POST | `/api/v1/devices/batch` | Batch fetch devices |

### Energy

| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/v1/ingestion` | Submit energy reading |
| GET | `/api/v1/usage/{userId}?days=N` | Get N-day usage history |

### Insights

| Method | Endpoint | Description |
|--------|----------|-------------|
| GET | `/api/v1/insights/saving-tips/{userId}` | AI energy-saving tips |
| GET | `/api/v1/insights/overview/{userId}` | AI usage overview |

---

## Infrastructure Ports

| Component | Port | Notes |
|-----------|------|-------|
| API Gateway | 9000 | Entry point for all service calls |
| user-service | 8080 | |
| device-service | 8081 | |
| ingestion-service | 8082 | |
| usage-service | 8083 | |
| alert-service | 8084 | |
| insight-service | 8085 | |
| MySQL | 3306 | |
| Kafka | 9094 | External bootstrap address |
| Kafka UI | 8070 | |
| InfluxDB | 8072 | Org: `chrisdev` · Bucket: `usage-bucket` · Token: `my-token` |
| Mailpit SMTP | 1025 | Web UI at :8025 |
| Keycloak | 8091 | Realm: `het-security-realm` |
| Prometheus | 9090 | |
| Grafana | 3000 | admin / admin |

---

## Security

Authentication is handled by **Keycloak** (`het-security-realm`). The API Gateway validates Bearer JWTs via the Keycloak JWK Set endpoint. Internal service-to-service calls are unauthenticated.

To obtain a token:
```bash
curl -X POST http://localhost:8091/realms/het-security-realm/protocol/openid-connect/token \
  -d "client_id=<client>&grant_type=password&username=<user>&password=<pass>"
```

---

## Running Tests

> Docker must be running — tests use Testcontainers to spin up MySQL, Kafka, and InfluxDB.

```bash
# From any service directory
mvn test

# Generate coverage report
mvn verify
# Report: target/site/jacoco/index.html
```

---

## Project Structure

```
home-energy-tracker/
├── api-gateway/
├── user-service/
├── device-service/
├── ingestion-service/
├── usage-service/
├── alert-service/
├── insight-service/
├── docker/
│   ├── mysql/init.sql
│   ├── prometheus/prometheus.yml
│   ├── grafana/provisioning/
│   └── keycloak/realms/
└── docker-compose.yml
```

Each service follows the same internal package layout:

```
com.chrisdev.<service>/
├── controller/
├── service/
├── repository/
├── entity/
├── dto/
├── client/
├── config/
├── exception/
└── kafka/event/
```

---

## Observability

All services expose Spring Actuator endpoints:

- `GET /actuator/health` — liveness / readiness
- `GET /actuator/prometheus` — Prometheus metrics
- `GET /actuator/info` — build info

Prometheus scrapes every 15 seconds. Grafana dashboards are auto-provisioned on startup from `/docker/grafana/provisioning/`.

---

## Stopping the Infrastructure

```bash
# Stop containers
docker compose down

# Stop and remove all volumes (full reset)
docker compose down -v
```
