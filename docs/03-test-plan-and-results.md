# Test Plan and Results — Phase 11

Last updated: 2026-11-16 · Build: Spring Boot 3.5.16 · Java 17

This document records how GSBMS is tested, what each suite proves, and the
results of the Phase 11 hardening run. GSBMS is an academic prototype built
with fictional data; these tests verify the implementation, not compliance with
any official government scheme.

---

## 1. Objective and scope

| Level | Tool | Scope |
|---|---|---|
| Unit | JUnit 5 (+ AssertJ) | Password policy, business calendar, CSV safety, eligibility evaluator and rule validator |
| Integration | `@SpringBootTest` + MockMvc | Every controller, validation failure, role denial, ownership scoping, state transitions and persistence |
| Security | Spring Security test + MockMvc | Session authentication, CSRF, separation of duties, IDOR, write restrictions, unauthenticated access |
| API documentation | MockMvc + springdoc | Generated OpenAPI document, Swagger UI reachability and the public/protected boundary |
| API collection | Postman | Login → role actions → negative cases, with automatic CSRF handling |

Out of scope: real government portals, payment gateways, identity providers,
SMS/e-mail delivery, load testing and penetration testing beyond the documented
HTTP/role checks.

---

## 2. Environment

| Item | Value |
|---|---|
| JDK | Temurin 17 |
| Maven | 3.9.16 (portable wrapper) |
| Spring Boot | 3.5.16 |
| Test database | H2 in MySQL mode, `ddl-auto=create-drop` |
| Test profile | `src/test/resources/application-test.yml`, page access disabled there |
| Coverage | JaCoCo 0.8.13, report only (no failing threshold) |
| API docs | springdoc-openapi 2.8.13 |
| Command | `scripts\dev.cmd verify` |

Each integration suite uses its own H2 database name so contexts do not share
state. Fixtures create roles, accounts, beneficiaries, schemes, applications and
disbursements through repositories; no test depends on the development seed
except `DemoDataSeederTest`, which intentionally enables it.

---

## 3. How to run

```powershell
# Full build, all tests and the JaCoCo report
scripts\dev.cmd verify

# Unit tests only
scripts\dev.cmd test -Dtest=PasswordPolicyTest,BusinessDateTest,ReportCsvWriterTest,EligibilityRuleEvaluatorTest,EligibilityRuleValidatorTest

# Security-focused integration tests
scripts\dev.cmd test -Dtest=SeparationOfDutiesTest,SecurityBaselineTest,PageAccessSecurityTest

# Single suite
scripts\dev.cmd test -Dtest=SeparationOfDutiesTest
```

Reports:

| Output | Location |
|---|---|
| Surefire text/XML | `target/surefire-reports/` |
| JaCoCo HTML | `target/site/jacoco/index.html` |
| JaCoCo CSV | `target/site/jacoco/jacoco.csv` |
| Phase 11 build log | `target/phase11-verify.log` |

---

## 4. Unit tests (35)

| Class | Tests | What is pinned |
|---|---:|---|
| `PasswordPolicyTest` | 7 | Accepted/rejected passwords, blank input, every character class, 10/72 boundaries, username equality, confirmation mismatch, requirement text |
| `BusinessDateTest` | 4 | Configured `Asia/Kolkata` zone, day flip at 20:30 UTC, inclusive start / exclusive next-day bounds, null handling, fixed offsets |
| `ReportCsvWriterTest` | 7 | UTF-8 BOM, CRLF rows, header-only output, RFC-4180 quoting, formula prefix for `= + - @`, null/empty cells, `BigDecimal` rendering |
| `EligibilityRuleEvaluatorTest` | 8 | Age, income, gender/category/state/district/occupation, all numeric operators, `BETWEEN`, `IN`, case-insensitive text, missing details never pass, malformed rules fail safely, invalid operator/field combinations |
| `EligibilityRuleValidatorTest` | 9 | Valid numeric/text rules, empty set, invalid operator for field type, `IN` on numeric, `BETWEEN` second value, numeric parsing and scale, unused second value, indexed multi-rule errors, list normalisation |

Unit tests are fast and do not start a Spring context.

---

## 5. Integration tests (124)

| Class | Tests | Coverage focus |
|---|---:|---|
| `RepositoryIntegrationTest` | 4 | Entity mappings, repositories, generated duplicate guard |
| `DemoDataSeederTest` | 6 | Fictional seed completeness, credentials, every application state, referential consistency |
| `SecurityBaselineTest` | 5 | 401/403 shape, CSRF rejection, security headers, session behaviour |
| `PageAccessSecurityTest` | 11 | Every role-specific page path, redirects and forbidden pages |
| `AuthenticationAndUserManagementTest` | 13 | Login/logout, lockout, registration toggle, admin user CRUD, roles, password reset/change |
| `BeneficiaryManagementTest` | 10 | Directory, validation, duplicates, scoped reads, self-profile, status changes, account linking |
| `SchemeManagementTest` | 8 | Catalogue visibility, creation, status control, rule/document replacement and validation |
| `ApplicationWorkflowTest` | 10 | Drafts, submit guards, claim/assign, verification, correction cycle, decision, cancellation, history |
| `DocumentManagementTest` | 7 | Upload validation, magic bytes, size, SHA-256 integrity, versioning, authorised download, review decisions |
| `EligibilityManagementTest` | 9 | Advisory evaluation, persisted explanation, blocking setting, re-check endpoint, role scoping |
| `DisbursementManagementTest` | 13 | Entitlement, instalment limits, partial/complete states, correction, future dates, double-payment guards |
| `NotificationAndReportTest` | 10 | Notification ownership, dashboards, all report filters, CSV filters/formula safety, role matrix |
| `SeparationOfDutiesTest` | 14 | Full negative role matrix and IDOR checks (section 6) |
| `OpenApiDocumentationTest` | 3 | OpenAPI document, Swagger UI and protected business endpoints |

The integration suites cover both happy paths and the documented failures:
validation (`400`), unauthenticated (`401`), wrong role/owner (`403`), missing
resource (`404`) and illegal transition (`409`).

---

## 6. Separation-of-duties results

The approved plan lists seven guarantees. Each row is verified by
`SeparationOfDutiesTest`; the whole class passed in the Phase 11 run.

| # | Guarantee | Test method | Result |
|---|---|---|---|
| 1 | A Scheme Officer cannot verify documents or complete verification | `schemeOfficerCannotVerify` | Pass — claim, verification and document review all `403 ACCESS_DENIED` |
| 2 | Only the Verifier completes verification | `onlyVerifierCompletesVerification` | Pass — administrator, report, DEO, disbursement and officer all `403` |
| 3 | A Verifier cannot approve, reject or claim review | `verifierCannotDecide`, `onlySchemeOfficerClaimsReview` | Pass — decision, review claim and cancellation all `403` |
| 4 | A Disbursement Officer cannot approve or verify | `disbursementOfficerCannotApprove` | Pass — decision, verification and claims all `403` |
| 5 | A Data Entry Operator cannot verify, approve or disburse | `dataEntryOperatorCannotAdvanceTheClaim` | Pass — verification, decision and benefit recording all `403` |
| 6 | A Beneficiary cannot read another citizen's data (IDOR) | `beneficiaryCannotReadAnotherProfile`, `beneficiaryCannotReadAnotherApplication`, `beneficiaryCannotUseStaffEndpoints` | Pass — profile (`BENEFICIARY_RECORD_FORBIDDEN`), application/timeline/documents (`APPLICATION_FORBIDDEN`), staff directories and reports `403` |
| 7 | Report Officer has no write access anywhere | `reportOfficerHasNoWriteAccess` | Pass — beneficiary, scheme, application, user, role, decision, benefit and status writes all `403`; read registers still `200` |
| 8 | Only the Administrator manages users and roles | `onlyAdministratorManagesUsersAndRoles` | Pass — six non-admin roles denied list/create/reset/roles/status; administrator reaches both lists |
| 9 | Assignment is administrator-only | `assignmentIsAdministratorOnly` | Pass — assign-verifier and assign-officer denied to five staff roles |

Additional security checks in the collection and earlier suites:

- CSRF token required on every mutation (`SecurityBaselineTest`, Postman).
- Session fixed/changed at login; logout invalidates the session.
- Document storage rejects path traversal, mismatched magic bytes and oversize
  files (`DocumentManagementTest`).
- SQL injection probes are bound parameters; hostile text cannot change filters
  (Postman negative folder and repository queries).
- Search/list endpoints return only the caller's role scope.

---

## 7. API documentation checks

`OpenApiDocumentationTest` asserts:

| Check | Result |
|---|---|
| `GET /v3/api-docs` returns `200` with OpenAPI JSON | Pass |
| Title/version are `GSBMS API` / `0.1.0` | Pass |
| Session-cookie and `X-XSRF-TOKEN` security schemes are declared | Pass |
| Real paths are present (`/api/auth/login`, `/api/applications/{id}/decision`, CSV export, `/api/users/{id}/roles`) | Pass |
| Swagger UI is served at `/swagger-ui/index.html`; `/swagger-ui.html` redirects | Pass |
| `/api/applications` and `/api/reports/dashboard` still return `401` without a session | Pass |
| Production profile disables both docs endpoints | Configuration check (`application-prod.yml`); not exercised by a prod-profile boot because prod intentionally fails fast without environment secrets |

The curated narrative reference is [`01-api-reference.md`](01-api-reference.md).

---

## 8. Postman collection

Files:

- `docs/postman/GSBMS.postman_collection.json` — 106 requests in 10 folders.
- `docs/postman/GSBMS.postman_environment.json` — local host and fictional demo
  credentials.
- `docs/postman/sample-document.png` — 1×1 PNG used for the upload request.

The collection uses a collection-level pre-request script to copy the readable
`XSRF-TOKEN` cookie into `X-XSRF-TOKEN`. Run the folders in order; each folder
signs in with the role it needs. Where workflow state depends on seeded data,
the test asserts the documented status set (for example `201` or `409`) rather
than an invented happy path.

| Folder | Requests | Demonstrates |
|---|---:|---|
| `00 Authentication and API docs` | 8 | CSRF, login, `/me`, OpenAPI, Swagger UI, logout, 401 after logout |
| `01 Beneficiaries` | 12 | DEO create/list/update, admin-only status denial, self-profile, IDOR |
| `02 Schemes` | 11 | Catalogue, create, rule/document replacement, invalid rule, admin-only status |
| `03 Applications and workflow` | 20 | Draft, eligibility, timeline, submit, claim, separation of duties, cancellation, IDOR |
| `04 Documents` | 6 | PNG upload, download, verifier review, path traversal |
| `05 Disbursement` | 7 | Instalment record/correct, officer denial |
| `06 Notifications` | 5 | Ownership-scoped list, badge and read operations |
| `07 Reports` | 17 | Dashboard scopes, registers, charts, four CSV exports, inverted range, role denial |
| `08 Administration` | 12 | Users/roles CRUD, reset, status, report-officer denial |
| `09 Negative security checks` | 8 | SQL injection probe, missing CSRF, escalation attempts, post-logout 401 |

To execute:

1. Start MySQL and the app: `scripts\start-db.cmd`, `scripts\dev.cmd spring-boot:run`.
2. Import the collection and environment into Postman.
3. Select the environment and run the collection top-to-bottom.

The collection is a manual/exploratory aid. Automated acceptance remains
`scripts\dev.cmd verify`.

---

## 9. Phase 11 results

Command: `cmd /c "scripts\dev.cmd verify"` on 2026-11-16.

| Metric | Result |
|---|---|
| Total tests | **159** |
| Failures | **0** |
| Errors | **0** |
| Skipped | **0** |
| Build | **BUILD SUCCESS** |
| Packaging | Executable JAR produced |
| Total build time | 01:10 min |
| Service-layer line coverage | **92.4 %** (2,422 / 2,621) — target ≥ 80 % |
| Service-layer branch coverage | 73.1 % (776 / 1,062) |
| Overall line coverage | 91.8 % (4,089 / 4,456) |

### Coverage by package

| Package | Line coverage |
|---|---|
| `com.gsbms.service` | 92.4 % |
| `com.gsbms.config` | 98.9 % |
| `com.gsbms.domain.enums` | 98.4 % |
| `com.gsbms.controller` | 89.7 % |
| `com.gsbms.security` | 86.0 % |
| `com.gsbms.entity` | 83.0 % |
| `com.gsbms.dto.report` | 81.8 % |
| All DTO packages | 100 % |
| `com.gsbms.exception` | 50.0 % (mostly container/handler branches) |

### Test counts by class

| Class | Tests |
|---|---:|
| `DemoDataSeederTest` | 6 |
| `RepositoryIntegrationTest` | 4 |
| `SecurityBaselineTest` | 5 |
| `HealthEndpointTest` | 1 |
| `AuthenticationAndUserManagementTest` | 13 |
| `BeneficiaryManagementTest` | 10 |
| `SchemeManagementTest` | 8 |
| `ApplicationWorkflowTest` | 10 |
| `DocumentManagementTest` | 7 |
| `EligibilityManagementTest` | 9 |
| `DisbursementManagementTest` | 13 |
| `NotificationAndReportTest` | 10 |
| `PageAccessSecurityTest` | 11 |
| `SeparationOfDutiesTest` | 14 |
| `OpenApiDocumentationTest` | 3 |
| `PasswordPolicyTest` | 7 |
| `BusinessDateTest` | 4 |
| `ReportCsvWriterTest` | 7 |
| `EligibilityRuleEvaluatorTest` | 8 |
| `EligibilityRuleValidatorTest` | 9 |
| **Total** | **159** |

---

## 10. Defects and hardening changes during Phase 11

| Item | Change |
|---|---|
| Missing live API description | Added springdoc 2.8.13 and `OpenApiConfig`; public in dev, disabled in prod |
| No coverage measurement | Added JaCoCo 0.8.13 `prepare-agent` + `report` (no threshold, so the build never fails on an uncovered getter) |
| Separation-of-duties guarantees only implied by other suites | Added a dedicated 14-test negative matrix with distinct domain error-code assertions for IDOR |
| Security documentation drift | Documented `CSRF_TOKEN_INVALID`, `AUTHENTICATION_FAILED` and role scoping in the API reference |
| API collection absent | Added the 106-request Postman collection, environment and sample upload file |

No functional regression was required in the application code: all earlier
phase suites stayed green throughout.

---

## 11. Known test gaps

- No MySQL-backed test run in CI; tests use H2 in MySQL mode. Phase 12 verifies
  the packaged JAR against a fresh MySQL instance.
- No browser automation (Playwright/Selenium); UI behaviour is covered by page
  access tests and the documented manual walkthrough.
- No performance, load or penetration test.
- JaCoCo reports line/branch coverage only; mutation testing is not used.
- Audit-event and system-setting HTTP surfaces are not implemented, so no tests
  assert them; see the API reference's known limitations.
