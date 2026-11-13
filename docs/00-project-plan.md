# GSBMS — Project Plan and Architecture (v1.0)

| Item | Value |
|---|---|
| Project | Government Scheme Beneficiary Management System (GSBMS) |
| Type | Academic software prototype (fictional data only) |
| Status | **Awaiting user approval — no code written yet** |
| Date | 2026-11-13 |
| Author | Engineering team (AI agent) |

> This document is the pre-implementation deliverable requested in Section 16 of the
> specification. Nothing here is final until the owner approves it and answers the
> open decisions in Section 15.

---

## 1. Understanding of the project

GSBMS is a **single deployable web application** that digitises the full life of a
government welfare scheme claim, from beneficiary registration to money in hand, with
strict separation of duties between seven roles.

The system is not a dashboard demo. It must be a working three-tier application:

1. **Browser UI** (HTML5 + CSS3 + vanilla ES modules) served by the backend.
2. **Spring Boot REST API** with authentication, role checks, workflow rules, and
   validation enforced server-side.
3. **MySQL 8** database with normalised tables, foreign keys, unique constraints,
   indexes, and an audit trail.

The single most important non-functional requirement is **integrity of the claim
lifecycle**: no role may perform another role's action through the UI or by hand-crafting
an API request, and every state change must be recorded with actor, timestamp, and
reason.

### Core problem being solved
- Manual paperwork and disconnected records.
- Slow, opaque application processing.
- Beneficiaries unable to find or track schemes.
- Verification/approval/disbursement performed by people without the authority to do so.
- No reliable history for audit or reporting.

### Explicit scope boundaries
- **Fictional data only.** No connection to any real government database.
- **No official status.** Automated eligibility results are advisory configuration-driven
  checks, never an official eligibility determination.
- No Aadhaar/DigiLocker/UIDAI/identity-provider integration (not specified, not invented).
- No SMS/email provider (in-app notifications only; extension points documented).
- No payment gateway (disbursement is a recorded administrative event, not a transfer).

---

## 2. Technology stack

### 2.1 As specified (locked)

| Layer | Technology |
|---|---|
| Language | Java 17 |
| Framework | Spring Boot 3.x |
| Security | Spring Security 6, BCrypt, session-based auth, RBAC |
| Persistence | Spring Data JPA / Hibernate |
| Build | Maven |
| API | REST / JSON |
| Frontend | HTML5, CSS3, vanilla JavaScript (ES modules), Fetch API |
| Database | MySQL 8.x |
| Tests | JUnit 5, Spring Boot Test, MockMvc, Postman |
| VCS | Git |

### 2.2 Libraries added inside the allowed stack (not frameworks)

| Library | Purpose | Justification |
|---|---|---|
| `spring-boot-starter-validation` | Bean Validation | Server-side validation is mandatory |
| `mysql-connector-j` | JDBC driver | MySQL connectivity |
| `spring-security-test` | Test helpers | Security integration tests |
| `h2` (test scope only) | In-memory DB for automated tests | No Docker/MySQL guaranteed on CI machines |
| `springdoc-openapi-starter-webmvc-ui` | Generate OpenAPI docs at `/swagger-ui` | API documentation deliverable (optional, can be dropped) |

**No** React/Angular/Vue/Node/Python/Lombok-free? Lombok is a compile-time annotation
processor for Java; proposed as optional convenience only — default is **no Lombok** so
the code is plain Java and readable by examiners. Confirmed as a decision item.

### 2.3 Environment findings on this machine (2026-11-13)

| Tool | Required | Found | Consequence |
|---|---|---|---|
| Java | JDK 17 | **JRE 25 only, no `javac`** | Cannot compile. Must install a JDK. |
| Maven | 3.9+ | **Not installed** | Will use Maven Wrapper (`mvnw`) so global Maven is unnecessary. |
| MySQL | 8.x | **Not installed** | Must install MySQL 8 (or MariaDB 10.6+ compatible mode). |
| Docker | optional | **Not installed** | Rules out Testcontainers and Docker-based MySQL. |
| Git | any | Installed (`C:\Program Files\Git`) | Ready. |

This is a hard Phase 1 blocker; see Decision D1.

---

## 3. Proposed system architecture

### 3.1 Runtime view

```
┌──────────────────────────────────────────────────────────────────────┐
│ Browser (same origin: http://localhost:8080)                         │
│  HTML pages  +  CSS  +  ES-module JS  +  fetch() with session cookie │
└───────────────────────────────┬──────────────────────────────────────┘
                                │ HTTPS in prod / HTTP localhost in dev
                                ▼
┌──────────────────────────────────────────────────────────────────────┐
│ Spring Boot 3 application (single JAR)                               │
│                                                                      │
│  Static resource layer  →  src/main/resources/static                 │
│  Page access interceptor (deny role folders by URL)                  │
│                                                                      │
│  Security filter chain                                               │
│    Session cookie (HttpOnly, SameSite=Lax) + CSRF token              │
│    Authentication → AppUserDetails (roles from DB)                   │
│    @PreAuthorize role gates + ownership checks in services           │
│                                                                      │
│  Controllers (thin)  →  Services (workflow + rules, @Transactional)   │
│                     →  Repositories (Spring Data JPA)                │
│                     →  AuditService / NotificationService            │
│                                                                      │
│  GlobalExceptionHandler → consistent JSON error body                 │
│  File storage service → local disk, outside web root, UUID names     │
└───────────────────────────────┬──────────────────────────────────────┘
                                │ JDBC (pooled, least-privilege user)
                                ▼
┌──────────────────────────────────────────────────────────────────────┐
│ MySQL 8 — gsbms schema (14 tables + lookup/enum constraints)         │
└──────────────────────────────────────────────────────────────────────┘
```

### 3.2 Key architectural decisions

| # | Decision | Rationale |
|---|---|---|
| A1 | **Single Maven module**, frontend served from `static/` | No CORS, no separate server, no Node; cookies work naturally; simplest deployment. |
| A2 | **Server-side HTTP session** (not JWT) | Specification explicitly names "session management"; logout truly invalidates; no token storage in JS; simplest secure design for a server-rendered-static UI. |
| A3 | **CSRF protection on** with `XSRF-TOKEN` cookie + `X-XSRF-TOKEN` header | Session cookies require CSRF defence. |
| A4 | **Package-by-layer** at top level (`controller/service/repository/entity/dto`) | Matches Section 11 literally; each layer is easy to grade. |
| A5 | **State machine in one service** (`ApplicationWorkflowService`) | Single source of truth for legal transitions; unit-testable; no controller can bypass it. |
| A6 | **Configurable eligibility rule engine** driven by `scheme_eligibility_rules` rows | Specification forbids inventing scheme rules; rules are data entered by admins. |
| A7 | **Documents stored on disk**, metadata in DB, downloads via authorised endpoint | No public URLs; path traversal and type/size checks. |
| A8 | **All write operations audited** through an explicit `AuditService` call inside the transaction | Auditable, testable, no AOP magic. |
| A9 | **Optimistic locking** (`@Version`) on `applications`, `schemes`, `beneficiaries` | Prevents two officers overwriting each other's decisions. |
| A10 | **Schema owned by SQL scripts**; Hibernate `ddl-auto=validate` | Database design is a graded deliverable; no accidental schema drift. Tests use `create-drop` + H2. |

### 3.3 Request lifecycle (example: officer approves an application)

1. `PATCH /api/applications/42/decision` with `{ "decision": "APPROVED", "remarks": "..." }`
2. Security filter validates session + CSRF header; `@PreAuthorize("hasRole('SCHEME_OFFICER')")`.
3. Controller validates body (`@Valid`), resolves current user, calls service.
4. Service loads application, verifies:
   - status is `UNDER_REVIEW`;
   - caller is the assigned officer (or admin);
   - all mandatory documents are `VERIFIED`;
   - optimistic-lock version matches (handled by JPA).
5. Service updates status, decision fields, writes `application_history`, creates a
   notification for the beneficiary, writes an `audit_events` row — all in one transaction.
6. Response `200` with updated application DTO. Any guard failure → `409` or `403` with a
   machine-readable error code.

---

## 4. Folder structure

Final layout (all paths relative to `C:\Users\rithvikesh\Documents\SE_project`):

```
SE_project/
├── pom.xml
├── mvnw
├── mvnw.cmd
├── .mvn/wrapper/maven-wrapper.properties
├── .gitignore
├── README.md
├── docs/
│   ├── 00-project-plan.md              ← this document
│   ├── 01-api-reference.md             ← generated/curated in Phase 11
│   ├── 02-database-design.md
│   ├── 03-test-plan-and-results.md
│   ├── 04-deployment-guide.md
│   └── postman/GSBMS.postman_collection.json
├── database/
│   ├── schema.sql                      ← complete MySQL 8 DDL
│   ├── seed.sql                        ← reference seed data (fictional)
│   └── backup-restore.md
├── storage/
│   └── uploads/                        ← runtime document storage (gitignored)
└── src/
    ├── main/
    │   ├── java/com/gsbms/
    │   │   ├── GsbmsApplication.java
    │   │   ├── config/
    │   │   │   ├── SecurityConfig.java
    │   │   │   ├── FileStorageConfig.java
    │   │   │   ├── WebConfig.java
    │   │   │   ├── PageAccessInterceptor.java
    │   │   │   └── DemoDataSeeder.java          (dev profile only)
    │   │   ├── security/
    │   │   │   ├── AppUserDetails.java
    │   │   │   ├── AppUserDetailsService.java
    │   │   │   ├── SecurityUtils.java
    │   │   │   ├── RestAuthenticationEntryPoint.java
    │   │   │   └── RestAccessDeniedHandler.java
    │   │   ├── domain/enums/
    │   │   │   ├── RoleCode.java
    │   │   │   ├── ApplicationStatus.java
    │   │   │   ├── ApplicationAction.java
    │   │   │   ├── DocumentStatus.java
    │   │   │   ├── SchemeStatus.java
    │   │   │   ├── EligibilityResult.java
    │   │   │   ├── PaymentStatus.java
    │   │   │   ├── BenefitType.java
    │   │   │   ├── RuleField.java  RuleOperator.java
    │   │   │   └── NotificationType.java  AuditAction.java
    │   │   ├── entity/
    │   │   │   ├── UserAccount.java   Role.java
    │   │   │   ├── Beneficiary.java
    │   │   │   ├── Scheme.java  SchemeEligibilityRule.java  SchemeRequiredDocument.java
    │   │   │   ├── Application.java  ApplicationHistory.java
    │   │   │   ├── Document.java      Benefit.java
    │   │   │   ├── Notification.java  AuditEvent.java  SystemSetting.java
    │   │   ├── repository/               (one interface per entity)
    │   │   ├── dto/
    │   │   │   ├── request/  (…Request.java)
    │   │   │   ├── response/ (…Response.java)
    │   │   │   └── common/   (ApiError, PageResponse)
    │   │   ├── mapper/                   (manual entity ↔ DTO mappers)
    │   │   ├── service/
    │   │   │   ├── AuthService.java  UserService.java  BeneficiaryService.java
    │   │   │   ├── SchemeService.java  ApplicationService.java
    │   │   │   ├── ApplicationWorkflowService.java
    │   │   │   ├── EligibilityService.java  DocumentStorageService.java
    │   │   │   ├── DisbursementService.java  NotificationService.java
    │   │   │   ├── ReportService.java  AuditService.java  SettingsService.java
    │   │   │   └── impl/                 (implementations)
    │   │   ├── controller/
    │   │   │   ├── AuthController  UserController  BeneficiaryController
    │   │   │   ├── SchemeController  ApplicationController  DocumentController
    │   │   │   ├── BenefitController  NotificationController
    │   │   │   └── ReportController  AuditController  SettingsController
    │   │   ├── exception/
    │   │   │   ├── GlobalExceptionHandler.java
    │   │   │   ├── ApiException.java  ResourceNotFoundException.java
    │   │   │   ├── BusinessRuleException.java  InvalidStateTransitionException.java
    │   │   │   └── FileStorageException.java
    │   │   ├── validation/               (custom constraints)
    │   │   └── util/                     (CodeGenerator, CsvWriter, Hashing, Dates)
    │   └── resources/
    │       ├── application.yml
    │       ├── application-dev.yml
    │       ├── application-prod.yml
    │       ├── application-test.yml
    │       └── static/
    │           ├── index.html                    (login)
    │           ├── register.html
    │           ├── css/
    │           │   ├── base.css  layout.css  components.css
    │           │   ├── auth.css  dashboard.css
    │           ├── js/
    │           │   ├── core/  api.js  auth.js  session.js  ui.js
    │           │   │           validation.js  format.js  guard.js
    │           │   ├── components/  nav.js  toast.js  modal.js  table.js
    │           │   │                pagination.js  notification-bell.js
    │           │   └── pages/
    │           │       ├── beneficiary/  deo/  verifier/  officer/
    │           │       ├── disbursement/ reports/  admin/  shared/
    │           ├── pages/
    │           │   ├── beneficiary/  dashboard.html  schemes.html  scheme.html
    │           │   │                 applications.html  application.html
    │           │   │                 profile.html  benefits.html  notifications.html
    │           │   ├── deo/          dashboard.html  beneficiaries.html
    │           │   │                 beneficiary-form.html  applications.html
    │           │   │                 application-form.html  application.html
    │           │   ├── verifier/     dashboard.html  queue.html  review.html
    │           │   ├── officer/      dashboard.html  queue.html  review.html
    │           │   │                 schemes.html  scheme-form.html
    │           │   ├── disbursement/ dashboard.html  pending.html  record.html
    │           │   │                 history.html
    │           │   ├── reports/      dashboard.html  applications.html
    │           │   │                 schemes.html  beneficiaries.html
    │           │   │                 disbursements.html
    │           │   ├── admin/        dashboard.html  users.html  user-form.html
    │           │   │                 schemes.html  scheme-form.html
    │           │   │                 settings.html  audit.html
    │           │   └── shared/       403.html  404.html  error.html
    │           └── assets/           logo.svg  favicon.svg  icons.svg
    └── test/
        ├── java/com/gsbms/
        │   ├── unit/        EligibilityEngineTest  WorkflowTransitionTest
        │   │                DocumentValidatorTest  CodeGeneratorTest
        │   ├── integration/ AuthApiTest  BeneficiaryApiTest  SchemeApiTest
        │   │                ApplicationLifecycleIT  DocumentApiTest
        │   │                DisbursementApiTest  ReportApiTest  SecurityAccessIT
        │   └── support/     TestDataFactory  WithMockCustomUser
        └── resources/application-test.yml
```

**Why the UI is grouped by role folder:** the page interceptor maps `/pages/admin/**`
to `ADMIN` etc., so a beneficiary who guesses a URL gets `403` before any HTML is served.
Data is *always* additionally protected at the API level.

---

## 5. Database design

Database name: `gsbms`, charset `utf8mb4`, collation `utf8mb4_0900_ai_ci`, engine InnoDB.
All tables carry `created_at`, `updated_at`. Monetary values use `DECIMAL(12,2)`.
Enumerations stored as `VARCHAR` + `CHECK` constraints (readable, migration-friendly).

### 5.1 Entity–relationship overview

```
user_accounts 1 ──── 0..1 beneficiaries
      │ 1                    │ 1
      │                      │
      │ N                    │ N
user_role_assignments N─1 roles
      │
      │ 1 (actor)
      ├──────────────< notifications
      ├──────────────< audit_events
      ├──────────────< documents (uploaded_by / verified_by)
      ├──────────────< benefits (recorded_by)
      └──────────────< applications (assigned_verifier / assigned_officer)

beneficiaries 1 ────< applications N ──── 1 schemes
schemes 1 ────< scheme_eligibility_rules N
schemes 1 ────< scheme_required_documents N
applications 1 ────< documents N
applications 1 ────< application_history N
applications 1 ────< benefits N
```

Mermaid equivalent (renders on GitHub):

```mermaid
erDiagram
  USER_ACCOUNTS ||--o{ USER_ROLE_ASSIGNMENTS : has
  ROLES ||--o{ USER_ROLE_ASSIGNMENTS : grants
  USER_ACCOUNTS ||--o| BENEFICIARIES : "login for"
  BENEFICIARIES ||--o{ APPLICATIONS : submits
  SCHEMES ||--o{ APPLICATIONS : "applied for"
  SCHEMES ||--o{ SCHEME_ELIGIBILITY_RULES : defines
  SCHEMES ||--o{ SCHEME_REQUIRED_DOCUMENTS : requires
  APPLICATIONS ||--o{ DOCUMENTS : contains
  APPLICATIONS ||--o{ APPLICATION_HISTORY : logs
  APPLICATIONS ||--o{ BENEFITS : pays
  USER_ACCOUNTS ||--o{ NOTIFICATIONS : receives
  USER_ACCOUNTS ||--o{ AUDIT_EVENTS : performs
```

### 5.2 Tables

#### `roles`
`id` PK · `code` VARCHAR(30) UNIQUE NOT NULL (BENEFICIARY, DATA_ENTRY_OPERATOR,
SCHEME_OFFICER, VERIFIER, DISBURSEMENT_OFFICER, REPORT_OFFICER, ADMINISTRATOR) ·
`name` VARCHAR(60) · `description`

#### `user_accounts`
`id` PK BIGINT · `username` VARCHAR(50) UNIQUE NOT NULL · `email` VARCHAR(120) UNIQUE
NOT NULL · `password_hash` CHAR(60) NOT NULL (BCrypt) · `full_name` VARCHAR(120) NOT NULL ·
`phone` VARCHAR(15) · `status` VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
(ACTIVE/INACTIVE/LOCKED) · `must_change_password` BOOLEAN · `failed_login_attempts` INT
DEFAULT 0 · `locked_until` DATETIME NULL · `last_login_at` DATETIME NULL ·
`password_changed_at` DATETIME · `created_at`/`updated_at` · `version` BIGINT.
Indexes: `uk_username`, `uk_email`, `idx_status`.

#### `user_role_assignments`
`id` PK · `user_account_id` FK → user_accounts ON DELETE CASCADE · `role_id` FK → roles ·
`assigned_by` FK → user_accounts NULL · `assigned_at`.
Constraint: `UNIQUE (user_account_id, role_id)`.
Two `ON DELETE` paths from user_accounts are avoided by making `assigned_by` `ON DELETE SET NULL`.

> Decision D5: one row per user in practice (single primary role), but the schema and
> security model support multiple roles through the union of authorities.

#### `beneficiaries`
`id` PK · `beneficiary_code` VARCHAR(20) UNIQUE NOT NULL (e.g. `BEN-2026-000001`) ·
`user_account_id` BIGINT UNIQUE NULL FK → user_accounts ON DELETE SET NULL ·
`full_name` VARCHAR(120) NOT NULL · `date_of_birth` DATE NOT NULL · `gender`
VARCHAR(20) NOT NULL · `phone` VARCHAR(15) NOT NULL · `email` VARCHAR(120) NULL ·
`address_line` VARCHAR(255) NOT NULL · `district` VARCHAR(80) NOT NULL · `state`
VARCHAR(80) NOT NULL · `pincode` CHAR(6) NOT NULL · `annual_income` DECIMAL(12,2) NOT NULL
· `category` VARCHAR(20) NOT NULL (GENERAL/OBC/SC/ST/EWS) · `occupation` VARCHAR(80) NULL ·
`status` VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' · `registered_at` DATETIME NOT NULL ·
`created_by` FK → user_accounts NULL · `created_at`/`updated_at` · `version` BIGINT.
Indexes: `uk_beneficiary_code`, `uk_user_account_id`, `idx_beneficiary_phone`,
`idx_beneficiary_name`, `idx_beneficiary_district`, `idx_beneficiary_status`.

> No Aadhaar number, PAN, or biometric data is stored. Identity proof is uploaded as a
> document belonging to the application only.

#### `schemes`
`id` PK · `scheme_code` VARCHAR(20) UNIQUE NOT NULL · `name` VARCHAR(150) UNIQUE NOT NULL ·
`description` TEXT NOT NULL · `eligibility_criteria` TEXT NOT NULL (human-readable text
shown to beneficiaries) · `benefit_details` TEXT NOT NULL · `benefit_type` VARCHAR(30)
NOT NULL (CASH/KIT/SERVICE/SCHOLARSHIP) · `default_benefit_amount` DECIMAL(12,2) NULL ·
`allows_installments` BOOLEAN NOT NULL DEFAULT FALSE · `max_installments` INT NOT NULL
DEFAULT 1 · `application_open_from` DATE NULL · `application_open_to` DATE NULL ·
`status` VARCHAR(20) NOT NULL DEFAULT 'DRAFT' (DRAFT/ACTIVE/INACTIVE) ·
`created_by` FK · `created_at`/`updated_at` · `version` BIGINT.
Constraint: `CHECK (max_installments >= 1)`; `CHECK (allows_installments = FALSE OR
max_installments >= 1)`.

**A scheme accepts new applications only when** `status = 'ACTIVE'` **and** today is
within `[application_open_from, application_open_to]` (nulls = unbounded). Enforced in
`SchemeService.acceptsApplications()` and re-checked at submission.

#### `scheme_eligibility_rules`
`id` PK · `scheme_id` FK → schemes ON DELETE CASCADE · `field_code` VARCHAR(30) NOT NULL
(AGE, GENDER, ANNUAL_INCOME, CATEGORY, STATE, DISTRICT, OCCUPATION) · `operator`
VARCHAR(10) NOT NULL (EQ, NEQ, GTE, LTE, GT, LT, IN, BETWEEN) · `value1` VARCHAR(100)
NOT NULL · `value2` VARCHAR(100) NULL · `failure_message` VARCHAR(255) NOT NULL ·
`display_order` INT · `active` BOOLEAN DEFAULT TRUE.
Index: `idx_rule_scheme (scheme_id, active)`.

`BETWEEN` uses `value1`/`value2`; `IN` uses a comma-separated `value1`. Validation in
`EligibilityRuleValidator` rejects operators that do not match the field type.

#### `scheme_required_documents`
`id` PK · `scheme_id` FK → schemes ON DELETE CASCADE · `document_type_code` VARCHAR(40)
NOT NULL (IDENTITY_PROOF, INCOME_CERTIFICATE, RESIDENCE_PROOF, BANK_PASSBOOK, PHOTO,
DISABILITY_CERTIFICATE, OTHER — fixed enum) · `label` VARCHAR(120) NOT NULL · `mandatory` BOOLEAN NOT NULL DEFAULT
TRUE · `display_order` INT.
Constraint: `UNIQUE (scheme_id, document_type_code)`.

#### `applications`
`id` PK · `application_no` VARCHAR(24) UNIQUE NOT NULL (`APP-2026-000001`) ·
`beneficiary_id` FK → beneficiaries ON DELETE RESTRICT · `scheme_id` FK → schemes
ON DELETE RESTRICT · `status` VARCHAR(30) NOT NULL · `submitted_at` DATETIME NULL ·
`eligibility_result` VARCHAR(20) NOT NULL DEFAULT 'NOT_EVALUATED'
(ELIGIBLE/INELIGIBLE/NOT_EVALUATED) · `eligibility_checked_at` DATETIME NULL ·
`eligibility_details` JSON NULL (per-rule pass/fail snapshot) ·
`beneficiary_snapshot` JSON NOT NULL (name/dob/income/category at submission time) ·
`assigned_verifier_id` FK → user_accounts NULL · `assigned_officer_id` FK → user_accounts
NULL · `verified_at` DATETIME NULL · `verification_remarks` VARCHAR(1000) NULL ·
`reviewed_at` DATETIME NULL · `decision_remarks` VARCHAR(1000) NULL · `decided_by`
FK → user_accounts NULL · `correction_count` INT DEFAULT 0 · `version` BIGINT ·
`created_at`/`updated_at`.

Indexes:
`uk_application_no` · `idx_app_status` · `idx_app_beneficiary (beneficiary_id, status)` ·
`idx_app_scheme (scheme_id, status)` · `idx_app_verifier (assigned_verifier_id, status)` ·
`idx_app_officer (assigned_officer_id, status)` · `idx_app_created (created_at)`.

**Duplicate-application guard (database level):**
```sql
active_pair TINYINT GENERATED ALWAYS AS (
  CASE WHEN status IN ('DRAFT','SUBMITTED','UNDER_VERIFICATION','NEEDS_CORRECTION',
                       'VERIFIED','UNDER_REVIEW','APPROVED','PENDING_DISBURSEMENT',
                       'PARTIALLY_DISBURSED','DISBURSED')
       THEN 1 ELSE NULL END) STORED,
UNIQUE KEY uk_app_one_active_per_scheme (beneficiary_id, scheme_id, active_pair)
```
MySQL allows multiple `NULL`s in a unique index, so terminal states
(REJECTED/WITHDRAWN/CANCELLED/CLOSED) may repeat while only one live application per
(beneficiary, scheme) can exist. Decision D3.

#### `application_history`
`id` PK · `application_id` FK → applications ON DELETE CASCADE · `from_status`
VARCHAR(30) NULL · `to_status` VARCHAR(30) NOT NULL · `action` VARCHAR(40) NOT NULL ·
`remarks` VARCHAR(1000) NULL · `actor_id` FK → user_accounts NULL (NULL = SYSTEM) ·
`actor_role` VARCHAR(30) NULL (denormalised for history integrity) · `created_at`.
Index: `idx_history_app (application_id, created_at)`.

Append-only. The application layer never updates or deletes these rows.

#### `documents`
`id` PK · `application_id` FK → applications ON DELETE CASCADE · `document_type_code`
VARCHAR(40) NOT NULL · `original_filename` VARCHAR(255) NOT NULL · `stored_filename`
CHAR(36) NOT NULL UNIQUE (UUID) · `storage_path` VARCHAR(500) NOT NULL ·
`content_type` VARCHAR(80) NOT NULL · `size_bytes` BIGINT NOT NULL ·
`sha256` CHAR(64) NOT NULL · `status` VARCHAR(30) NOT NULL DEFAULT 'PENDING'
(PENDING/VERIFIED/REJECTED/SUPERSEDED) · `is_current` BOOLEAN NOT NULL DEFAULT TRUE ·
`version_no` INT NOT NULL DEFAULT 1 · `uploaded_by` FK · `uploaded_at` DATETIME ·
`verified_by` FK NULL · `verified_at` DATETIME NULL · `verification_remarks`
VARCHAR(1000) NULL.
Constraints: `CHECK (size_bytes > 0)`; unique `(application_id, document_type_code,
version_no)`; index `idx_doc_app (application_id, is_current)`.

A re-upload inserts a new row, marks older rows `SUPERSEDED`/`is_current = 0`; history is
preserved.

#### `benefits`
`id` PK · `application_id` FK → applications ON DELETE CASCADE · `installment_no` INT NOT
NULL · `benefit_type` VARCHAR(30) NOT NULL · `amount` DECIMAL(12,2) NOT NULL ·
`disbursement_date` DATE NOT NULL · `payment_status` VARCHAR(20) NOT NULL DEFAULT
'PENDING' (PENDING/PARTIAL/COMPLETED/FAILED) · `payment_reference` VARCHAR(80) NULL ·
`remarks` VARCHAR(500) NULL · `recorded_by` FK → user_accounts NOT NULL · `created_at`
/`updated_at`.
Constraint: `UNIQUE (application_id, installment_no)`; `CHECK (amount > 0)`.
Index: `idx_benefit_status (payment_status)`, `idx_benefit_date (disbursement_date)`.

#### `notifications`
`id` PK · `user_account_id` FK ON DELETE CASCADE · `type` VARCHAR(40) NOT NULL ·
`title` VARCHAR(150) NOT NULL · `message` VARCHAR(500) NOT NULL ·
`related_entity_type` VARCHAR(40) NULL · `related_entity_id` BIGINT NULL ·
`is_read` BOOLEAN NOT NULL DEFAULT FALSE · `read_at` DATETIME NULL · `created_at`.
Index: `idx_notif_user (user_account_id, is_read, created_at DESC)`.

#### `audit_events`
`id` PK · `actor_user_id` FK → user_accounts ON DELETE SET NULL · `actor_username`
VARCHAR(50) NOT NULL (retained if the user is deleted) · `action` VARCHAR(60) NOT NULL ·
`entity_type` VARCHAR(40) NOT NULL · `entity_id` VARCHAR(40) NULL · `old_value` JSON NULL
· `new_value` JSON NULL · `ip_address` VARCHAR(45) NULL · `user_agent` VARCHAR(255) NULL
· `created_at`.
Indexes: `idx_audit_entity (entity_type, entity_id)`, `idx_audit_actor (actor_user_id)`,
`idx_audit_created (created_at)`. Append-only.

#### `system_settings`
`setting_key` VARCHAR(80) PK · `setting_value` VARCHAR(500) NOT NULL · `value_type`
(STRING/INT/BOOLEAN) · `description` VARCHAR(255) · `updated_by` FK NULL · `updated_at`.

Seeded keys: `documents.max-size-mb` (5), `documents.allowed-extensions`
(pdf,jpg,jpeg,png), `session.timeout-minutes` (30), `auth.self-registration-enabled`
(true), `security.max-failed-logins` (5), `security.lock-minutes` (15),
`applications.eligibility-blocking-enabled` (true), `notifications.poll-seconds` (30).

### 5.3 Referential integrity rules

| Relationship | Delete rule | Reason |
|---|---|---|
| applications → beneficiaries | RESTRICT | Never silently destroy a claim history |
| applications → schemes | RESTRICT | Schemes are deactivated, not deleted |
| documents/history/benefits → applications | CASCADE | Child records are meaningless alone |
| rules/required-docs → schemes | CASCADE | Scheme configuration is owned by the scheme |
| user_accounts → beneficiaries | SET NULL | Keep beneficiary record if login is removed |
| audit actor → user_accounts | SET NULL | Audit must survive account deletion (username retained) |

No entity is hard-deleted through the API except draft applications withdrawn by their
owner (decision D10) and nothing else.

---

## 6. Role and permission matrix

Legend: **F** = full, **S** = scoped (assigned records / own records only), **R** =
read-only, **—** = denied. All denials are enforced by `@PreAuthorize` plus service-level
ownership checks; the UI only reflects them.

| Capability | Beneficiary | Data Entry Op | Verifier | Scheme Officer | Disbursement Op | Report Officer | Administrator |
|---|---|---|---|---|---|---|---|
| Self-register (public) | Yes | — (admin creates) | — | — | — | — | — |
| Log in / log out / change own password | Yes | Yes | Yes | Yes | Yes | Yes | Yes |
| View own profile / update contact details | S (own) | — | — | — | — | — | — |
| Create beneficiary record | own at registration | F | — | — | — | — | F |
| View beneficiary list & search | — (own only) | F | S (assigned apps) | S (assigned apps) | S (approved apps) | R (reports) | F |
| Update beneficiary record | S (limited fields, audited) | F | — | — | — | — | F |
| Activate/deactivate beneficiary | — | — | — | — | — | — | F |
| View active schemes | F | F | F | F | F | F | F |
| View draft/inactive schemes | — | — | — | F | — | F | F |
| Create/update scheme | — | — | — | F | — | — | F |
| Deactivate/activate scheme | — | — | — | — | — | — | F |
| Configure eligibility rules / required docs | — | — | — | F | — | — | F |
| Submit application (for self) | F | — | — | — | — | — | — |
| Submit application on behalf of beneficiary | — | F | — | — | — | — | — |
| Edit draft / update after correction | S (own) | S (own-entered drafts) | — | — | — | — | — |
| Withdraw application | S (before verification) | — | — | — | — | — | F (cancel) |
| Upload / replace documents | S (own, before approval) | S (drafts they entered) | — | — | — | — | — |
| Download documents | S (own) | S (drafts they entered) | S | S (assigned) | S (approved) | — | F |
| Run eligibility check | S (own, pre-submit) | S | S (re-run) | — | — | — | S |
| Verify / reject documents | — | — | S (assigned) | — | — | — | — |
| Complete verification / request correction (verification stage) | — | — | S (assigned) | — | — | — | — |
| Claim / be assigned as verifier | — | — | F (self-claim from queue) | — | — | — | F (reassign) |
| Approve application | — | — | — | S (assigned) | — | — | — |
| Reject application (remarks required) | — | — | — | S (assigned) | — | — | — |
| Request correction at review stage | — | — | — | S (assigned) | — | — | — |
| Record benefit disbursement | — | — | — | — | F | — | — |
| Update payment status / add installment | — | — | — | — | F | — | — |
| View disbursement history | S (own) | — | — | R (own schemes) | F | R | F |
| Receive in-app notifications | own | own | own | own | own | own | own |
| View dashboards & aggregate reports | own summary | operational | queue stats | scheme stats | disbursement stats | F | F |
| Export CSV reports | — | — | — | — | — | F | F |
| Create/update/deactivate user accounts | — | — | — | — | — | — | F |
| Assign/revoke roles | — | — | — | — | — | — | F |
| Reset another user's password | — | — | — | — | — | — | F |
| View audit log | — | — | — | — | — | — | F |
| Manage system settings | — | — | — | — | — | — | F |

**Separation-of-duties guarantees (tested explicitly in Phase 11):**
- A Scheme Officer cannot verify documents.
- A Verifier cannot approve or reject an application.
- A Disbursement Officer cannot approve applications or edit decisions.
- A Data Entry Operator cannot verify, approve, or disburse.
- A Beneficiary cannot read another beneficiary's data (IDOR tests with two accounts).
- Report Officer has no write access anywhere.
- Only the Administrator manages users, roles, settings, and audit.

---

## 7. Application workflow design

### 7.1 States

| State | Meaning | Terminal |
|---|---|---|
| `DRAFT` | Created, not yet submitted | No |
| `SUBMITTED` | Submitted, awaiting verifier claim | No |
| `UNDER_VERIFICATION` | Assigned verifier is checking documents | No |
| `NEEDS_CORRECTION` | Correction requested by verifier or officer | No |
| `VERIFIED` | All mandatory documents verified | No |
| `UNDER_REVIEW` | Assigned scheme officer is deciding | No |
| `APPROVED` | Officer approved | No |
| `REJECTED` | Officer rejected with mandatory reason | Yes |
| `PENDING_DISBURSEMENT` | Approved, no payment recorded yet | No |
| `PARTIALLY_DISBURSED` | Some installments paid (scheme must allow installments) | No |
| `DISBURSED` | Full entitlement paid | No |
| `CLOSED` | Administrative closure after completion/rejection | Yes |
| `WITHDRAWN` | Applicant withdrew before a decision | Yes |
| `CANCELLED` | Administrator cancelled with reason | Yes |

### 7.2 Transition table (single source of truth in `ApplicationWorkflowService`)

| # | From → To | Action | Allowed role | Guards |
|---|---|---|---|---|
| 1 | `DRAFT` → `SUBMITTED` | `SUBMIT` | Beneficiary (owner), DEO (creator) | Scheme ACTIVE & within window; ≥1 document per mandatory type; eligibility result ≠ `INELIGIBLE` (configurable); application not empty |
| 2 | `DRAFT` → `WITHDRAWN` | `WITHDRAW` | Beneficiary (owner) | — |
| 3 | `SUBMITTED` → `UNDER_VERIFICATION` | `CLAIM_FOR_VERIFICATION` | Verifier (self-claim), Administrator (assign) | Verifier active; no other verifier assigned |
| 4 | `SUBMITTED` → `CANCELLED` | `CANCEL` | Administrator | Reason mandatory |
| 5 | `UNDER_VERIFICATION` → `VERIFIED` | `COMPLETE_VERIFICATION` | Verifier (assigned) | Every mandatory document type has a current document in `VERIFIED`; no `REJECTED` current doc |
| 6 | `UNDER_VERIFICATION` → `NEEDS_CORRECTION` | `REQUEST_CORRECTION` | Verifier (assigned) | Remarks mandatory; at least one document flagged |
| 7 | `NEEDS_CORRECTION` → `UNDER_VERIFICATION` | `RESUBMIT` | Beneficiary (owner), DEO (creator) | All rejected/superseded doc types replaced; `correction_count` incremented; verifier assignment retained |
| 8 | `NEEDS_CORRECTION` → `WITHDRAWN` | `WITHDRAW` | Beneficiary (owner) | — |
| 9 | `VERIFIED` → `UNDER_REVIEW` | `CLAIM_FOR_REVIEW` | Scheme Officer (self-claim), Administrator (assign) | Scheme still ACTIVE |
| 10 | `UNDER_REVIEW` → `APPROVED` | `APPROVE` | Scheme Officer (assigned) | All mandatory docs still VERIFIED; remarks optional but recorded |
| 11 | `UNDER_REVIEW` → `REJECTED` | `REJECT` | Scheme Officer (assigned) | Remarks mandatory (min 10 chars) |
| 12 | `UNDER_REVIEW` → `NEEDS_CORRECTION` | `REQUEST_CORRECTION` | Scheme Officer (assigned) | Remarks mandatory; returns to verification queue on resubmit |
| 13 | `APPROVED` → `PENDING_DISBURSEMENT` | automatic | system | Created inside the approval transaction |
| 14 | `PENDING_DISBURSEMENT` → `PARTIALLY_DISBURSED` | `RECORD_DISBURSEMENT` | Disbursement Officer | Scheme `allows_installments = TRUE`; cumulative paid < entitlement; installment_no = next sequential |
| 15 | `PENDING_DISBURSEMENT` / `PARTIALLY_DISBURSED` → `DISBURSED` | `RECORD_DISBURSEMENT` | Disbursement Officer | Cumulative paid ≥ entitlement, or final installment explicitly marked completed |
| 16 | `DISBURSED` → `CLOSED` | `CLOSE` | Administrator or auto after N days | — |
| 17 | `REJECTED` → `CLOSED` | `CLOSE` | Administrator | — |
| 18 | `WITHDRAWN` / `CANCELLED` → `CLOSED` | `CLOSE` | Administrator | — |
| 19 | any non-terminal → `CANCELLED` | `CANCEL` | Administrator | Reason mandatory; audited |

Anything not listed is **rejected with HTTP 409** (`INVALID_STATE_TRANSITION`) and the
rejection is logged in `audit_events`. There is no endpoint that accepts a raw `status`
field; transitions are addressed by explicit action endpoints only.

### 7.3 Document state machine

```
PENDING ──verify──> VERIFIED
PENDING ──reject──> REJECTED ──reupload──> PENDING (new version, old row SUPERSEDED)
VERIFIED ──reupload (only in NEEDS_CORRECTION)──> PENDING (new version)
```

Application-level verification cannot complete while any mandatory type's current
document is not `VERIFIED`. All document states are recomputed server-side from the DB,
never trusted from the client.

### 7.4 Disbursement rules

- Only `APPROVED`-derived states (`PENDING_DISBURSEMENT`, `PARTIALLY_DISBURSED`) accept
  disbursement records. `try` from any other state → 409.
- Entitlement = `schemes.default_benefit_amount` (or an officer-set sanctioned amount if
  schema supports it — see Decision D8).
- `installment_no` must be `max(existing) + 1`; duplicates are blocked by a DB unique key.
- `PARTIAL` payment status on a single installment is allowed; the application becomes
  `DISBURSED` only when the cumulative `COMPLETED` amount ≥ entitlement.
- Every inserted/updated benefit writes an `application_history` entry and an
  `audit_events` row.

### 7.5 History and notification hooks

Every transition writes `application_history` **inside the same transaction** and emits
notifications to the affected beneficiary (and to the next actor's role queue as
appropriate):

| Event | Notified |
|---|---|
| Submitted | Beneficiary |
| Document verified/rejected | Beneficiary |
| Correction requested | Beneficiary + DEO who created it |
| Verification completed | Beneficiary + Scheme Officers (queue) |
| Approved / Rejected | Beneficiary |
| Disbursement recorded | Beneficiary |
| Account status changed | The affected user |
| Role changed | The affected user |

---

## 8. Eligibility engine design

Because the specification forbids inventing scheme rules, rules are **data**, configured
per scheme by an authorised officer/administrator, and evaluated by a deterministic
engine.

- Rule row: field + operator + values + failure message.
- Supported fields map to applicant data captured at application time:
  `AGE` (from DOB), `GENDER`, `ANNUAL_INCOME`, `CATEGORY`, `STATE`, `DISTRICT`,
  `OCCUPATION`.
- Result is one of `ELIGIBLE`, `INELIGIBLE`, `NOT_EVALUATED`, stored with a JSON snapshot
  of each rule's outcome (`field, operator, expected, actual, passed`).
- A rule set that is empty yields `ELIGIBLE` with a warning flag `noRulesConfigured`.
- Blocking behaviour on an `INELIGIBLE` result at submission is a **setting**
  (`applications.eligibility-blocking-enabled`, default `true`) — the result is advisory,
  never an official determination, and is displayed with that disclaimer.
- Rules are re-evaluated when a beneficiary's income/category/district changes after
  submission; a change that flips the result to `INELIGIBLE` is surfaced to the verifier
  as a warning, not an automatic rejection (a human decides).
- The engine is a pure function (`EligibilityEngine.evaluate(rules, attributes)`), so it
  is unit-testable without Spring.

---

## 9. API design

### 9.1 Conventions

- Base path `/api`, JSON only, UTF-8.
- Auth: session cookie `JSESSIONID` (HttpOnly) + `X-XSRF-TOKEN` header for state-changing
  requests. `GET /api/auth/csrf` primes the token; the frontend reads the `XSRF-TOKEN`
  cookie and echoes it back.
- Paging: `?page=0&size=20&sort=createdAt,desc` → `{ content, page, size, totalElements,
  totalPages, first, last }`.
- Validation errors → `400` with `fieldErrors[]`.
- Error body is uniform:
```json
{
  "timestamp": "2026-11-13T10:15:30Z",
  "status": 409,
  "code": "INVALID_STATE_TRANSITION",
  "message": "Application APP-2026-000012 cannot move from UNDER_VERIFICATION to APPROVED.",
  "path": "/api/applications/12/decision",
  "fieldErrors": []
}
```
- Status codes: `200` OK, `201` Created, `204` No Content, `400` validation, `401`
  unauthenticated, `403` authenticated but not permitted, `404` not found, `409` business
  rule/state conflict, `413` file too large, `415` unsupported media type, `422`
  semantically invalid, `500` unexpected.
- Every list endpoint enforces role scoping in the repository query, not in JS.

### 9.2 Endpoint catalogue

| Method | Path | Roles | Purpose |
|---|---|---|---|
| POST | `/api/auth/register` | public (setting) | Beneficiary self-registration |
| POST | `/api/auth/login` | public | Authenticate, start session |
| POST | `/api/auth/logout` | authenticated | Invalidate session |
| GET | `/api/auth/csrf` | public | Issue CSRF token |
| GET | `/api/auth/me` | authenticated | Current user, roles, profile link |
| POST | `/api/auth/change-password` | authenticated | Change own password |
| GET | `/api/users` | ADMIN | List/filter users |
| POST | `/api/users` | ADMIN | Create staff account |
| GET | `/api/users/{id}` | ADMIN | User detail |
| PUT | `/api/users/{id}` | ADMIN | Update user |
| PATCH | `/api/users/{id}/status` | ADMIN | Activate/deactivate/lock |
| PUT | `/api/users/{id}/roles` | ADMIN | Replace role assignment |
| POST | `/api/users/{id}/reset-password` | ADMIN | Issue temporary password |
| GET | `/api/roles` | ADMIN | Role lookup |
| POST | `/api/beneficiaries` | DEO, ADMIN | Register beneficiary |
| GET | `/api/beneficiaries` | DEO, ADMIN, REPORT_OFFICER (read) | Search/filter/page |
| GET | `/api/beneficiaries/{id}` | DEO, ADMIN, REPORT_OFFICER, scoped staff | Detail |
| PUT | `/api/beneficiaries/{id}` | DEO, ADMIN | Update |
| PATCH | `/api/beneficiaries/{id}/status` | ADMIN | Activate/deactivate |
| GET | `/api/beneficiaries/me` | BENEFICIARY | Own profile |
| PUT | `/api/beneficiaries/me` | BENEFICIARY | Update own contact details |
| GET | `/api/schemes` | authenticated | List (beneficiary: ACTIVE only) |
| POST | `/api/schemes` | SCHEME_OFFICER, ADMIN | Create |
| GET | `/api/schemes/{id}` | authenticated | Detail + rules + required docs |
| PUT | `/api/schemes/{id}` | SCHEME_OFFICER, ADMIN | Update |
| PATCH | `/api/schemes/{id}/status` | ADMIN | Activate/deactivate |
| GET | `/api/schemes/{id}/eligibility-rules` | staff | Rules |
| PUT | `/api/schemes/{id}/eligibility-rules` | SCHEME_OFFICER, ADMIN | Replace rule set |
| GET | `/api/schemes/{id}/required-documents` | staff | Required doc config |
| PUT | `/api/schemes/{id}/required-documents` | SCHEME_OFFICER, ADMIN | Replace doc requirements |
| POST | `/api/applications` | BENEFICIARY (own), DEO | Create draft |
| GET | `/api/applications` | all staff; BENEFICIARY (own) | Role-scoped list |
| GET | `/api/applications/{id}` | owner or scoped staff | Detail |
| PUT | `/api/applications/{id}` | owner/DEO, DRAFT/NEEDS_CORRECTION | Update draft fields |
| POST | `/api/applications/{id}/submit` | owner/DEO | DRAFT → SUBMITTED |
| POST | `/api/applications/{id}/withdraw` | owner, ADMIN(cancel) | Withdraw |
| POST | `/api/applications/{id}/cancel` | ADMIN | Cancel with reason |
| POST | `/api/applications/{id}/eligibility-check` | owner/DEO, VERIFIER, ADMIN | Run engine, persist result |
| POST | `/api/applications/{id}/claim` | VERIFIER, SCHEME_OFFICER | Claim at current stage |
| PATCH | `/api/applications/{id}/verification` | VERIFIER (assigned) | COMPLETE / REQUEST_CORRECTION |
| PATCH | `/api/applications/{id}/decision` | SCHEME_OFFICER (assigned) | APPROVE / REJECT / REQUEST_CORRECTION |
| GET | `/api/applications/{id}/history` | owner or scoped staff | Timeline |
| GET | `/api/applications/{id}/documents` | owner or scoped staff | Document list |
| POST | `/api/applications/{id}/documents` | owner/DEO | Upload (multipart) |
| GET | `/api/documents/{id}` | authorised scoped download | Stream file |
| PATCH | `/api/documents/{id}/verification` | VERIFIER (assigned) | VERIFY / REJECT |
| POST | `/api/applications/{id}/benefits` | DISBURSEMENT_OFFICER | Record installment |
| GET | `/api/applications/{id}/benefits` | owner, DISBURSEMENT, ADMIN, REPORT | List |
| GET | `/api/benefits` | DISBURSEMENT, REPORT, ADMIN | Search/filter |
| PATCH | `/api/benefits/{id}` | DISBURSEMENT_OFFICER | Update payment status/date |
| GET | `/api/notifications` | authenticated | Own notifications |
| GET | `/api/notifications/unread-count` | authenticated | Badge |
| PATCH | `/api/notifications/{id}/read` | authenticated (own) | Mark read |
| PATCH | `/api/notifications/read-all` | authenticated | Mark all |
| GET | `/api/reports/dashboard` | all roles | Role-shaped KPI payload |
| GET | `/api/reports/applications` | REPORT, ADMIN, scoped staff | Filtered report |
| GET | `/api/reports/schemes` | REPORT, ADMIN | Filtered report |
| GET | `/api/reports/beneficiaries` | REPORT, ADMIN | Filtered report |
| GET | `/api/reports/disbursements` | REPORT, ADMIN, DISBURSEMENT | Filtered report |
| GET | `/api/reports/{type}/export` | REPORT, ADMIN | CSV download |
| GET | `/api/audit-events` | ADMIN | Filtered audit log |
| GET | `/api/settings` | ADMIN | Settings list |
| PUT | `/api/settings/{key}` | ADMIN | Update a setting |

Full request/response schemas, validation rules, and error examples are produced in
`docs/01-api-reference.md` during Phase 11 and exposed live via Swagger UI.

### 9.3 Representative validation rules

| Field | Rule |
|---|---|
| username | 4–50 chars, `^[a-zA-Z0-9._-]+$`, unique (case-insensitive) |
| email | RFC-compliant, unique (case-insensitive) |
| password | 10–72 chars, upper + lower + digit + special, not equal to username |
| phone | `^[6-9][0-9]{9}$` (Indian 10-digit format, fictional data) |
| pincode | `^[1-9][0-9]{5}$` |
| date_of_birth | past date, age 0–120 |
| annual_income | `>= 0`, max 2 decimal places |
| scheme dates | `open_from <= open_to` |
| upload | extension in {pdf,jpg,jpeg,png}; magic-byte sniffing; size ≤ configured limit (default 5 MB); non-empty |
| rejection/correction remarks | required, 10–1000 chars |
| disbursement amount | `> 0`, ≤ remaining entitlement, 2 decimals |

---

## 10. Frontend design

- **Design language:** deep blue (#0B3D91-ish) + teal accents, system font stack,
  8-pt spacing scale, WCAG-AA contrast, visible focus rings, 44 px touch targets.
- **Layout:** fixed left sidebar (role-specific menu) + top bar (page title, notification
  bell with unread badge, user menu). Collapses to a drawer below 900 px.
- **Shared components:** toast, confirm dialog, data table with sort/pagination, filter
  bar, status badge, empty state, skeleton loader, file drop zone, timeline.
- **Auth guard:** `guard.js` calls `/api/auth/me` on every protected page, redirects to
  `/index.html` on 401 and to `/pages/shared/403.html` on role mismatch; pages render only
  after the session is confirmed (no flash of unauthorised content).
- **No hardcoded data:** every number, row and badge comes from an API call. Demo data
  lives in the database seeder, not the HTML.
- **State:** small per-page controller modules; shared `api.js` handles fetch, CSRF header,
  JSON parsing, error normalisation, and 401 redirect.

---

## 11. Testing strategy

| Level | Tool | Coverage |
|---|---|---|
| Unit | JUnit 5 + Mockito | Eligibility engine (operators, edge cases), transition table (every legal and illegal pair), document validator, code generator, password policy |
| Integration | `@SpringBootTest` + MockMvc | Every endpoint: happy path, validation failure, wrong role (403), wrong owner (403), invalid transition (409), not found (404) |
| Security | Spring Security test + manual Postman | Session fixation, CSRF rejection, IDOR across beneficiaries, file type spoofing, path traversal, unauthorised page access, SQL injection probes |
| System / UAT | Browser walkthrough script | One full claim per role, end-to-end, documented with expected vs actual |
| API collection | Postman | Login → role actions → negative cases; environment variables for host/CSRF |

Target: ≥ 80 % service-layer line coverage reported by `mvn verify` (JaCoCo optional).

---

## 12. Phase-wise implementation plan

Each phase ends with a report of files created/modified, how to run, how to test, known
issues, and a stop for approval.

| Phase | Deliverables | Acceptance criteria |
|---|---|---|
| **0. Environment** | Install JDK 17 + MySQL 8; verify `mvnw`; `git init`; `.gitignore` | `mvnw -v`, `mysql --version`, empty app builds |
| **1. Project setup** | `pom.xml`, application class, profiles, static skeleton, base CSS, login shell, README skeleton, folder tree | App starts, `/` renders, `/actuator/health` or `/api/health` returns 200 |
| **2. Database** | `database/schema.sql`, all entities, repositories, relationships, seed data, connectivity test | Schema applies cleanly; `ddl-auto=validate` passes; repository smoke test |
| **3. Auth & RBAC** | Spring Security config, session login/logout, CSRF, BCrypt, user/role management, page interceptor, login/register UI | All 7 roles log in; unauthorised API calls return 401/403; CSRF enforced; security tests pass |
| **4. Beneficiaries** | CRUD, search/filter/pagination, validation, audit, DEO + admin UI, beneficiary self-profile | Role and ownership rules verified with tests |
| **5. Schemes** | CRUD, status control, eligibility rule config, required-doc config, public listing UI, admin UI | Inactive scheme cannot receive applications |
| **6. Applications** | Draft creation, submission, duplicate guard, status state machine, history, tracking UI | Illegal transitions blocked with 409; history complete |
| **7. Documents** | Upload, validation, secure storage, download authorisation, versioning, verification, UI | 5 MB limit, type/magic checks, no public URL, IDOR blocked |
| **8. Eligibility & review** | Rule engine, correction cycle, verifier queue, officer decision, remarks, notifications for decisions | Only verifier verifies; only officer decides; correction loop works |
| **9. Disbursement** | Installment recording, partial/complete tracking, history, UI | Non-approved application cannot be paid; double payment blocked |
| **10. Notifications & reports** | Notification centre, dashboards, 4 report types, filters, CSV export | Dashboard numbers match DB counts; exports respect filters |
| **11. Testing & hardening** | Full unit/integration suite, Postman collection, security tests, bug fixes, Swagger docs | `mvn verify` green; documented test results |
| **12. Deployment** | Prod profile, env vars, build, local deployment runbook, smoke tests, backup/restore, rollback | Packaged JAR runs against a fresh MySQL and passes smoke tests |

---

## 13. Configuration and secrets

| Key | Source | Default (dev only) |
|---|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | env vars | `jdbc:mysql://localhost:3306/gsbms`, `gsbms_app`, (must be set) |
| `APP_UPLOAD_DIR` | env var | `./storage/uploads` |
| `APP_SESSION_TIMEOUT` | env var | `30m` |
| `APP_SEED_DEMO_DATA` | env var | `true` in dev, `false` in prod |
| `SERVER_PORT` | env var | `8080` |
| `APP_DOC_MAX_MB` | env var / settings table | `5` |

No credentials are committed. `application-prod.yml` reads only environment variables and
fails fast if they are missing.

---

## 14. Assumptions (documented, not invented policy)

1. This is an academic prototype using **fictional** beneficiaries, schemes, and staff.
2. No real eligibility formula is assumed; all rules are entered by administrators.
3. No identity verification service exists; document review is manual.
4. Duplicate applications are blocked while a live application exists for the same
   beneficiary and scheme (Decision D3).
5. One active role per user is the operational norm, but the model supports multiple.
6. Amounts are in INR, `DECIMAL(12,2)`; no currency conversion.
7. In-app notifications only; no SMS/email provider.
8. Report export is CSV (no PDF/Excel library) unless decided otherwise.
9. Backup is a documented `mysqldump` procedure, not an automated scheduler.
10. Deployment target is a single host running the JAR + MySQL; HTTPS terminates at a
    reverse proxy and is documented, not automated.
11. Time zone `Asia/Kolkata`, stored as UTC `DATETIME` and rendered in local time.
12. Session timeout 30 minutes, max 3 concurrent sessions per user.

---

## 15. Open decisions requiring owner confirmation

| # | Decision | Options | Proposed default |
|---|---|---|---|
| D1 | **Toolchain on this machine** | (a) install Temurin JDK 17 + MySQL 8 locally; (b) JDK 21 + Maven Wrapper + MySQL 8; (c) Docker Desktop for MySQL; (d) H2-only dev with MySQL script for prod | **(a)** exact stack compliance |
| D2 | **Auth mechanism** | (a) server-side session + CSRF; (b) JWT bearer | **(a)** matches "session management" |
| D3 | **Duplicate applications** | (a) block while any live application exists; (b) allow duplicates; (c) block for N days then allow | **(a)** |
| D4 | **Eligibility rules** | (a) admin-configured rule rows (field/operator/value) + human-readable criteria text; (b) fixed hard-coded rules per demo scheme; (c) no automated check | **(a)** |
| D5 | **Roles per user** | (a) one role per user (simpler UI); (b) multiple roles, union of permissions | **(b)** model, single role in seed data |
| D6 | **Report export** | (a) CSV only; (b) CSV + PDF; (c) CSV + Excel | **(a)** no extra libraries |
| D7 | **Notifications delivery** | (a) polling every 30 s; (b) Server-Sent Events | **(a)** simplest, robust |
| D8 | **Benefit amount authority** | (a) fixed per scheme (`default_benefit_amount`); (b) officer may sanction a different amount at approval | **(a)** + note as extension |
| D9 | **Assignment model** | (a) staff self-claim from queue, admin may reassign; (b) admin assigns everything; (c) automatic round-robin | **(a)** |
| D10 | **Draft deletion** | (a) withdraw only (no hard delete); (b) allow owner to delete drafts | **(a)** |
| D11 | **Automatic tests DB** | (a) H2 in MySQL mode; (b) MySQL test schema (requires local MySQL running) | **(a)** plus a MySQL smoke run |
| D12 | **API docs** | (a) springdoc Swagger UI enabled in dev; (b) hand-written Markdown only | **(a)** + Markdown |
| D13 | **Demo credentials / seed data** | (a) seed 7 role accounts + 5 schemes + ~10 beneficiaries + applications in every state; (b) empty DB | **(a)** with clearly published dev-only passwords |
| D14 | **Lombok** | (a) no Lombok, plain Java; (b) use Lombok | **(a)** |
| D15 | **Beneficiary login linking** | DEO creates a beneficiary record without a login; beneficiary signs up and is linked by matching phone + admin approval, or admin links manually | Admin-assisted linking, audited |

---

## 16. Approval checklist

- [ ] Section 1–3 understanding and architecture accepted
- [ ] Section 4 folder structure accepted
- [ ] Section 5 database design accepted
- [ ] Section 6 permission matrix accepted
- [ ] Section 7 workflow and transition guards accepted
- [ ] Section 12 phase plan accepted
- [ ] Section 15 decisions answered (or "use all proposed defaults")
- [ ] Phase 0 tooling installation authorised

Once approved, work begins with Phase 0/1 and stops again for review.