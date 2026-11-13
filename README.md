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
| 2 | Database schema, JPA entities, repositories | Next — awaiting approval |
| 3–12 | Authentication/RBAC, business modules, testing, deployment | Planned |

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

# 3. Run the application
scripts\dev.cmd spring-boot:run
```

Open <http://localhost:8080>. The status page performs a real API and database
health check.

### Development database credentials

| Account | Purpose | Password |
|---|---|---|
| `root` | Administration only | `Root!Dev2026#Gsbms` |
| `gsbms_app` | Application runtime (DML only) | `App!Dev2026#Gsbms` |
| `gsbms_migrator` | Schema changes (DDL) | `Migrate!Dev2026#Gsbms` |

These are **development-only** credentials. Override them with the `DB_URL`,
`DB_USERNAME` and `DB_PASSWORD` environment variables; production configuration
(`application-prod.yml`) has no defaults and fails fast if they are missing.

---

## Verifying the build

```powershell
# Compile and run the full test suite
scripts\dev.cmd test

# Or run individual suites
scripts\dev.cmd test -Dtest=SecurityBaselineTest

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

---

## Configuration

| Variable | Default (dev) | Notes |
|---|---|---|
| `APP_PROFILE` | `dev` | `prod` requires all database variables |
| `SERVER_PORT` | `8080` | |
| `DB_URL` | local `gsbms` schema | |
| `DB_USERNAME` | `gsbms_app` | Least-privilege account |
| `DB_PASSWORD` | dev value | Must be overridden outside dev |
| `APP_UPLOAD_DIR` | `./storage/uploads` | Outside the web root |
| `APP_DOC_MAX_MB` | `5` | Per-file upload limit |
| `APP_SESSION_TIMEOUT` | `30m` | |
| `APP_COOKIE_SECURE` | `false` | Must be `true` behind HTTPS |
| `APP_SEED_DEMO_DATA` | `false` | Enabled in the `dev` profile from Phase 2 |

See [`.env.example`](.env.example) for a complete template.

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
├── scripts/                 portable toolchain and database helpers
├── storage/uploads/         runtime document storage (gitignored)
└── src/
    ├── main/java/com/gsbms/
    │   ├── config/          security and web configuration
    │   ├── controller/      REST controllers
    │   ├── dto/             request/response/common objects
    │   ├── security/        filters, handlers, API error writer
    │   └── GsbmsApplication.java
    ├── main/resources/
    │   ├── application*.yml profiles
    │   └── static/          HTML pages, CSS, ES-module JavaScript
    └── test/java/com/gsbms/ unit and integration tests
```

---

## Known limitations at Phase 1

- User accounts, roles and sign-in are implemented in Phase 3; only the public status
  page is reachable before then.
- No database tables exist yet beyond the MySQL system schema; the domain schema is
  delivered in Phase 2.
- The status page is a temporary landing page and becomes the sign-in page in Phase 3.

---

## Documentation

| Document | Contents |
|---|---|
| [`docs/00-project-plan.md`](docs/00-project-plan.md) | Architecture, ER design, permission matrix, workflow, phase plan |
| [`docs/PROJECT_STATUS.md`](docs/PROJECT_STATUS.md) | Phase checklist and file inventory |

---

## Licence and data notice

Coursework prototype. Use fictional data only. Do not load real beneficiary data
into this system.