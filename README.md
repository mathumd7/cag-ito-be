# Vendor Document Processing & Reconciliation Platform — Backend

Enterprise-grade Spring Boot 3 modular monolith backend for invoice processing, automated OCR extraction, multi-rule validation, email attachment intake, and 3-way bank statement reconciliation.

---

## 🛠 Technology Stack

- **Java Version:** Java 21 LTS
- **Framework:** Spring Boot 3.3.4
- **Persistence:** Spring Data JPA + Hibernate (ddl-auto: `validate`)
- **Database:** PostgreSQL 16
- **Database Migrations:** Flyway
- **API Documentation:** OpenAPI 3 / Swagger (`/swagger-ui/index.html`)
- **Metrics & Observability:** Spring Boot Actuator, Micrometer Prometheus
- **Build Tool:** Apache Maven 3.9+ (with Maven Wrapper)
- **Testing:** JUnit 5, Mockito, Spring Boot Test, Testcontainers

---

## 🏗 Modular Architecture

```
com.company.vendordoc
│
├── VendorDocumentApplication.java
│
├── common/             # Global response envelopes, exception handling, logging, base entity, storage configs
├── invoice/            # Invoice core domain, validation, line-items, processing coordination
├── document/           # Document metadata, multi-provider storage abstraction (Local, S3)
├── processing/         # Asynchronous orchestration, OCR & extraction provider SPI
├── email/              # Email provider integration, attachment extractor, invoice pipeline adapter
├── bank/               # Bank statement parser (CSV, PDF, XLSX), transaction extraction
├── reconciliation/     # 3-Way matching engine, weighted scoring, explanation rules
├── vendor/             # Vendor master data management
├── purchaseorder/      # PO matching service & repository
├── deliveryorder/      # DO matching service & repository
├── exception/          # Operational exception management & resolution workflows
├── audit/              # Cross-cutting audit logging & compliance events
└── identity/           # RBAC, user management, JWT security
```

---

## 🚀 Getting Started

### 1. Prerequisites
- **Java 21 JDK** installed and available in your environment.
- **Docker & Docker Compose** (for running PostgreSQL locally).

### 2. Start PostgreSQL Container
```bash
docker compose -f docker/docker-compose.yml up -d
```

### 3. Build & Run Tests
```bash
# Windows
.\mvnw.cmd clean test

# Linux / macOS
./mvnw clean test
```

### 4. Run Application Locally
```bash
# Windows
.\mvnw.cmd spring-boot:run

# Linux / macOS
./mvnw spring-boot:run
```

### 5. Run via Docker
```bash
# 1. Build the Docker image (multi-stage build packages the JAR automatically inside Docker)
docker build -t vendordoc-backend .

# 2. Run the complete stack (PostgreSQL + Backend)
docker compose -f docker/docker-compose.yml up --build -d
```

---

## 📡 Observability & Endpoints

- **Actuator Health:** `GET http://localhost:8080/actuator/health`
- **Actuator Metrics:** `GET http://localhost:8080/actuator/metrics`
- **Swagger UI:** `http://localhost:8080/swagger-ui/index.html`
- **OpenAPI JSON:** `http://localhost:8080/v3/api-docs`

---

## 📜 Standard API Envelope

### Success Response
```json
{
  "data": {
    "id": "c621bc11-a831-419a-9e12-824f33161479",
    "invoiceNumber": "NS-INV-2026-00125"
  },
  "meta": {
    "page": 0,
    "size": 20,
    "totalElements": 1,
    "totalPages": 1,
    "traceId": "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d",
    "timestamp": "2026-09-23T03:30:00Z"
  }
}
```

### Error Response
```json
{
  "error": {
    "code": "DUPLICATE_INVOICE",
    "message": "Duplicate invoice detected: Invoice 'NS-INV-2026-00125' already exists.",
    "details": [],
    "traceId": "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d",
    "timestamp": "2026-09-23T03:30:00Z"
  }
}
```
