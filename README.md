# GSBMS — Government Scheme Beneficiary Management System

A role-based platform for managing the complete life of a government scheme claim:
beneficiary registration, scheme discovery, application submission, document
verification, eligibility checking, officer review, approval or rejection, benefit
disbursement, notifications and reporting.

> **Academic prototype.** All beneficiaries, schemes and staff records are fictional.
> This system is not connected to any government database, performs no identity
> verification, and no automated eligibility result constitutes an official decision.
> It is not affiliated with or endorsed by any government body.

---

## Current status

| Phase | Scope | State |
|---|---|---|
| 0 | Portable toolchain + MySQL instance | **Complete** |
| 1 | Project setup, database connectivity, security baseline, UI foundation | **Complete** |
| 2 | Database schema, JPA entities, repositories, fictional seed data | **Complete** |
| 3 | Authentication, seven-role RBAC, user management | **Complete** |
| 4 | Beneficiary management | **Complete** |
| 5 | Scheme management | **Complete** |
| 6 | Application workflow | **Complete** |
| 7 | Document management | **Complete** |
| 8 | Eligibility engine | **Complete** |
| 9 | Benefit disbursement | **Complete** |
| 10 | Notifications and reports | **Complete** |
| 11 | Full test suite, security hardening, API documentation | **Complete** |
| 12 | Deployment and runbook | Pending |

Detailed plan and design decisions: [`docs/00-project-plan.md`](docs/00-project-plan.md).
Phase tracking: [`docs/PROJECT_STATUS.md`](docs/PROJECT_STATUS.md).

---

## Technology stack

| Layer | Technology |
|---|---|
| Language | Java 17 (Temurin LTS) |
| Backend | Spring Boot 3.5.16, Spring Security 6, Spring Data JPA / Hibernate |
| Database | MySQL 8.0 |
| Build | Maven 3.9.16 (via Maven Wrapper) |
| Frontend | HTML5, CSS3, vanilla JavaScript (ES modules), Fetch API |
| Tests | JUnit 5, Spring Boot Test, MockMvc, H2 (test profile) |

---

## Toolchain on this machine

The project uses a **portable, non-admin toolchain** under
`%LOCALAPPDATA%\gsbms-tools` (no Windows services, no system PATH changes):

| Component | Path |
|---|---|
| JDK 17 | `C:\Users\rithvikesh\AppData\Local\gsbms-tools\jdk17` |
| Maven 3.9.16 | `C:\Users\rithvikesh\AppData\Local\gsbms-tools\maven` |
| MySQL 8.0.44 | `C:\Users\rithvikesh\AppData\Local\gsbms-tools\mysql` |
| MySQL data | `C:\Users\rithvikesh\AppData\Local\gsbms-tools\mysql-data` |
| MySQL config | `C:\Users\rithvikesh\AppData\Local\gsbms-tools\my.ini` |

To reproduce this setup on another Windows machine:

```powershell
powershell -ExecutionPolicy Bypass -File scripts\setup-tools.ps1
```

Verify the toolchain:

```powershell
scripts\dev.cmd -v
```

---

## Quick start

```powershell
# 1. Start MySQL (portable instance on 127.0.0.1:3306)
scripts\start-db.cmd

# 2. First time only: create the database and accounts
#    (prompts for the MySQL root password)
& "$env:LOCALAPPDATA\gsbms-tools\mysql\bin\mysql.exe" -u root -p < database\00-create-database.sql

# 3. Apply the schema (drops and recreates the 14 GSBMS tables; prompts)
scripts\apply-schema.cmd

# 4. Run the application (dev profile validates the schema and seeds demo data)
scripts\dev.cmd spring-boot:run
```

Open <http://localhost:8080> and sign in with one of the demo accounts below.
The status page (`/status.html`) performs a real API and database health check.

### Development database credentials

| Account | Purpose | Password |
|---|---|---|
| `root` | Administration only | `Root!Dev2026#Gsbms` |
| `gsbms_app` | Application runtime (DML only) | `App!Dev2026#Gsbms` |
| `gsbms_migrator` | Schema changes (DDL) | `Migrate!Dev2026#Gsbms` |

These are **development-only** credentials. Override them with the `DB_URL`,
`DB_USERNAME` and `DB_PASSWORD` environment variables; production configuration
(`application-prod.yml`) has no defaults and fails fast if they are missing.

### Demo sign-in accounts

The `dev` profile seeds a fictional data set (`app.seed-demo-data=true`). Seed
data is skipped automatically if any user account already exists.

| Username | Password | Role |
|---|---|---|
| `admin` | `Admin@2026` | Administrator |
| `officer` | `Officer@2026` | Scheme Officer |
| `verifier` | `Verifier@2026` | Verifier |
| `disbursement` | `Disburse@2026` | Disbursement Officer |
| `reports` | `Reports@2026` | Report Officer |
| `deo` | `Deo@2026` | Data Entry Operator |
| `beneficiary1` | `Beneficiary@2026` | Beneficiary (Ananya Krishnan) |
| `beneficiary2` | `Beneficiary@2026` | Beneficiary (Vikram Desai) |

A copy-paste version with per-role capabilities and a seeded walkthrough is in
[`docs/demo-accounts.md`](docs/demo-accounts.md).

Sign-in, public beneficiary registration, administrator user management,
beneficiary records, the scheme catalogue and the application workflow are
available through the web application. Staff accounts are created by an
administrator; beneficiary accounts can self-register while the
`auth.self-registration-enabled` setting is `true`. Beneficiaries apply for
their own schemes; data entry operators create drafts on a citizen's behalf.
Verifiers claim submitted applications and officers claim verified ones; the
administrator assigns or reassigns either stage and can cancel an application
with a recorded reason. Disbursement officers record instalments against
approved applications within the scheme's configured entitlement and limits,
and administrators close finished claims. See
[`docs/06-application-workflow.md`](docs/06-application-workflow.md) and
[`docs/09-benefit-disbursement.md`](docs/09-benefit-disbursement.md).

---

## Verifying the build

```powershell
# Full build: compile, all tests, JaCoCo coverage report and the executable JAR
scripts\dev.cmd verify

# Compile and run the full test suite without packaging
scripts\dev.cmd test

# Or run individual suites
scripts\dev.cmd test -Dtest=SecurityBaselineTest
scripts\dev.cmd test -Dtest=RepositoryIntegrationTest
scripts\dev.cmd test -Dtest=DemoDataSeederTest
scripts\dev.cmd test -Dtest=ApplicationWorkflowTest
scripts\dev.cmd test -Dtest=DocumentManagementTest
scripts\dev.cmd test -Dtest=EligibilityManagementTest
scripts\dev.cmd test -Dtest=DisbursementManagementTest
scripts\dev.cmd test -Dtest=NotificationAndReportTest
scripts\dev.cmd test -Dtest=PageAccessSecurityTest
scripts\dev.cmd test -Dtest=SeparationOfDutiesTest
scripts\dev.cmd test -Dtest=OpenApiDocumentationTest

# Unit tests only
scripts\dev.cmd test -Dtest=PasswordPolicyTest,BusinessDateTest,ReportCsvWriterTest,EligibilityRuleEvaluatorTest,EligibilityRuleValidatorTest

# Health check against a running instance
curl.exe http://localhost:8080/api/health
```

Expected health response:

```json
{
  "status": "UP",
  "application": "GSBMS",
  "version": "0.1.0",
  "database": "UP",
  "timestamp": "2026-11-13T14:20:00Z",
  "disclaimer": "Academic prototype. Fictional data only. Not an official government system."
}
```

The Phase 11 acceptance run is **159 tests, 0 failures, 0 errors, 0 skipped**
with service-layer line coverage of **92.4 %**. Reports:

| Output | Location |
|---|---|
| Surefire results | `target/surefire-reports/` |
| JaCoCo HTML / CSV | `target/site/jacoco/index.html`, `target/site/jacoco/jacoco.csv` |
| Phase 11 build log | `target/phase11-verify.log` |

### API documentation

With the application running in `dev`:

| Resource | URL |
|---|---|
| Swagger UI | <http://localhost:8080/swagger-ui/index.html> |
| OpenAPI JSON | <http://localhost:8080/v3/api-docs> |
| Curated reference | [`docs/01-api-reference.md`](docs/01-api-reference.md) |

Both docs endpoints are public in `dev` and disabled in `prod`; the business API
remains session-protected in every profile. A 106-request Postman collection
(login, CSRF handling, every role and negative security cases) lives in
[`docs/postman/`](docs/postman/).

---

## Configuration

| Variable | Default (dev) | Notes |
|---|---|---|
| `APP_PROFILE` | `dev` | `prod` requires all database variables |
| `SERVER_PORT` | `8080` | |
| `DB_URL` | local `gsbms` schema | |
| `DB_USERNAME` | `gsbms_app` | Least-privilege account |
| `DB_PASSWORD` | dev value | Must be overridden outside dev |
| `APP_BUSINESS_ZONE` | `Asia/Kolkata` | Business calendar for scheme windows, reports and payment dates |
| `APP_UPLOAD_DIR` | `./storage/uploads` | Outside the web root |
| `APP_DOC_MAX_MB` | `5` | Per-file upload limit |
| `APP_SESSION_TIMEOUT` | `30m` | |
| `APP_COOKIE_SECURE` | `false` | Must be `true` behind HTTPS |
| `APP_SEED_DEMO_DATA` | `true` in dev | Seeds fictional demo data; skipped if users exist |

See [`.env.example`](.env.example) for a complete template.

---

## Database and demo data (Phase 2)

- 14 InnoDB tables defined in [`database/schema.sql`](database/schema.sql):
  roles, accounts, beneficiaries, schemes, configurable eligibility rules and
  required documents, applications, append-only history, versioned documents,
  disbursements, notifications, audit events and typed settings.
- `spring.jpa.hibernate.ddl-auto=validate` — the app refuses to start if the
  entities drift from the schema. Apply schema changes with
  `scripts\apply-schema.cmd`; it uses the migrator account and prompts before
  dropping tables.
- A generated column plus unique key guarantees at most one live application per
  beneficiary and scheme, while still allowing a new claim after a terminal
  outcome. See [`docs/02-database-design.md`](docs/02-database-design.md).
- The `dev` profile seeds a complete fictional data set covering all seven roles
  and all fourteen application states. Passwords are BCrypt cost 12.

---

## Security baseline (Phase 1)

- Server-side HTTP sessions with `HttpOnly`, `SameSite=Lax` cookies.
- CSRF protection: `XSRF-TOKEN` cookie echoed as `X-XSRF-TOKEN` header; state-changing
  requests without a token are rejected with `403 CSRF_TOKEN_INVALID`.
- BCrypt password hashing (cost 12) configured from the start.
- Security headers: CSP, `X-Frame-Options: DENY`, `nosniff`, referrer policy,
  no-store cache headers on authenticated responses.
- Uniform JSON errors for 401/403; no stack traces or internal details exposed.
- Database access uses a **DML-only** application account; schema changes use a
  separate migrator account.
- Uploaded files are stored outside the static web root (Phase 7).

---

## Project structure

```
SE_project/
├── pom.xml · mvnw · mvnw.cmd · .mvn/
├── docs/                    design, API and test documentation
├── database/                schema and database bootstrap scripts
├── scripts/                 portable toolchain, database and schema helpers
├── storage/uploads/         runtime document storage (gitignored)
└── src/
    ├── main/java/com/gsbms/
    │   ├── config/          security, web config and demo data seeder
    │   ├── controller/      REST controllers
    │   ├── domain/enums/    role, status, type and action enums
    │   ├── dto/             request/response/common objects
    │   ├── entity/          JPA entities
    │   ├── repository/      Spring Data repositories
    │   ├── security/        filters, handlers, API error writer
    │   └── GsbmsApplication.java
    ├── main/resources/
    │   ├── application*.yml profiles
    │   └── static/          HTML pages, CSS, ES-module JavaScript
    └── test/java/com/gsbms/ unit, repository and integration tests
```

---

## Known limitations at Phase 11

- Audit events and typed system settings are persisted and audited, but there is
  no HTTP read/update controller for them in this prototype; the database
  tooling documented in the deployment guide is the only access path.
- Files are stored on the local filesystem; there is no object store or virus
  scanner in this prototype.
- Automated eligibility is advisory. It evaluates the beneficiary's current
  record with a flat AND of configured rules; there are no OR groups, and it
  never records an official decision.
- Disbursement records are administrative only: no bank transfer or payment
  gateway is called.
- In-app notifications are refreshed by polling every 30 seconds by default;
  there is no WebSocket or e-mail channel.
- Report figures are live database queries. There is no data warehouse,
  scheduled snapshot or official statutory return format.
- CSV exports are generated in memory and capped at 5,000 rows per download.
- `database/schema.sql` is a development reset script, not a versioned migration set.
- Scheme configuration replaces the whole rule or document set rather than
  editing individual rows.

---

## Documentation

| Document | Contents |
|---|---|
| [`docs/00-project-plan.md`](docs/00-project-plan.md) | Architecture, ER design, permission matrix, workflow, phase plan |
| [`docs/02-database-design.md`](docs/02-database-design.md) | Schema, constraints, duplicate-application guard, seed data |
| [`docs/04-beneficiary-management.md`](docs/04-beneficiary-management.md) | Beneficiary directory, permissions, endpoints and tests |
| [`docs/05-scheme-management.md`](docs/05-scheme-management.md) | Scheme catalogue, configuration rules and tests |
| [`docs/06-application-workflow.md`](docs/06-application-workflow.md) | Application lifecycle, queues, guards, endpoints and tests |
| [`docs/07-document-management.md`](docs/07-document-management.md) | Private uploads, versioning, review decisions, downloads and tests |
| [`docs/08-eligibility-engine.md`](docs/08-eligibility-engine.md) | Advisory rule evaluation, persisted explanations, blocking, permissions and tests |
| [`docs/09-benefit-disbursement.md`](docs/09-benefit-disbursement.md) | Instalment rules, entitlement guards, payment states, permissions and tests |
| [`docs/10-notifications-and-reports.md`](docs/10-notifications-and-reports.md) | Notification ownership, role-shaped dashboards, report filters, CSV safety and permissions |
| [`docs/01-api-reference.md`](docs/01-api-reference.md) | Auth/CSRF, roles, error contract, enums, every endpoint group and known limitations |
| [`docs/03-test-plan-and-results.md`](docs/03-test-plan-and-results.md) | Test inventory, separation-of-duties matrix, Postman map, results and coverage |
| [`docs/demo-accounts.md`](docs/demo-accounts.md) | Copy-paste demo credentials, role scopes and a seeded walkthrough |
| [`docs/postman/GSBMS.postman_collection.json`](docs/postman/GSBMS.postman_collection.json) | 106-request collection covering every role and negative security case |
| [`docs/PROJECT_STATUS.md`](docs/PROJECT_STATUS.md) | Phase checklist, file inventory and verification logs |

---

## Licence and data notice

Coursework prototype. Use fictional data only. Do not load real beneficiary data
into this system.