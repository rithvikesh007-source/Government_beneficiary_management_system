# GSBMS — Database Design (Phase 2)

Last updated: 2026-11-13

> **Academic prototype.** All seeded people, schemes and payments are fictional.
> The schema is designed for coursework demonstrations, not for production
> citizen data. Do not load real beneficiary data into this system.

## 1. Scope

Phase 2 delivers:

- `database/schema.sql` — the authoritative MySQL 8 DDL (14 tables).
- 18 Java enums in `com.gsbms.domain.enums` that mirror the database value sets.
- 14 JPA entities in `com.gsbms.entity`, validated by Hibernate against MySQL.
- 13 Spring Data repositories in `com.gsbms.repository`.
- `DemoDataSeeder` — opt-in fictional data set (`app.seed-demo-data=true`).
- H2-backed repository and seed tests, plus a manual MySQL duplicate-guard check.

The runtime application account (`gsbms_app`) has DML rights only. Schema changes
are applied with `gsbms_migrator`.

## 2. Conventions

| Concern | Choice | Reason |
|---|---|---|
| Engine / charset | InnoDB, `utf8mb4` + `utf8mb4_0900_ai_ci` | Transactions, full Unicode, case-insensitive uniqueness |
| Primary keys | surrogate `BIGINT AUTO_INCREMENT` | Stable references, compact indexes |
| Enum-like values | `VARCHAR` + `CHECK` constraint | Readable SQL, portable to H2 tests, validated in Java too |
| Money | `DECIMAL(12,2)` | Exact arithmetic for grants and instalments |
| Timestamps | `DATETIME(6)` in UTC | Microsecond precision; matches `Instant` |
| Booleans | `BIT(1)` | Hibernate's MySQL mapping for `boolean` |
| Long text | `TEXT` (no JSON columns) | Portable between MySQL and H2 MySQL mode |
| Deletion | No hard deletes of business records; status columns and append-only logs instead | Auditability and claim history |
| Auditing | `created_at` / `updated_at` on mutable tables; `application_history` and `audit_events` are append-only | Reconstruct who changed what and when |

`AuditableEntity` truncates timestamps to microseconds so values written to
`DATETIME(6)` round-trip identically.

## 3. Table catalogue

| # | Table | Purpose | Important constraints |
|---|---|---|---|
| 1 | `roles` | Fixed lookup of the seven roles | `uk_roles_code` |
| 2 | `user_accounts` | Login identity, account state, failed-login tracking | unique username/email; `status` CHECK |
| 3 | `user_role_assignments` | Many-to-many user ↔ role, with `assigned_by`/`assigned_at` | composite PK; FKs |
| 4 | `beneficiaries` | Citizen records; optional link to a login account | unique code; unique account link; income ≥ 0 |
| 5 | `schemes` | Scheme catalogue, benefit configuration, availability window | unique code and name; date-order CHECK |
| 6 | `scheme_eligibility_rules` | Configurable rule rows, never hard-coded | field/operator CHECKs; cascade with scheme |
| 7 | `scheme_required_documents` | Documents a scheme demands | unique (scheme, document type) |
| 8 | `applications` | Claim and workflow state, frozen beneficiary snapshot | unique application number; one live application guard |
| 9 | `application_history` | Append-only timeline of status changes | indexed by application and time |
| 10 | `documents` | Metadata for files stored outside the web root | unique stored name; unique (application, type, version) |
| 11 | `benefits` | Disbursement instalments | unique (application, instalment); amount > 0 |
| 12 | `notifications` | In-app messages for one user | indexed by recipient/read/time |
| 13 | `audit_events` | Append-only security and administration log | actor username denormalised |
| 14 | `system_settings` | Typed administrative configuration | `value_type` CHECK |

## 4. Relationships

```
roles ──< user_role_assignments >── user_accounts
                                        │
                    ┌───────────────────┼───────────────────┐
                    │                   │                   │
             beneficiaries     applications (assigned      audit_events
                    │            verifier/officer/decider)         │
                    │                   │                          │
                    └──────────< applications >── schemes          │
                                        │            │             │
                          ┌─────────────┼────────────┤             │
                          │             │            │             │
                 application_history  documents   benefits         │
                                        │                          │
                                   notifications ────────────────┘
```

- A beneficiary may exist without a login account (registered by a Data Entry
  Operator). `beneficiaries.user_account_id` is nullable and unique, so an
  administrator can later link a self-registered account.
- An application belongs to exactly one beneficiary and one scheme.
- Documents, history rows, benefits and notifications cascade from their parent
  where deletion is legitimate; business parents (`beneficiaries`, `schemes`) are
  referenced with `ON DELETE RESTRICT` from applications.
- Actors referenced by history/audit use `ON DELETE SET NULL` and denormalised
  names so historical rows remain readable.

## 5. One live application per beneficiary and scheme

MySQL cannot express a partial unique index directly. The schema uses a stored
generated column plus a unique key:

```sql
active_pair TINYINT GENERATED ALWAYS AS (
    CASE WHEN status IN (
        'DRAFT', 'SUBMITTED', 'UNDER_VERIFICATION', 'NEEDS_CORRECTION',
        'VERIFIED', 'UNDER_REVIEW', 'APPROVED', 'PENDING_DISBURSEMENT',
        'PARTIALLY_DISBURSED', 'DISBURSED'
    ) THEN 1 ELSE NULL END
) STORED,
UNIQUE KEY uk_application_one_active (beneficiary_id, scheme_id, active_pair)
```

Terminal states (`REJECTED`, `CLOSED`, `WITHDRAWN`, `CANCELLED`) yield `NULL`,
and MySQL allows repeated `NULL`s in a unique index. A beneficiary can therefore
apply again after a terminal outcome, but cannot hold two live claims for the same
scheme.

The column is deliberately **not mapped** in `Application`; Hibernate validation
ignores extra database columns. `ApplicationRepository.existsByBeneficiaryIdAndSchemeIdAndStatusIn`
mirrors the same rule for friendly validation, while the unique key remains the
last line of defence.

**Verified on MySQL 8.0.44:**

| Attempt | Result |
|---|---|
| Insert a second `DRAFT` for an existing live (beneficiary, scheme) | `ERROR 1062 ... uk_application_one_active` |
| Insert a `CANCELLED` row for the same pair | Succeeds; `active_pair = NULL` |

## 6. Value sets

Enum columns are constrained with `CHECK` clauses that must stay aligned with the
Java enums:

| Column | Values |
|---|---|
| `roles.code` | `BENEFICIARY`, `DATA_ENTRY_OPERATOR`, `VERIFIER`, `SCHEME_OFFICER`, `DISBURSEMENT_OFFICER`, `REPORT_OFFICER`, `ADMINISTRATOR` |
| `user_accounts.status` | `ACTIVE`, `INACTIVE`, `LOCKED` |
| `beneficiaries.gender` | `MALE`, `FEMALE`, `OTHER` |
| `beneficiaries.category` | `GENERAL`, `OBC`, `SC`, `ST`, `EWS` |
| `schemes.status` | `DRAFT`, `ACTIVE`, `INACTIVE` |
| `schemes.benefit_type`, `benefits.benefit_type` | `CASH`, `KIT`, `SERVICE`, `SCHOLARSHIP` |
| `applications.status` | `DRAFT`, `SUBMITTED`, `UNDER_VERIFICATION`, `NEEDS_CORRECTION`, `VERIFIED`, `UNDER_REVIEW`, `APPROVED`, `REJECTED`, `PENDING_DISBURSEMENT`, `PARTIALLY_DISBURSED`, `DISBURSED`, `CLOSED`, `WITHDRAWN`, `CANCELLED` |
| `applications.eligibility_result` | `ELIGIBLE`, `INELIGIBLE`, `NOT_EVALUATED` |
| `documents.status` | `PENDING`, `VERIFIED`, `REJECTED`, `SUPERSEDED` |
| `benefits.payment_status` | `PENDING`, `PARTIAL`, `COMPLETED`, `FAILED` |
| `scheme_eligibility_rules.field_code` | `AGE`, `GENDER`, `ANNUAL_INCOME`, `CATEGORY`, `STATE`, `DISTRICT`, `OCCUPATION` |
| `scheme_eligibility_rules.operator` | `EQ`, `NEQ`, `GT`, `GTE`, `LT`, `LTE`, `IN`, `BETWEEN` |
| `system_settings.value_type` | `STRING`, `INT`, `BOOLEAN`, `DECIMAL` |

Document type codes (`IDENTITY_PROOF`, `INCOME_CERTIFICATE`, `RESIDENCE_PROOF`,
`BANK_PASSBOOK`, `PHOTO`, `DISABILITY_CERTIFICATE`, `STUDENT_PROOF`,
`LAND_RECORD`, `OTHER`) are intentionally free-form `VARCHAR(40)` rather than a
`CHECK`: schemes can introduce a new controlled code without a schema migration.
The Java enum remains the application-level vocabulary.

## 7. Index strategy

Indexes follow actual access paths rather than being added blanket-style:

- Application queues: `(status, created_at)` and `(assigned_verifier_id, status)`,
  `(assigned_officer_id, status)`, plus `(beneficiary_id, status)`.
- Beneficiary directory: `full_name`, `phone`, `district`, `status`.
- Documents: `(application_id, is_current)`, `status`, unique version tuple.
- Notifications: `(user_account_id, is_read, created_at)`.
- Audit: `(entity_type, entity_id)`, `actor_user_id`, `created_at`.
- History: `(application_id, created_at)`.
- Benefit reporting: `payment_status`, `disbursement_date`.

## 8. Seed data (fictional)

`DemoDataSeeder` runs only when `app.seed-demo-data=true`; the `dev` profile
enables it. It skips the seed if any user account already exists, so restarts do
not duplicate rows.

| Entity | Count | Notes |
|---|---|---|
| Roles | 7 | One per system role |
| Users | 8 | One per staff role + two beneficiary accounts |
| Beneficiaries | 10 | Fictional people across several districts; two linked to logins |
| Schemes | 6 | 5 active, 1 inactive with a closed window |
| Eligibility rules | 14 | Data rows, not code |
| Required documents | 18 | Per-scheme configuration |
| Applications | 14 | Exactly one in each lifecycle state |
| History rows | 68 | Plausible timelines, including versioned-document events |
| Documents | 35 | Metadata plus 1×1 PNG placeholders under `storage/uploads/demo` |
| Benefits | 5 | Completed and pending instalments |
| Notifications | 14 | Read and unread, several recipients |
| Audit events | 15 | Account, scheme, verification, decision and payment actions |
| Settings | 8 | Numbering, uploads, advisory notice, polling, login limit, export cap |

Development sign-in accounts (all passwords meet the Phase 3 policy):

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

Passwords are stored only as BCrypt hashes with cost 12.

## 9. Applying and validating the schema

```powershell
# Start the portable MySQL instance
scripts\start-db.cmd

# Apply the DDL (drops and recreates the tables; prompts for confirmation)
scripts\apply-schema.cmd

# Run the application: Hibernate validates entities against the live schema
scripts\dev.cmd spring-boot:run
```

`spring.jpa.hibernate.ddl-auto=validate` is active in all profiles. A mismatch
between an entity and the schema stops startup instead of silently altering
tables. `schema.sql` is the single source of truth.

Useful checks:

```sql
SHOW TABLES;                              -- expect 14
SELECT status, COUNT(*) FROM applications GROUP BY status;
SELECT beneficiary_id, scheme_id, COUNT(*) FROM applications
 WHERE status NOT IN ('REJECTED','CLOSED','WITHDRAWN','CANCELLED')
 GROUP BY beneficiary_id, scheme_id HAVING COUNT(*) > 1;   -- expect no rows
```

## 10. Test database

Tests use H2 in MySQL mode (`MODE=MySQL;DATABASE_TO_LOWER=TRUE`) with
`ddl-auto=create-drop`, so they run without a local MySQL server:

- `RepositoryIntegrationTest` — round-trips aggregates and exercises search,
  queue, timeline, document-version, disbursement and notification queries.
- `DemoDataSeederTest` — asserts seed volumes, full state coverage, working
  credentials, scheme configuration, coherent timelines and idempotency.

H2 does not implement the generated `active_pair` column, so the duplicate guard
is additionally verified manually against MySQL (section 5). MySQL-specific
behaviour (collation-driven case-insensitive uniqueness, `BIT(1)` booleans) is
covered by the `ddl-auto=validate` startup check and the manual guard test.

## 11. Known limitations

- `schema.sql` is a development reset script, not a versioned migration set.
  A production deployment would introduce Flyway or Liquibase.
- The seeded placeholder images are deliberately trivial 1×1 PNGs. Real upload
  handling, content sniffing and download authorisation arrive in Phase 7.
- `application_history.created_at` is supplied by the seeder for backdated demo
  timelines; normal service writes default to the current time.
- No full-text search index is defined yet; beneficiary search uses indexed
  prefix/case-insensitive matching, which is sufficient for the prototype data
  volume.