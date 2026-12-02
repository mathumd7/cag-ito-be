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

## 🚀 GitHub Actions Deployment to Windows IIS

This repository is a Java 21 / Spring Boot backend, not a Node or React/Vite site. The workflow builds and tests the executable Spring Boot JAR with the Maven Wrapper on a self-hosted Windows x64 runner installed on the EC2 server. IIS does not execute Java JARs: the JAR runs as the `VendorDocBackend` Windows service on `127.0.0.1:8080`, while IIS with URL Rewrite and Application Request Routing (ARR) reverse-proxies public requests to it. The deployment consists of `app.jar` and `web.config`; it is not static files or a container.

### GitHub setup

1. Push this workflow to the repository's `main` branch: `.github/workflows/deploy-windows-iis.yml`.
2. In the repository, open **Settings > Secrets and variables > Actions > Variables** and create the repository variable `IIS_SITE_PATH` with the full path to the dedicated deployment directory, for example `C:\inetpub\wwwroot\vendordoc-backend`.
3. Configure the repository-level self-hosted runner as described below. The workflow expects the default runner labels `self-hosted`, `Windows`, and `X64`.
4. A push to `main` starts build, tests, and deployment. **Actions > Build and deploy to Windows IIS > Run workflow** provides a manual deployment from a selected branch; use `main` for production.

The workflow has one job on the EC2 self-hosted runner: checkout, install Temurin Java 21, run `mvnw.cmd -B clean verify`, confirm there is exactly one executable JAR in `target`, stage it as `app.jar`, then deploy. There is no `package-lock.json`, Node runtime, or npm build in this project, so `setup-node` and npm caching are not applicable. GitHub-hosted runners and artifact upload/download are not used. Maven dependencies are cached by `actions/setup-java` on the self-hosted runner.

### Windows EC2 and IIS setup

1. Install a supported 64-bit Windows Server release on EC2 and apply current security updates. Install a supported Temurin Java 21 runtime/JDK; the workflow separately installs Java 21 for building. Add the **Web Server (IIS)** Windows Server role and its management console, then install Microsoft's IIS URL Rewrite module and Application Request Routing (ARR). In IIS Manager, open the server-level **Application Request Routing Cache > Server Proxy Settings**, enable **Proxy**, and apply the change.
2. Create `C:\inetpub\wwwroot\vendordoc-backend` as a dedicated deployment directory. In IIS Manager, create a site whose physical path is this directory. For the current IP-based test setup, use an HTTP binding on port `8081` (the frontend already occupies port 80); the URL is `http://<EC2-PUBLIC-IP>:8081`. This is unencrypted HTTP, so restrict access to approved client IPs and use a hostname with HTTPS for production. The workflow intentionally rejects paths outside `C:\inetpub\wwwroot` and does not use Robocopy `/MIR`.
3. Create `C:\ProgramData\VendorDoc\storage` and `C:\ProgramData\VendorDoc\rollback`, and arrange private network access from EC2 to the production database. The app's `prod` profile requires `DB_HOST`, `DB_NAME`, `DB_USER`, and `DB_PASSWORD`; supply these to the Java Windows service through the server's protected service environment/configuration, not source control or this workflow. Set `SPRING_PROFILES_ACTIVE=prod` and `STORAGE_BASE_PATH=C:\ProgramData\VendorDoc\storage`. Configure any required AWS/AI settings using the same protected server-side approach. Do not rely on the repository's default `local` profile in production.
4. Install a Windows service wrapper such as NSSM from its official source and verify the downloaded release. Configure a service named `VendorDocBackend` to run the installed Java 21 `java.exe` with arguments `-Dserver.address=127.0.0.1 -Dspring.profiles.active=prod -jar app.jar` and working directory `C:\inetpub\wwwroot\vendordoc-backend`. For example, with NSSM, set **Application path** to the installed `java.exe`, **Startup directory** to that working directory, and **Arguments** to the string above; set startup to automatic and configure recovery. Run the app under a dedicated non-administrator Windows account, not `LocalSystem`; grant it read/execute access to the deployment directory and Modify access to persistent storage. Add `SPRING_PROFILES_ACTIVE=prod`, `STORAGE_BASE_PATH=C:\ProgramData\VendorDoc\storage`, and the required `DB_HOST`, `DB_PORT`, `DB_NAME`, and `DB_USER` values to the service environment. Set `DB_PASSWORD` and other sensitive values using an administrator-controlled, access-restricted service configuration method; do not place secrets in this README or workflow. The app must listen only on loopback because IIS is the public entry point. The service working directory/JAR path must match the repository variable `IIS_SITE_PATH` (the example above matches the value in step 2). Install the service before the first workflow deployment; the first deployment has no JAR to roll back to.
5. Before installing a runner, inspect `C:\actions-runner` and Services for existing GitHub Actions runners. If that directory or an existing runner registration/service is already in use, do not overwrite or reconfigure it; use a separate directory for this repository or coordinate with its owner. For a new runner, create `C:\actions-runner`, then in GitHub open **Repository > Settings > Actions > Runners > New self-hosted runner**, select **Windows** and **x64**, and follow the current download/configuration commands shown on that page from an elevated PowerShell terminal in `C:\actions-runner`. Register it to this repository. Use the temporary registration token only in that server terminal; do not paste it into a workflow, file, issue, or documentation. Accept default `self-hosted`, `Windows`, and `X64` labels if they are shown. Follow the page's instructions to install and start the runner as a Windows service.
6. Confirm the runner Windows service identity in Services. Grant that identity **Modify** on `C:\inetpub\wwwroot\vendordoc-backend` and `C:\ProgramData\VendorDoc\rollback`, including child files, and permission to stop/start only the `VendorDocBackend` service where practical. The workflow needs these permissions to replace the JAR, retain a rollback copy, and restart the app. Running the runner as a local administrator is simpler but gives every workflow running on it broad server privileges; prefer a dedicated identity with tightly scoped rights and have a Windows administrator configure service-control permissions. Protect `main`, require review/checks, and do not run untrusted pull-request code on this production runner.

The runner initiates outbound HTTPS connections to GitHub; inbound SSH or WinRM is not required for GitHub Actions. Permit the current GitHub Actions self-hosted-runner endpoint allowlist (including GitHub API, Actions, and release/download hosts) on outbound TCP 443. The workflow also needs access to Temurin's JDK download source and Maven Central (`repo.maven.apache.org`) for Java and dependencies. No Node download source or npm registry is needed. For the current IP-based test endpoint, allow inbound TCP 8081 in both the EC2 security group and Windows Firewall, restricted to approved client IPs; this is plain HTTP and should not be treated as production-secure. For production, prefer HTTPS on 443 with a hostname and valid TLS certificate. Restrict RDP to approved administrator IP addresses. Do not expose port 8080 or database ports publicly. Restrict outbound database/AWS access to the exact required destinations where possible.

### Runner scope and deployment behavior

A repository-level runner can run jobs only for the repository to which it is registered. If another repository also deploys to this EC2 host, do not overwrite or reconfigure this runner: install a separate runner in a separate directory for the other repository, or use an organization-level runner and restrict its access to explicitly approved repositories. Review existing services and runner registrations before adding one.

The workflow verifies the Maven output directory, then uses Robocopy to copy only `app.jar` and `web.config` to `IIS_SITE_PATH`. Robocopy codes 0-7 are treated as success and normalized; 8 or greater fails deployment. **It deliberately does not use `/MIR`**, which would delete destination files absent from the source. It saves the previous JAR in `C:\ProgramData\VendorDoc\rollback`, stops `VendorDocBackend`, copies files, starts the service, and checks `http://127.0.0.1:8080/actuator/health`. On failure it restores the prior JAR and restarts the service when a previous JAR exists. The first deployment cannot roll back automatically.

IIS serves as the web entry point and forwards requests using the checked-in `deploy/iis/web.config`. The backend binary and persistent uploads/storage are separate concerns: keep `STORAGE_BASE_PATH` outside the deployment directory so deployments do not affect uploaded documents. Ensure IIS URL Rewrite and ARR proxy are enabled before deploying.

### Troubleshooting, rollback, and operations

- **Workflow cannot find a runner:** verify the runner is online for this repository and has `self-hosted`, `Windows`, and `X64` labels; check the runner service and outbound HTTPS/proxy/firewall rules.
- **Build fails before Maven starts:** install/configure the Java 21 runtime on the runner; inspect the setup-java and Maven logs. Maven dependency resolution requires outbound access to Maven Central.
- **Deploy permission or service error:** check `IIS_SITE_PATH`, the runner service account's Modify permission, and its ability to stop/start `VendorDocBackend`. The deployment directory must already exist and be dedicated to this app.
- **Health check fails:** inspect the `VendorDocBackend` service state and logs, confirm port 8080 is bound to loopback, and verify production DB credentials/connectivity and required service environment settings. Confirm IIS URL Rewrite and ARR proxy are installed/enabled for external requests.
- **Manual rollback:** stop `VendorDocBackend`, copy the desired saved JAR from `C:\ProgramData\VendorDoc\rollback` back to `<IIS_SITE_PATH>\app.jar`, then start the service and verify `/actuator/health`. If a database migration has run, restoring the old JAR does not reverse schema/data changes; take database backups and use backward-compatible migrations/forward fixes.
- **Security and cost:** a self-hosted runner executes repository workflow code with its Windows permissions, so isolate it, limit repository access, protect deployment branches, patch it, and keep production credentials server-side. EC2, EBS, Windows licensing, database, and network-transfer charges continue independently of workflow runs. The runner and app share one host in this design, so deployments and builds consume its CPU, memory, and disk; monitor capacity and retain only necessary rollback JARs/logs.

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
