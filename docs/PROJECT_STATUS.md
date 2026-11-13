# GSBMS — Project Status

Last updated: 2026-11-13

## Phase checklist

| Phase | Deliverable | Status | Notes |
|---|---|---|---|
| 0 | Portable toolchain (JDK 17, Maven 3.9.16, MySQL 8.0.44) | Complete | Non-admin install under `%LOCALAPPDATA%\gsbms-tools` |
| 0 | Database `gsbms` + least-privilege users | Complete | `gsbms_app` has DML only |
| 1 | Maven project, Spring Boot application, profiles | Complete | Boot 3.5.16, Java 17 |
| 1 | MySQL connectivity verified at runtime | Complete | `/api/health` performs `SELECT 1` |
| 1 | Security baseline (session config, CSRF, headers, BCrypt) | Complete | Tests cover 401/403/CSRF |
| 1 | Frontend foundation (tokens, layout, components, API client) | Complete | ES modules, CSP-compatible |
| 1 | Live status page (no mock data) | Complete | Calls `/api/health` |
| 1 | Reproducible scripts and documentation | Complete | `scripts/`, `README.md` |
| 2 | Schema, 14 tables, constraints, indexes | Pending | Awaiting Phase 1 approval |
| 2 | JPA entities, repositories, seed data | Pending | |
| 3 | Authentication, 7 roles, user management | Pending | |
| 4 | Beneficiary management | Pending | |
| 5 | Scheme management | Pending | |
| 6 | Application workflow | Pending | |
| 7 | Document management | Pending | |
| 8 | Eligibility + review | Pending | |
| 9 | Benefit disbursement | Pending | |
| 10 | Notifications + reports | Pending | |
| 11 | Full test suite + API documentation | Pending | |
| 12 | Deployment and runbook | Pending | |

## Phase 1 file inventory

### Backend

| File | Purpose |
|---|---|
| `pom.xml` | Build, dependencies, Java 17 target |
| `mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties` | Maven Wrapper pinned to 3.9.16 |
| `src/main/java/com/gsbms/GsbmsApplication.java` | Entry point; excludes default in-memory user |
| `src/main/java/com/gsbms/config/SecurityConfig.java` | Filter chain, CSRF, headers, password encoder |
| `src/main/java/com/gsbms/security/RestAuthenticationEntryPoint.java` | JSON 401 / page redirect |
| `src/main/java/com/gsbms/security/RestAccessDeniedHandler.java` | JSON 403 / 403 page |
| `src/main/java/com/gsbms/security/CsrfCookieFilter.java` | Issues readable CSRF cookie |
| `src/main/java/com/gsbms/security/ApiResponseWriter.java` | Consistent error serialisation |
| `src/main/java/com/gsbms/controller/HealthController.java` | Public health endpoint with DB round-trip |
| `src/main/java/com/gsbms/dto/common/ApiError.java` | Standard error body |

### Configuration

| File | Purpose |
|---|---|
| `src/main/resources/application.yml` | Shared configuration, env-var driven |
| `src/main/resources/application-dev.yml` | Development logging and demo-data switch |
| `src/main/resources/application-prod.yml` | Production profile with fail-fast secrets |
| `src/test/resources/application-test.yml` | H2 MySQL-mode test database |

### Frontend

| File | Purpose |
|---|---|
| `static/index.html` | Live system status page (becomes sign-in in Phase 3) |
| `static/pages/shared/403.html` | Access-denied page |
| `static/css/base.css` | Design tokens and base elements |
| `static/css/layout.css` | Status/auth/app shells, responsive grid |
| `static/css/components.css` | Cards, buttons, badges, alerts, forms, toasts |
| `static/js/core/api.js` | Fetch wrapper, CSRF header, typed errors |
| `static/js/core/ui.js` | Toasts, formatting, field errors |
| `static/js/pages/health.js` | Status page controller |
| `static/assets/logo.svg`, `favicon.svg` | Branding |

### Database, scripts, documentation

| File | Purpose |
|---|---|
| `database/00-create-database.sql` | Database and least-privilege accounts |
| `scripts/setup-tools.ps1` | Reproducible portable toolchain install |
| `scripts/start-db.cmd` / `stop-db.cmd` | Portable MySQL lifecycle |
| `scripts/dev.cmd` | Maven with the portable JDK |
| `scripts/db-shell.cmd` | MySQL shell as the app user |
| `README.md` | Setup, run, test, security notes |
| `docs/00-project-plan.md` | Approved design |
| `.env.example` | Environment variable template |
| `.gitignore` | Excludes build output, uploads, secrets |

## Verification log (Phase 1)

| Check | Result |
|---|---|
| `mvnw -v` with JDK 17 | Pass |
| MySQL 8.0.44 initialised and listening on 127.0.0.1:3306 | Pass |
| `gsbms_app` can query `gsbms` but cannot see system schemas | Pass |
| `HealthEndpointTest` | Pass |
| `SecurityBaselineTest` (401, CSRF 403, headers, public pages) | Pass |
| Application starts and serves `/` and `/api/health` | Pass |
| `ddl-auto=validate` against MySQL | Pass (no entities yet) |
| Packaged JAR runs against MySQL and returns `database: UP` | Pass |
| `/` renders with live API data, zero console errors | Pass |
| Lighthouse accessibility | 100 |
| Lighthouse best practices | 100 |
| Lighthouse SEO | 83 → fixed by adding `robots.txt` (verified 200, `text/plain`) |
| `/robots.txt` public, `/api/schemes` still 401 | Pass |

**Test totals:** 6 tests, 0 failures, 0 errors.

## Next phase

Phase 2 — database development: complete `database/schema.sql` (14 tables, generated
column duplicate guard, indexes, FKs), JPA entities, repositories, and dev seed data.