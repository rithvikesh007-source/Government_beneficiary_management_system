# GSBMS — Project Status

Last updated: 2026-11-14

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
| 2 | Schema, 14 tables, constraints, indexes | Complete | `database/schema.sql`, applied to MySQL 8.0.44 |
| 2 | JPA entities, repositories, seed data | Complete | 18 enums, 14 entities, 13 repositories, opt-in seeder |
| 3 | Authentication, 7 roles, user management | Complete | Session auth, CSRF, lockout, admin CRUD, self-registration, sign-in/register/app UI |
| 4 | Beneficiary management | Next | |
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

## Phase 2 file inventory

### Schema and domain model

| File | Purpose |
|---|---|
| `database/schema.sql` | Authoritative MySQL 8 DDL: 14 tables, CHECKs, indexes, FKs, generated duplicate guard |
| `src/main/java/com/gsbms/domain/enums/*.java` | 18 enums mirroring database value sets (roles, states, outcomes, actions, settings) |
| `src/main/java/com/gsbms/entity/AuditableEntity.java` | Microsecond-truncated `created_at` / `updated_at` |
| `src/main/java/com/gsbms/entity/Role.java`, `UserAccount.java` | Roles and login identities with BCrypt hashes |
| `src/main/java/com/gsbms/entity/Beneficiary.java` | Citizen record, optional account link, computed age |
| `src/main/java/com/gsbms/entity/Scheme.java`, `SchemeEligibilityRule.java`, `SchemeRequiredDocument.java` | Scheme catalogue and configurable rule/document sets |
| `src/main/java/com/gsbms/entity/Application.java`, `ApplicationHistory.java` | Claim state, frozen snapshot, append-only timeline |
| `src/main/java/com/gsbms/entity/Document.java`, `Benefit.java` | Versioned document metadata and disbursement instalments |
| `src/main/java/com/gsbms/entity/Notification.java`, `AuditEvent.java`, `SystemSetting.java` | Notifications, audit log, typed settings |

### Repositories

| File | Purpose |
|---|---|
| `RoleRepository`, `UserAccountRepository` | Role lookup, case-insensitive login lookup with roles, role-scoped staff lists |
| `BeneficiaryRepository` | Code/account lookup, duplicate detection, filtered directory search |
| `SchemeRepository`, `SchemeEligibilityRuleRepository`, `SchemeRequiredDocumentRepository` | Catalogue queries and explicit rule/document loading |
| `ApplicationRepository` | Status/verifier/officer queues, counts, dashboard and scheme aggregates |
| `ApplicationHistoryRepository` | Ordered timeline with actor fetch |
| `DocumentRepository` | Current versions, max version number, stored-name uniqueness |
| `BenefitRepository` | Instalment listing and disbursement totals |
| `NotificationRepository` | Unread counts, latest messages, mark-all-read |
| `AuditEventRepository` | Filtered audit pages |
| `SystemSettingRepository` | Ordered configuration list |

### Seed data and tooling

| File | Purpose |
|---|---|
| `src/main/java/com/gsbms/config/DemoDataSeeder.java` | Fictional 7-role/8-user/10-beneficiary/6-scheme/14-application data set |
| `scripts/apply-schema.cmd` | Confirmation-guarded schema reset using the migrator account |
| `docs/02-database-design.md` | Table catalogue, relationships, guard proof, seed inventory |
| `src/test/java/com/gsbms/repository/RepositoryIntegrationTest.java` | H2 round-trip and query tests |
| `src/test/java/com/gsbms/config/DemoDataSeederTest.java` | Seed volume, coverage, credential and idempotency tests |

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

**Test totals:** 6 tests, 0 failures, 0 errors (Phase 1).

## Verification log (Phase 2)

| Check | Result |
|---|---|
| Apply `database/schema.sql` with `gsbms_migrator` | Pass — 14 tables created |
| Hibernate `ddl-auto=validate` against MySQL 8.0.44 | Pass — entity mapping matches DDL |
| Dev profile starts and seeds demo data | Pass — 8 users, 10 beneficiaries, 6 schemes, 14 applications, 35 documents, 5 benefits |
| Seed covers every `ApplicationStatus` | Pass — exactly one application per state |
| Password hashes | Pass — all `$2a$12$...`; `Admin@2026` and `Beneficiary@2026` match |
| Live duplicate application insert | Pass — rejected with `ERROR 1062 ... uk_application_one_active` |
| Terminal duplicate application insert | Pass — allowed with `active_pair = NULL` |
| Current-version document counts per application | Pass — matching configured/uploaded states |
| `RepositoryIntegrationTest` | Pass — 4 tests |
| `DemoDataSeederTest` | Pass — 6 tests, including idempotent rerun |
| Full test suite (`scripts\dev.cmd test`) | Pass — 16 tests, 0 failures, 0 errors |
| Packaged JAR starts with `dev` profile | Pass — `/api/health` reports `database: UP` |

**Test totals:** 16 tests, 0 failures, 0 errors.

## Phase 3 file inventory

### Backend

| File | Purpose |
|---|---|
| `security/AppUserDetails.java`, `security/DatabaseUserDetailsService.java`, `security/CurrentUser.java` | Database-backed principal, role authorities, current-user lookup |
| `service/AuthService.java` | Sign-in, public beneficiary registration, self password change |
| `service/UserManagementService.java` | Admin user CRUD, role replacement, status changes, temporary-password reset and self-lockout guards |
| `service/AuthenticationEventsListener.java` | Successful/failed sign-in tracking, configurable temporary lockout |
| `service/PasswordPolicy.java` | Shared password composition policy |
| `controller/AuthController.java`, `controller/UserController.java`, `controller/RoleController.java` | Auth session endpoints, admin account directory, role lookup |
| `dto/auth/*`, `dto/user/*`, `dto/common/PageResponse.java` | Request/response contracts |
| `config/SecurityConfig.java` | Session context, JSON auth manager, public paths, role-scoped page rules |
| `config/DemoDataSeeder.java` | Settings ensured on every start without overwriting administrator values |

### Frontend

| File | Purpose |
|---|---|
| `static/index.html` + `js/pages/login.js` | Sign-in page with live registration availability |
| `static/register.html` + `js/pages/register.js` | Public beneficiary self-registration |
| `static/app.html` + `js/pages/app.js` | Authenticated overview, role summary and password change |
| `static/pages/admin/users.html` + `js/pages/admin-users.js` | User directory, filters, create/edit, roles, status and temporary password dialogs |
| `static/status.html` | Moved public status page, linked from sign-in |
| `static/js/core/auth.js`, `static/js/core/shell.js` | Session helpers, role-aware navigation, logout |
| `static/css/layout.css`, `static/css/components.css` | Auth/app shells, tables, filters, pagination and dialogs |

## Verification log (Phase 3)

| Check | Result |
|---|---|
| Compile with JDK 17 | Pass |
| All seven seeded roles authenticate through `/api/auth/login` | Pass — `AuthenticationAndUserManagementTest` |
| CSRF required for sign-in/logout; session invalidated on logout | Pass |
| Failed-attempt temporary lock | Pass — configurable threshold and duration |
| Administrator creates, updates, re-roles, deactivates and resets a staff account | Pass |
| Administrator cannot change own status/roles or reset own password | Pass |
| Beneficiary role restrictions on staff accounts and linked profiles | Pass |
| Public registration creates linked beneficiary with generated code | Pass |
| Self-registration can be disabled by setting | Pass |
| Password policy and current-password requirement | Pass |
| Page-level role protection (`/pages/admin/**`, `/app.html`) | Pass — `PageAccessSecurityTest` |
| Full test suite | Pass — 33 tests, 0 failures, 0 errors |

## Next phase

Phase 4 — beneficiary management: DEO/admin directory, registration form,
search and status control, beneficiary self-profile, audit coverage and
role/ownership tests.

## Next phase (historical)

Phase 3 — authentication and user management: database-backed user directory,
session sign-in/sign-out, seven-role authorisation rules, password change and
account administration, with MockMvc coverage for every protected route.