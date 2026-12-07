# GSBMS — Project Status

Last updated: 2026-11-16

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
| 4 | Beneficiary management | Complete | Directory, registration, scoped reads, status control, self-profile, account linking |
| 5 | Scheme management | Complete | Catalogue, status control, configurable rules and required documents |
| 6 | Application workflow | Complete | Drafts, submission guards, role queues, claims, verification, corrections, decisions, assignment, cancellation |
| 7 | Document management | Complete | Private storage, validation, SHA-256, versioning, authorised download, per-document review |
| 8 | Eligibility engine | Complete | Typed advisory rule evaluation, persisted explanation, blocking guard, re-check endpoint, workspace panel |
| 9 | Benefit disbursement | Complete | Instalment recording, entitlement and limit guards, payment-state tracking, corrections, history/audit/notifications, administrator closure |
| 10 | Notifications + reports | Complete | Notification centre, role-shaped dashboard, filtered registers, aggregates and CSV export |
| 11 | Full test suite + API documentation | Complete | 159 tests green; service coverage 92.4%; OpenAPI/Swagger, Postman collection and API reference |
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

## Phase 4 file inventory

### Backend

| File | Purpose |
|---|---|
| `dto/beneficiary/*` | Create/update/self-update/status/link requests, summary and detail responses |
| `service/BeneficiaryCodeAllocator.java` | Shared `BEN-YYYY-NNNN` allocator used by registration and staff creation |
| `service/NotificationService.java` | In-app notification helper for linked accounts |
| `service/BeneficiaryService.java` | Directory, registration, maintenance, status, self-service, linking and scoped read gates |
| `controller/BeneficiaryController.java` | REST endpoints and role rules |
| `repository/BeneficiaryRepository.java` | Detail graph, own-record lookup, district list, account fetch |
| `repository/ApplicationRepository.java` | Assignment existence checks for scoped staff reads |

### Frontend

| File | Purpose |
|---|---|
| `static/pages/shared/beneficiaries.html` + `js/pages/beneficiaries.js` | Shared directory, filters, detail and management dialogs |
| `static/pages/beneficiary/profile.html` + `js/pages/beneficiary-profile.js` | Beneficiary self-service profile |
| `static/js/core/shell.js` | Role-aware directory and profile navigation |

## Verification log (Phase 4)

| Check | Result |
|---|---|
| DEO registers a citizen and generates a code | Pass — `BeneficiaryManagementTest` |
| Validation, duplicate phone/DOB and role gates | Pass |
| Beneficiary can read/update only their own record (IDOR) | Pass — `403 BENEFICIARY_RECORD_FORBIDDEN` |
| Self-update ignores staff-controlled fields | Pass |
| Verifier/officer/disbursement reads require matching assignments | Pass |
| Administrator status change and linked-account notification | Pass |
| Administrator account linking grants the beneficiary role | Pass |
| Page-level access for directory and profile | Pass — `PageAccessSecurityTest` |
| Full test suite | Pass — 45 tests, 0 failures, 0 errors |

## Phase 5 file inventory

### Backend

| File | Purpose |
|---|---|
| `dto/scheme/*` | Create/update/status requests, rule and document replacement requests, responses |
| `service/EligibilityRuleValidator.java` | Field/operator compatibility and numeric value checks |
| `service/SchemeCodeAllocator.java` | Sequential `SCH-YYYY-NNN` codes |
| `service/SchemeService.java` | Visibility scoping, creation, update, status, rule/document replacement and audit |
| `controller/SchemeController.java` | Catalogue, configuration and status endpoints with role gates |
| `repository/SchemeRepository.java` | Detail fetch graph, filtered catalogue search, code-sequence probe |

### Frontend

| File | Purpose |
|---|---|
| `static/pages/shared/schemes.html` + `js/pages/schemes.js` | Catalogue, detail, create/edit, status and configuration dialogs |
| `static/js/core/shell.js` | "Schemes" navigation entry for every authenticated role |

## Verification log (Phase 5)

| Check | Result |
|---|---|
| Officer creates a draft scheme with generated code and audit row | Pass — `SchemeManagementTest` |
| Beneficiaries and DEOs see only active schemes; drafts return `404` | Pass |
| Officers and report officers see draft and inactive schemes | Pass |
| Configuration role gates and administrator-only status changes | Pass |
| Duplicate names, reversed windows and invalid instalments rejected | Pass |
| Rule compatibility, numeric validation and value normalisation | Pass |
| Duplicate document types rejected; replacement ordering preserved | Pass |
| Activation makes a draft visible to beneficiaries | Pass |
| Scheme catalogue page protection | Pass — `PageAccessSecurityTest` |
| Full test suite | Pass — 54 tests, 0 failures, 0 errors |

## Phase 6 file inventory

### Backend

| File | Purpose |
|---|---|
| `dto/application/*` | Create/update/withdraw/cancel/assign/verification/decision requests; summary, detail, history and embedded responses |
| `domain/enums/VerificationOutcome.java`, `ReviewDecision.java` | Verification and review outcome sets |
| `service/ApplicationCodeAllocator.java` | Sequential `APP-YYYY-NNNNNN` codes |
| `service/ApplicationWorkflowService.java` | Lifecycle transitions, role/queue scoping, ownership and assignment guards, history, notifications and audit |
| `controller/ApplicationController.java` | Application action endpoints and role gates |
| `repository/ApplicationRepository.java` | Role-scoped searches, duplicate live-claim probe, workflow fetch graph |
| `repository/ApplicationHistoryRepository.java` | Ordered timeline and DEO creator lookup |
| `domain/enums/ApplicationAction.java`, `AuditAction.java` | New timeline and audit actions |

### Frontend

| File | Purpose |
|---|---|
| `static/pages/shared/applications.html` + `js/pages/applications.js` | Role-aware queue, detail, timeline, draft, verification, decision, withdrawal, cancellation and assignment flows |
| `static/js/core/shell.js` | "Applications" navigation entry for every authenticated role |
| `static/css/components.css` | Timeline component styles |

## Verification log (Phase 6)

| Check | Result |
|---|---|
| Beneficiary draft creation, submission, timeline, audit and notification | Pass — `ApplicationWorkflowTest` |
| Beneficiary IDOR protection for create, detail and history | Pass |
| One live application per beneficiary/scheme; terminal release | Pass |
| DEO creation on behalf and creator-only draft actions | Pass |
| Inactive beneficiary, closed window, missing documents and ineligibility guards | Pass |
| Verifier/officer claims, separation of duties and approval queuing | Pass |
| Two-stage correction cycle, rejection and re-application | Pass |
| Invalid transitions and terminal cancellation rejection | Pass |
| Administrator assignment, cancellation reason and audit coverage | Pass |
| Role-scoped work queues across all seven roles | Pass |
| Applications page protection | Pass — `PageAccessSecurityTest` |
| Full test suite | Pass — 65 tests, 0 failures, 0 errors |

## Phase 7 file inventory

### Backend

| File | Purpose |
|---|---|
| `domain/enums/DocumentDecision.java` | `VERIFY` and `REJECT` document review outcomes |
| `dto/document/DocumentResponse.java` | Version metadata, label, mandatory flag, uploader and reviewer |
| `dto/document/DocumentDecisionRequest.java` | Review request with remark validation |
| `dto/document/DocumentFile.java` | Authorised download payload |
| `service/DocumentStorageService.java` | Private storage, path containment, extension/content-type/magic-byte/size validation, SHA-256 and integrity checks |
| `service/ApplicationWorkflowService.java` | Document listing, upload, supersession, review and download with role scoping |
| `controller/ApplicationController.java` | Multipart upload, listing, download and review endpoints |
| `dto/application/ApplicationSchemeResponse.java` | Scheme required-document set embedded in application detail |
| `dto/application/ApplicationDetailResponse.java` | Uploaded document versions embedded in application detail |
| `domain/enums/AuditAction.java` | `DOCUMENT_DOWNLOADED` audit action |

### Frontend

| File | Purpose |
|---|---|
| `static/pages/shared/applications.html` + `js/pages/applications.js` | Documents panel, required-document checklist, version history, upload/replace and verifier review dialogs |

### Tests and documentation

| File | Purpose |
|---|---|
| `src/test/java/com/gsbms/integration/DocumentManagementTest.java` | 7 integration tests for uploads, validation, versioning, guards, review and downloads |
| `src/test/resources/application-test.yml` | Isolated `target/test-uploads` storage root |
| `docs/07-document-management.md` | Storage design, validation rules, permissions, endpoints, UI and test guide |

## Verification log (Phase 7)

| Check | Result |
|---|---|
| Valid upload creates version 1 and stores metadata | Pass — `DocumentManagementTest` |
| Re-upload supersedes the previous current row and creates version 2 | Pass |
| Download streams the authorised file with attachment headers and audit row | Pass |
| Disallowed extension, fake PDF, unconfigured type and oversize file rejected | Pass |
| Submission blocked until mandatory documents exist | Pass |
| Verification and approval blocked until mandatory documents are verified | Pass |
| Only the assigned verifier reviews a pending current version | Pass |
| Rejection requires remarks, blocks completion and unlocks after correction | Pass |
| Download scoping for owner, DEO, administrator and unrelated beneficiary | Pass |
| SHA-256 mismatch returns `409 DOCUMENT_INTEGRITY_FAILED` | Pass |
| Owner/creating-DEO-only uploads and editable-state guard | Pass |
| Full test suite | Pass — 81 tests, 0 failures, 0 errors |

## Phase 8 file inventory

### Backend

| File | Purpose |
|---|---|
| `service/EligibilityRuleEvaluator.java` | Typed comparison of one configured rule with the beneficiary record, including case-insensitive text, `IN`, inclusive `BETWEEN` and missing-value handling |
| `service/EligibilityService.java` | Evaluates the active rule set, builds the summary and advisory notice, and applies the verdict to the application |
| `dto/eligibility/EligibilityRuleOutcome.java` | One comparison with expected value, recorded value, outcome, rule message and note |
| `dto/eligibility/EligibilityAssessment.java` | Verdict, timestamp, rule outcomes and the persisted JSON explanation document |
| `exception/EligibilityBlockedException.java` | Non-rollback conflict so the blocking verdict is committed |
| `service/ApplicationWorkflowService.java` | Evaluation on create, scheme change, submit, resubmit and manual re-check; blocking guard; actor-role resolution |
| `controller/ApplicationController.java` | `POST /api/applications/{id}/eligibility-check` |
| `config/DemoDataSeeder.java` | Ensures `applications.eligibility-blocking-enabled` without overwriting administrator values |
| `src/test/java/com/gsbms/config/DemoDataSeederTest.java` | Updated to 11 system settings and the blocking flag |
| `src/test/java/com/gsbms/integration/ApplicationWorkflowTest.java` | Updated for evaluation on draft creation and blocking on a configured rule |

### Frontend

| File | Purpose |
|---|---|
| `static/js/pages/applications.js` | Eligibility panel: advisory notice, verdict badge, checked time, summary, per-condition table and re-check action |
| `static/js/pages/schemes.js` | Advisory note under the configured conditions |

### Tests and documentation

| File | Purpose |
|---|---|
| `src/test/java/com/gsbms/integration/EligibilityManagementTest.java` | 9 integration tests for evaluation, explanation, blocking, re-checks, permissions and lifecycle guards |
| `docs/08-eligibility-engine.md` | Evaluation rules, persistence, blocking, permissions, UI and test guide |

## Verification log (Phase 8)

| Check | Result |
|---|---|
| Draft creation evaluates every active rule and stores an explanation | Pass — `EligibilityManagementTest` |
| Failed conditions name the configured and recorded values | Pass |
| Blocking is enabled by default and returns `409 APPLICATION_INELIGIBLE` | Pass |
| The blocking verdict and timeline row survive the non-rollback conflict | Pass |
| Disabling the setting allows submission without hiding the verdict | Pass |
| Manual re-check refreshes the verdict after the beneficiary record changes | Pass |
| Inactive rules are ignored and a rule-free scheme is advisory eligible | Pass |
| Every field and operator is compared with typed, case-insensitive logic | Pass |
| Missing text detail fails the condition instead of silently passing | Pass |
| Re-check permissions and the closed-state guard are enforced | Pass |
| Timeline and audit rows are written for each evaluation | Pass |
| Full test suite | Pass – 81 tests, 0 failures, 0 errors |

## Phase 9 file inventory

### Backend

| File | Purpose |
|---|---|
| `service/DisbursementService.java` | Recording and correction rules, entitlement/instalment/amount/date guards, row-locked instalment allocation, status recomputation, history, audit and beneficiary notifications |
| `controller/BenefitController.java` | `GET`/`POST /api/applications/{id}/benefits` and `PATCH /api/benefits/{id}` |
| `dto/disbursement/RecordDisbursementRequest.java` | New instalment request with amount, date, payment status and text limits |
| `dto/disbursement/UpdateDisbursementRequest.java` | Partial correction request |
| `dto/disbursement/DisbursementResponse.java` | One instalment, including the recording officer |
| `dto/disbursement/DisbursementSummaryResponse.java` | Aggregate totals, limits, next instalment, action hint, advisory note and records |
| `dto/application/CloseApplicationRequest.java` | Optional reason for administrative closure |
| `dto/application/ApplicationDetailResponse.java` | Role-scoped `disbursement` summary on application detail |
| `service/ApplicationWorkflowService.java` | Embeds the summary in detail responses and adds administrator `close()` |
| `controller/ApplicationController.java` | `POST /api/applications/{id}/close` restricted to administrators |
| `repository/ApplicationRepository.java` | `findForUpdateById` with `PESSIMISTIC_WRITE` for safe instalment allocation |
| `repository/BenefitRepository.java` | Instalment listing with the recording officer fetched |

No schema change was required; the Phase 2 `benefits` table already carries the
unique instalment key, amount check and indexes.

### Frontend

| File | Purpose |
|---|---|
| `static/pages/shared/applications.html` | Disbursement record/update dialog |
| `static/js/pages/applications.js` | Disbursement panel, totals, instalment table, record/update actions, payment badges, close action and role gating |

### Tests and documentation

| File | Purpose |
|---|---|
| `src/test/java/com/gsbms/integration/DisbursementManagementTest.java` | 13 integration tests for recording, totals, limits, dates, corrections, permissions, lifecycle guards, read scoping, closure and end-to-end approval-to-payment |
| `docs/09-benefit-disbursement.md` | Rules, permissions, API, error codes, trail, UI and test guide |

## Verification log (Phase 9)

| Check | Result |
|---|---|
| Instalments accumulate to `PARTIALLY_DISBURSED`, then `DISBURSED` at the entitlement | Pass – `DisbursementManagementTest` |
| Instalment numbers are derived sequentially and history is ordered | Pass |
| Single-payment scheme completes and rejects a further record | Pass |
| Instalment limit rejects an extra record while a payment is pending | Pass |
| Amount cap reports the remaining schedulable amount | Pass |
| `PENDING`/`PARTIAL` do not count as paid; correction to `COMPLETED` advances the claim | Pass |
| Future dates rejected for completed/partial payments, allowed for pending | Pass |
| Zero, over-precision, missing status and missing date rejected | Pass |
| Correction recalculation, `NO_CHANGES`, over-entitlement correction and type/amount change | Pass |
| Null and zero entitlement blocked with a clear error and panel warning | Pass |
| Only `DISBURSEMENT_OFFICER` writes; every other role receives 403 | Pass |
| Unapproved, rejected, withdrawn, cancelled, closed and already-disbursed states receive 409 | Pass |
| Historical `APPROVED` rows remain disbursable | Pass |
| Read scoping for owner, other beneficiary, admin, reports, DEO, verifier and assigned/officer | Pass |
| Closed claims stay readable but reject records and corrections | Pass |
| Administrator closure rules, double closure, terminal closure and freeze | Pass |
| End-to-end flow reaches the payment queue and finishes `DISBURSED` | Pass |
| Manual browser check of the panel, record/update dialogs, validation errors and administrator close action | Pass |
| Full test suite | Pass – 94 tests, 0 failures, 0 errors |

## Phase 10 file inventory

### Backend

| File | Purpose |
|---|---|
| `controller/NotificationController.java` | Paged notification list, unread count, mark-one-read and mark-all-read |
| `service/NotificationQueryService.java` | Ownership-scoped notification reads and updates |
| `controller/ReportController.java` | Role-shaped `GET /api/reports/dashboard`, register, aggregate and CSV endpoints with method-level role rules |
| `service/ReportService.java` | Role-shaped dashboard, scoped registers, scheme performance, date validation and exports |
| `service/ReportCsvWriter.java` | UTF-8 BOM, RFC 4180 quoting and formula-injection neutralisation |
| `service/BusinessDate.java` | Configurable `app.business-zone` calendar shared by reports and workflow checks |
| `dto/report/*` | Dashboard, queue, register and aggregate response records |
| `dto/notification/*` | Notification and unread-count response records |
| `repository/ApplicationRepository.java` | `searchReport`, queue counts and `schemeTotals` |
| `repository/BeneficiaryRepository.java` | `searchReport` with district, category, status and date filters |
| `repository/BenefitRepository.java` | `searchReport`, beneficiary/scheme sums and payment-status summary |

### Frontend

| File | Purpose |
|---|---|
| `static/pages/shared/reports.html` + `js/pages/reports.js` | Tabbed registers, filters, KPI cards, bar charts, pagination and CSV download |
| `static/pages/shared/notifications.html` + `js/pages/notifications.js` | Notification table, unread filter and read actions |
| `static/app.html` + `js/pages/app.js` | Role-shaped dashboard, work-queue cards and the notification panel |
| `static/css/components.css` | Tab bar, queue cards, notification panel, charts and empty-state text |
| `static/js/core/shell.js` | Reports and notifications navigation entries |

### Tests and documentation

| File | Purpose |
|---|---|
| `src/test/java/com/gsbms/integration/NotificationAndReportTest.java` | 10 integration tests for notification ownership, dashboard shapes, register scoping and filters, date validation, CSV escaping and export permissions |
| `src/test/java/com/gsbms/integration/PageAccessSecurityTest.java` | Reports and notifications page access |
| `src/test/java/com/gsbms/integration/ApplicationWorkflowTest.java` | Business-calendar boundary now resolved through `BusinessDate` |
| `docs/10-notifications-and-reports.md` | Notification, dashboard, report, CSV and permissions guide |

## Verification log (Phase 10)

| Check | Result |
|---|---|
| Notifications list only the signed-in user's rows | Pass — `NotificationAndReportTest` |
| Another user's notification cannot be read or marked read | Pass — `404 NOTIFICATION_NOT_FOUND` |
| Mark-one-read, mark-all-read and unread count reflect persisted state | Pass |
| Unread count exposes the configured poll interval | Pass — 30 seconds by default |
| Beneficiary dashboard contains only self-scoped counts and received amount | Pass |
| Administrator and report-officer dashboards include system totals | Pass |
| Operational staff receive queue counters without global figures | Pass |
| Application register applies status, scheme, eligibility, text and date filters | Pass |
| Application register honours verifier, officer and disbursement scope | Pass |
| Beneficiary, scheme and disbursement reports reject roles outside their matrix | Pass |
| Inverted date ranges return `400 INVALID_REPORT_RANGE` | Pass |
| CSV starts with a UTF-8 BOM and quotes commas and embedded quotes | Pass |
| Formula-leading cells receive the apostrophe prefix | Pass |
| CSV exports apply the visible filters and reject non-report roles | Pass |
| Reports page is staff-only; notifications page is open to every signed-in role | Pass — `PageAccessSecurityTest` |
| Business-calendar day boundary fixes the earlier UTC failure | Pass |
| Full test suite | Pass — 107 tests, 0 failures, 0 errors |

## Phase 11 file inventory

### Build, configuration and security

| File | Purpose |
|---|---|
| `pom.xml` | Adds springdoc-openapi 2.8.13 and JaCoCo 0.8.13 (`prepare-agent`, `report` at `verify`, no failing threshold) |
| `src/main/java/com/gsbms/config/OpenApiConfig.java` | OpenAPI title/version/description plus session-cookie and `X-XSRF-TOKEN` security schemes |
| `src/main/java/com/gsbms/config/SecurityConfig.java` | Public GET matchers for `/v3/api-docs/**`, `/swagger-ui/**`, `/swagger-ui.html`; business routes stay protected |
| `src/main/resources/application-prod.yml` | `springdoc.api-docs.enabled=false` and `springdoc.swagger-ui.enabled=false` |

### Unit tests (35)

| File | Purpose |
|---|---|
| `src/test/java/com/gsbms/service/PasswordPolicyTest.java` | 7 tests: character classes, length bounds, username reuse, confirmation mismatch |
| `src/test/java/com/gsbms/service/BusinessDateTest.java` | 4 tests: `Asia/Kolkata` zone, UTC day flip, inclusive/exclusive date bounds |
| `src/test/java/com/gsbms/service/ReportCsvWriterTest.java` | 7 tests: BOM, CRLF, RFC 4180 quoting and formula-injection prefix |
| `src/test/java/com/gsbms/service/EligibilityRuleEvaluatorTest.java` | 8 tests: every rule field/operator, case-insensitive text, missing and malformed rules |
| `src/test/java/com/gsbms/service/EligibilityRuleValidatorTest.java` | 9 tests: valid/invalid operator-field combinations, numeric parsing, indexed errors |

### Security and documentation tests

| File | Purpose |
|---|---|
| `src/test/java/com/gsbms/integration/SeparationOfDutiesTest.java` | 14 tests: scheme officer cannot verify, verifier cannot decide, disbursement officer cannot approve, DEO cannot advance, beneficiary IDOR, report officer read-only, administrator-only user/role/assignment |
| `src/test/java/com/gsbms/integration/OpenApiDocumentationTest.java` | 3 tests: OpenAPI JSON, Swagger UI reachability, business endpoints still `401` without a session |

### Documentation and API collection

| File | Purpose |
|---|---|
| `docs/01-api-reference.md` | Auth/CSRF flow, roles, error contract, enums, every endpoint group, dashboard/CSV rules and known limitations |
| `docs/03-test-plan-and-results.md` | Test inventory, separation-of-duties matrix, Postman folder map, Phase 11 results and coverage |
| `docs/postman/GSBMS.postman_collection.json` | 106 requests in 10 ordered folders with a collection-level CSRF pre-request script |
| `docs/postman/GSBMS.postman_environment.json` | Local host and fictional demo credentials |
| `docs/postman/sample-document.png` | Upload fixture for the document requests |

## Verification log (Phase 11)

| Check | Result |
|---|---|
| Full `verify` build | Pass — **BUILD SUCCESS**, 159 tests, 0 failures, 0 errors, 0 skipped, 01:10 min |
| Unit tests | Pass — 35 tests across five new classes |
| Separation of duties | Pass — 14 negative role/IDOR tests with distinct domain error codes |
| OpenAPI document | Pass — `/v3/api-docs` returns `200` with title `GSBMS API`, version `0.1.0` and the two security schemes |
| Swagger UI | Pass — `/swagger-ui/index.html` served; `/swagger-ui.html` redirects; docs disabled in `prod` |
| Protected API boundary unchanged | Pass — business endpoints return `401 UNAUTHENTICATED` without a session |
| Service-layer line coverage | **92.4 %** (2,422 / 2,621), target ≥ 80 % |
| Service-layer branch coverage | 73.1 % (776 / 1,062) |
| Overall line coverage | 91.8 % (4,089 / 4,456) |
| Coverage report | `target/site/jacoco/index.html`, `target/site/jacoco/jacoco.csv` |
| Build log | `target/phase11-verify.log` |
| Postman collection | 106 requests, 10 folders; JSON validated with `ConvertFrom-Json` |
| API reference drift check | `CSRF_TOKEN_INVALID` and `AUTHENTICATION_FAILED` documented from the actual handlers |

## Practical feature check (running application)

Run on 2026-11-16 against the `dev` profile at `http://localhost:8080` with a
scripted end-to-end harness (`target/feature-check.ps1`, log in
`target/feature-check.log`, machine-readable results in
`target/feature-check-results.json`). The harness signs in as every demo role
and drives the real HTTP API and protected pages, including negative and
separation-of-duties cases. The database was dumped to
`target/demo-backup-before-check.sql` before the check and restored afterwards;
the restored demo database has 8 users, 10 beneficiaries, 6 schemes,
16 applications, 36 documents, 5 benefits and 17 notifications.

| Group | Checks | Result |
|---|---|---|
| Public endpoints and OpenAPI/Swagger | 3 | Pass |
| Authentication, CSRF, session and account linking | 43 | Pass |
| Administrator: users, roles, self-guards, registers and CSV exports | 33 | Pass |
| Beneficiary and scheme master data | 22 | Pass |
| Applications, eligibility, assignment, verification, decisions and closure | 32 | Pass |
| Documents: upload, validation, download, review, versioning and correction | 16 | Pass |
| Disbursements: instalments, entitlement limits, correction and summary | 7 | Pass |
| Beneficiary self-service, IDOR blocks and notifications | 14 | Pass |
| Page access rules and logout | 7 | Pass |
| **Total** | **177** | **All pass** |

The exercise found documentation drift rather than application defects:

- The self-protection guards and `LAST_ADMINISTRATOR` return `409`, not `403`.
- Document validation returns `400` for `DOCUMENT_TYPE_NOT_ALLOWED`,
  `DOCUMENT_TYPE_MISMATCH`, `DOCUMENT_CONTENT_INVALID` and the service-level
  `DOCUMENT_TOO_LARGE`; the servlet multipart limit returns `413 FILE_TOO_LARGE`.
- Withdrawal is allowed only from `DRAFT` and `NEEDS_CORRECTION`, matching the
  workflow design.

`docs/01-api-reference.md` and `docs/demo-accounts.md` were corrected to match
the observed behaviour.

## Next phase

Phase 12 — deployment and runbook: produce the production configuration
checklist, package and run the JAR against a fresh MySQL instance, document
backup/restore and operational procedures, and record the final acceptance
walkthrough.

## Next phase (historical)

Phase 9 – benefit disbursement: instalment recording against approved
applications, entitlement and instalment-limit validation,
`PENDING`/`PARTIAL`/`COMPLETED`/`FAILED` tracking, lifecycle updates,
administrator closure, and the accompanying audit trail, notifications, tests
and documentation.

Phase 8 – eligibility engine: typed advisory evaluation against the beneficiary
record, persisted result and explanation, a role-scoped re-check endpoint,
submission blocking with an auditable verdict, and eligibility presentation in
the application workspace and scheme catalogue.

Phase 7 — document management: validated private uploads, SHA-256 integrity,
immutable version history, authorised downloads and per-document verifier
decisions.

Phase 6 — application workflow: draft creation, submission guards, role-scoped
queues, verification and review transitions, history timeline and the
duplicate-claim guard.

Phase 5 — scheme management: catalogue, status control, eligibility-rule and
required-document configuration.

Phase 4 — beneficiary management: DEO/admin directory, registration form,
search and status control, beneficiary self-profile, audit coverage and
role/ownership tests.

Phase 3 — authentication and user management: database-backed user directory,
session sign-in/sign-out, seven-role authorisation rules, password change and
account administration, with MockMvc coverage for every protected route.