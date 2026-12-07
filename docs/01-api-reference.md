# GSBMS API Reference

Last updated: 2026-11-16 · API version `0.1.0`

GSBMS is an academic prototype. Every scheme, beneficiary and staff record in
the demo environment is **fictional**, and no endpoint calls a real government
system, bank or identity provider.

The live, generated description is available while the application runs in a
development profile:

| Resource | URL |
|---|---|
| Swagger UI | `GET /swagger-ui/index.html` |
| OpenAPI JSON | `GET /v3/api-docs` |

Both are public in development and **disabled** in the `prod` profile
(`springdoc.api-docs.enabled=false`, `springdoc.swagger-ui.enabled=false`).
Disabling them does not make the business API public.

---

## 1. Base URL and conventions

| Item | Value |
|---|---|
| Base URL | `http://localhost:8080` |
| Content type | `application/json` unless noted |
| Dates | ISO-8601 (`2026-11-16`); timestamps are UTC instants |
| Business calendar | `Asia/Kolkata` (`app.business-zone`) |
| Amounts | INR, `DECIMAL(12,2)`, serialised as JSON numbers |
| Paging | 0-based; default `page=0`, `size=20` |
| Identifiers | Numeric database ids in paths; human codes (`SCH-…`, `BEN-…`, `APP-…`) in payloads |

### Paged response envelope

Every list endpoint that pages returns the same shape:

```json
{
  "content": [],
  "page": 0,
  "size": 20,
  "totalElements": 0,
  "totalPages": 0,
  "first": true,
  "last": true
}
```

Endpoints that return a plain array (`/api/roles`, `/api/schemes/active`,
`/api/reports/schemes`, notification badge, chart aggregates) are documented as
arrays.

---

## 2. Authentication, session and CSRF

The API uses a server-side HTTP session. No bearer token or JWT is issued, and
the session id is stored in an `HttpOnly` cookie.

1. `GET /api/auth/csrf` primes the readable `XSRF-TOKEN` cookie.
2. `POST /api/auth/login` with a username and password creates the session and
   sets `GSBMS_SESSION`.
3. Every mutating request (`POST`, `PUT`, `PATCH`, `DELETE`) must send the CSRF
   value in the `X-XSRF-TOKEN` header.
4. `POST /api/auth/logout` invalidates the session and clears the context.

```http
GET /api/auth/csrf HTTP/1.1

HTTP/1.1 200 OK
Set-Cookie: XSRF-TOKEN=…; Path=/
{"headerName":"X-XSRF-TOKEN","parameterName":"_csrf"}
```

```http
POST /api/auth/login HTTP/1.1
Content-Type: application/json
X-XSRF-TOKEN: …

{"username":"admin","password":"Admin@2026"}

HTTP/1.1 200 OK
Set-Cookie: GSBMS_SESSION=…; HttpOnly; SameSite=Lax
{
  "id": 1,
  "username": "admin",
  "email": "admin@gsbms.local",
  "fullName": "Aarav Menon",
  "status": "ACTIVE",
  "roles": ["ADMINISTRATOR"],
  "mustChangePassword": false,
  "lastLoginAt": "2026-11-16T05:00:00Z",
  "beneficiaryId": null,
  "beneficiaryCode": null
}
```

A missing or invalid CSRF token is rejected with `403 CSRF_TOKEN_INVALID`
before the controller is invoked. Unauthenticated requests to protected
endpoints return `401` with `"code": "UNAUTHENTICATED"`.

Demo credentials exist only for the fictional `dev` seed; see
[`README.md`](../README.md#demo-sign-in-accounts).

### Roles

| Code | Scope |
|---|---|
| `BENEFICIARY` | Own profile, own applications, own documents, own notifications, personal dashboard |
| `DATA_ENTRY_OPERATOR` | Citizen registration, drafts they created, operational queues |
| `VERIFIER` | Claim and review documents/verification for assigned applications |
| `SCHEME_OFFICER` | Scheme configuration, claim and decide review-stage applications |
| `DISBURSEMENT_OFFICER` | Record and correct instalments, disbursement reports |
| `REPORT_OFFICER` | Read-only global registers, aggregates and CSV exports |
| `ADMINISTRATOR` | User/role administration, assignment, cancellation, closure, all reads |

Multiple roles per account are supported as a union of permissions; the demo
seed uses one role per account. Roles are enforced with method-level
`@PreAuthorize` **and** re-checked in the service layer for ownership/assignment.

---

## 3. Error contract

Every failing request returns the same shape. `fieldErrors` is present only for
validation failures.

```json
{
  "timestamp": "2026-11-16T05:12:30.123Z",
  "status": 400,
  "code": "VALIDATION_FAILED",
  "message": "One or more fields are invalid.",
  "path": "/api/beneficiaries",
  "fieldErrors": [
    { "field": "phone", "message": "Enter a 10-digit Indian mobile number starting with 6-9." }
  ]
}
```

| HTTP | Typical codes |
|---|---|
| 400 | `VALIDATION_FAILED`, `INVALID_PARAMETER`, `INVALID_ELIGIBILITY_RULE`, `INVALID_REPORT_RANGE`, `INVALID_AMOUNT`, `REMARKS_REQUIRED`, `PASSWORD_REUSED`, `CURRENT_PASSWORD_INVALID`, `DOCUMENT_TYPE_NOT_ALLOWED`, `DOCUMENT_TYPE_MISMATCH`, `DOCUMENT_CONTENT_INVALID`, `DOCUMENT_TOO_LARGE` |
| 401 | `UNAUTHENTICATED`, `AUTHENTICATION_FAILED` |
| 403 | `ACCESS_DENIED`, `CSRF_TOKEN_INVALID`, `APPLICATION_FORBIDDEN`, `BENEFICIARY_RECORD_FORBIDDEN`, `REPORT_FORBIDDEN`, `DISBURSEMENT_FORBIDDEN` |
| 404 | `NOT_FOUND`, `NOTIFICATION_NOT_FOUND`, `DOCUMENT_*` |
| 409 | `INVALID_STATE_TRANSITION`, `DUPLICATE_APPLICATION`, `DUPLICATE_BENEFICIARY`, `DUPLICATE_INSTALLMENT`, `APPLICATION_ALREADY_ASSIGNED`, `DISBURSEMENT_EXCEEDS_ENTITLEMENT`, `INSTALLMENT_LIMIT_REACHED`, `SCHEME_NOT_ACCEPTING`, `MANDATORY_DOCUMENTS_MISSING`, `DOCUMENTS_NOT_VERIFIED`, `USERNAME_TAKEN`, `EMAIL_TAKEN`, `SCHEME_NAME_TAKEN`, `SELF_ROLE_CHANGE_FORBIDDEN`, `SELF_STATUS_CHANGE_FORBIDDEN`, `SELF_PASSWORD_RESET_FORBIDDEN`, `LAST_ADMINISTRATOR` |
| 413 | `FILE_TOO_LARGE` (multipart request rejected by the servlet limit) |

State changes are only ever addressed by explicit action endpoints. No endpoint
accepts a raw `status` field for an application, and an illegal transition is
rejected with `409 INVALID_STATE_TRANSITION`.

---

## 4. Enum reference

| Enum | Values |
|---|---|
| `RoleCode` | `BENEFICIARY`, `DATA_ENTRY_OPERATOR`, `VERIFIER`, `SCHEME_OFFICER`, `DISBURSEMENT_OFFICER`, `REPORT_OFFICER`, `ADMINISTRATOR` |
| `UserStatus` | `ACTIVE`, `INACTIVE`, `LOCKED` |
| `ApplicationStatus` | `DRAFT`, `SUBMITTED`, `UNDER_VERIFICATION`, `NEEDS_CORRECTION`, `VERIFIED`, `UNDER_REVIEW`, `APPROVED`, `REJECTED`, `PENDING_DISBURSEMENT`, `PARTIALLY_DISBURSED`, `DISBURSED`, `CLOSED`, `WITHDRAWN`, `CANCELLED` |
| `SchemeStatus` | `DRAFT`, `ACTIVE`, `INACTIVE` |
| `EligibilityResult` | `ELIGIBLE`, `INELIGIBLE`, `NOT_EVALUATED` |
| `BeneficiaryStatus` | `ACTIVE`, `INACTIVE` |
| `BeneficiaryCategory` | `GENERAL`, `OBC`, `SC`, `ST`, `EWS` |
| `Gender` | `MALE`, `FEMALE`, `OTHER` |
| `DocumentTypeCode` | `IDENTITY_PROOF`, `INCOME_CERTIFICATE`, `RESIDENCE_PROOF`, `BANK_PASSBOOK`, `PHOTO`, `DISABILITY_CERTIFICATE`, `STUDENT_PROOF`, `LAND_RECORD`, `OTHER` |
| `DocumentStatus` | `PENDING`, `VERIFIED`, `REJECTED`, `SUPERSEDED` |
| `DocumentDecision` | `VERIFY`, `REJECT` |
| `VerificationOutcome` | `COMPLETE`, `REQUEST_CORRECTION` |
| `ReviewDecision` | `APPROVE`, `REJECT`, `REQUEST_CORRECTION` |
| `PaymentStatus` | `PENDING`, `PARTIAL`, `COMPLETED`, `FAILED` |
| `BenefitType` | `CASH`, `KIT`, `SERVICE`, `SCHOLARSHIP` |
| `RuleField` | `AGE`, `GENDER`, `ANNUAL_INCOME`, `CATEGORY`, `STATE`, `DISTRICT`, `OCCUPATION` |
| `RuleOperator` | `EQ`, `NEQ`, `GT`, `GTE`, `LT`, `LTE`, `IN`, `BETWEEN` |

---

## 5. Authentication endpoints

| Method | Path | Access | Purpose |
|---|---|---|---|
| `GET` | `/api/auth/csrf` | public | Prime `XSRF-TOKEN`; returns header/parameter names |
| `GET` | `/api/auth/registration-status` | public | `{ "enabled": true|false }` |
| `POST` | `/api/auth/login` | public | Create a session |
| `POST` | `/api/auth/register` | public when enabled | Beneficiary self-registration; `201` + session |
| `POST` | `/api/auth/logout` | authenticated | Invalidate session; `204` |
| `GET` | `/api/auth/me` | authenticated | Current identity/profile |
| `POST` | `/api/auth/change-password` | authenticated | `204`; rotates the session context |

**Login** accepts `{ "username", "password" }`. Failures are deliberately
ambiguous (`401 AUTHENTICATION_FAILED`) so account existence is not leaked.
Repeated failures lock the account according to the seeded security settings.

**Register** accepts the public beneficiary fields: `username`, `email`,
`password`, `confirmPassword`, `fullName`, `dateOfBirth`, `gender`, `phone`,
`addressLine`, `district`, `state`, `pincode`, `annualIncome`, `category`,
`occupation`. It creates the login identity and the linked citizen record in one
transaction. It is disabled when the `self_registration_enabled` setting is off.

**Change password** accepts `{ "currentPassword", "newPassword",
"confirmNewPassword" }`. The new password must meet the password policy:
10–72 characters, upper + lower + digit + special, different from the username,
and not equal to the current password.

---

## 6. User and role administration (Administrator only)

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/users?search=&role=&status=&page=&size=` | Paged staff accounts |
| `POST` | `/api/users` | Create a staff account; `201` |
| `GET` | `/api/users/{id}` | Account detail |
| `PUT` | `/api/users/{id}` | Update full name, email, phone |
| `PATCH` | `/api/users/{id}/status` | `{ "status": "ACTIVE" }` |
| `PUT` | `/api/users/{id}/roles` | `{ "roles": ["VERIFIER"] }` |
| `POST` | `/api/users/{id}/reset-password` | Issue a temporary password once |
| `GET` | `/api/roles` | Role catalogue |

**Create account**

```json
{
  "username": "officer.two",
  "email": "officer.two@example.test",
  "fullName": "Fictional Officer Two",
  "phone": "9000000012",
  "roles": ["SCHEME_OFFICER"],
  "password": "Str0ng!Passw0rd"
}
```

`password` may be omitted; the server then generates a strong temporary
password and returns it **once** in the `201` response. `BENEFICIARY` is not a
valid role for this endpoint; citizen logins come from public registration or
administrator account linking.

Guards that produce `403`/`409`: an administrator cannot remove their own last
administrator role (`LAST_ADMINISTRATOR`), cannot change their own status
(`SELF_STATUS_CHANGE_FORBIDDEN`) and cannot self-reset via this endpoint
(`SELF_PASSWORD_RESET_FORBIDDEN`).

> The approved plan also lists read/update endpoints for audit events and typed
> system settings. Those tables and services exist, but no HTTP controller is
> exposed in this prototype; see [Known limitations](#15-known-limitations).

---

## 7. Beneficiaries

| Method | Path | Access | Purpose |
|---|---|---|---|
| `GET` | `/api/beneficiaries?search=&district=&status=&page=&size=` | DEO, Administrator, Report Officer | Directory |
| `GET` | `/api/beneficiaries/districts` | DEO, Administrator, Report Officer | Distinct districts for filters |
| `GET` | `/api/beneficiaries/me` | Beneficiary | Own linked record |
| `PUT` | `/api/beneficiaries/me` | Beneficiary | Update own contact profile |
| `GET` | `/api/beneficiaries/{id}` | Authenticated, scoped | Detail |
| `POST` | `/api/beneficiaries` | DEO, Administrator | Register a citizen; `201` |
| `PUT` | `/api/beneficiaries/{id}` | DEO, Administrator | Update a citizen |
| `PATCH` | `/api/beneficiaries/{id}/status` | Administrator | `{ "status": "INACTIVE" }` |
| `POST` | `/api/beneficiaries/{id}/link-account` | Administrator | Link an existing login |

**Create beneficiary**

```json
{
  "fullName": "Fictional Citizen",
  "dateOfBirth": "1991-07-12",
  "gender": "FEMALE",
  "phone": "9876543210",
  "email": "citizen@example.test",
  "addressLine": "18 Fictional Avenue",
  "district": "Madurai",
  "state": "Tamil Nadu",
  "pincode": "625001",
  "annualIncome": 185000.00,
  "category": "OBC",
  "occupation": "Weaver"
}
```

Validation: phone `^[6-9][0-9]{9}$`, pincode `^[1-9][0-9]{5}$`, past date of
birth with age 0–120, income ≥ 0 with at most two decimals. A duplicate
phone + date-of-birth pair returns `409 DUPLICATE_BENEFICIARY`.

**Read scoping.** A beneficiary may read only their own linked record
(`BENEFICIARY_RECORD_FORBIDDEN` otherwise). Verifiers, scheme officers and
disbursement officers may read records tied to their assigned work; report
officers and administrators may read organisation-wide.

`POST /{id}/link-account` accepts `{ "username": "…" }` (or the documented
account identifier). One login can link to one citizen record; conflicts return
`409 ACCOUNT_ALREADY_LINKED` / `BENEFICIARY_ALREADY_LINKED`.

---

## 8. Schemes

| Method | Path | Access | Purpose |
|---|---|---|---|
| `GET` | `/api/schemes?search=&status=&page=&size=` | Authenticated (beneficiaries: active only) | Catalogue |
| `GET` | `/api/schemes/active` | Authenticated | Active schemes (apply form) |
| `GET` | `/api/schemes/{id}` | Authenticated, visibility-scoped | Detail |
| `POST` | `/api/schemes` | Officer, Administrator | Create draft; `201` |
| `PUT` | `/api/schemes/{id}` | Officer, Administrator | Edit configuration |
| `PATCH` | `/api/schemes/{id}/status` | Administrator | `{ "status": "ACTIVE" }` |
| `GET` | `/api/schemes/{id}/eligibility-rules` | Staff | Configured rules |
| `PUT` | `/api/schemes/{id}/eligibility-rules` | Officer, Administrator | Replace rule set |
| `GET` | `/api/schemes/{id}/required-documents` | Staff | Document requirements |
| `PUT` | `/api/schemes/{id}/required-documents` | Officer, Administrator | Replace document set |

**Create scheme**

```json
{
  "name": "Fictional Livelihood Scheme",
  "description": "A fictional scheme for the academic prototype.",
  "eligibilityCriteria": "Human-readable criteria entered by an officer.",
  "benefitDetails": "A fictional cash benefit paid in two instalments.",
  "benefitType": "CASH",
  "defaultBenefitAmount": 4000.00,
  "allowsInstallments": true,
  "maxInstallments": 2,
  "applicationOpenFrom": "2026-01-01",
  "applicationOpenTo": "2027-12-31"
}
```

`openFrom` must not be after `openTo` (`INVALID_APPLICATION_WINDOW`); names are
unique (`SCHEME_NAME_TAKEN`). A new scheme starts as `DRAFT`. Only `ACTIVE`
schemes accept submissions and only within the configured window
(`SCHEME_NOT_ACCEPTING`).

**Eligibility rules** are an ordered replacement set:

```json
{
  "rules": [
    {
      "fieldCode": "AGE",
      "operator": "BETWEEN",
      "value1": "18",
      "value2": "60",
      "failureMessage": "Applicants must be between 18 and 60.",
      "displayOrder": 1,
      "active": true
    },
    {
      "fieldCode": "ANNUAL_INCOME",
      "operator": "LTE",
      "value1": "250000",
      "failureMessage": "Income must not exceed the configured limit.",
      "displayOrder": 2,
      "active": true
    }
  ]
}
```

Numeric fields (`AGE`, `ANNUAL_INCOME`) accept `EQ/NEQ/GT/GTE/LT/LTE/BETWEEN`;
text fields (`GENDER`, `CATEGORY`, `STATE`, `DISTRICT`, `OCCUPATION`) accept
`EQ/NEQ/IN`. Invalid combinations return `400 INVALID_ELIGIBILITY_RULE` with
indexed field errors such as `rules[0].operator`.

**Required documents** use the controlled `DocumentTypeCode` vocabulary:

```json
{
  "documents": [
    { "documentTypeCode": "IDENTITY_PROOF", "label": "Photo identity",
      "mandatory": true, "displayOrder": 1 }
  ]
}
```

These are configurable assumptions. The prototype does not claim that any rule
or document is an official government requirement.

---

## 9. Applications and workflow

| Method | Path | Access | Purpose |
|---|---|---|---|
| `GET` | `/api/applications?search=&status=&page=&size=` | Authenticated, role-scoped | List |
| `GET` | `/api/applications/{id}` | Owner or scoped staff | Detail |
| `GET` | `/api/applications/{id}/history` | Owner or scoped staff | Append-only timeline |
| `GET` | `/api/applications/{id}/documents` | Owner or scoped staff | Document versions |
| `POST` | `/api/applications/{id}/eligibility-check` | Owner, DEO, Verifier, Administrator | Run advisory engine |
| `POST` | `/api/applications` | Beneficiary, DEO | Create draft; `201` |
| `PUT` | `/api/applications/{id}` | Owner/DEO, draft states | Change selected scheme |
| `POST` | `/api/applications/{id}/submit` | Owner/DEO | `DRAFT → SUBMITTED` |
| `POST` | `/api/applications/{id}/resubmit` | Owner/DEO | `NEEDS_CORRECTION → UNDER_VERIFICATION` |
| `POST` | `/api/applications/{id}/withdraw` | Beneficiary owner | Withdraw a `DRAFT` or `NEEDS_CORRECTION` claim; body `{ "reason" }` optional |
| `POST` | `/api/applications/{id}/cancel` | Administrator | `{ "reason": "…" }` (10–1000 chars) |
| `POST` | `/api/applications/{id}/close` | Administrator | Optional `{ "reason" }` |
| `POST` | `/api/applications/{id}/claim-verification` | Verifier | Self-claim from queue |
| `POST` | `/api/applications/{id}/assign-verifier` | Administrator | `{ "userId": 12 }` |
| `POST` | `/api/applications/{id}/verification` | Assigned Verifier | `COMPLETE` or `REQUEST_CORRECTION` |
| `POST` | `/api/applications/{id}/claim-review` | Scheme Officer | Self-claim review queue |
| `POST` | `/api/applications/{id}/assign-officer` | Administrator | `{ "userId": 15 }` |
| `POST` | `/api/applications/{id}/decision` | Assigned Officer | `APPROVE`, `REJECT`, `REQUEST_CORRECTION` |

**Create draft** accepts `{ "schemeId": 3 }` for a beneficiary (the linked
citizen is inferred) or `{ "beneficiaryId": 7, "schemeId": 3 }` for a DEO. A live
duplicate for the same beneficiary and scheme returns
`409 DUPLICATE_APPLICATION`.

**Eligibility check** compares the citizen's current record with the flat AND of
active configured rules. The result is `ELIGIBLE`, `INELIGIBLE` or
`NOT_EVALUATED`, with a per-rule explanation. It is **advisory**; it is not an
official determination. Submission can be blocked by an `INELIGIBLE` result
according to the `eligibility_blocking_enabled` setting.

**Verification** body:

```json
{
  "outcome": "COMPLETE",
  "remarks": "All mandatory documents verified."
}
```

`COMPLETE` requires every mandatory document type to have a current `VERIFIED`
version (`MANDATORY_DOCUMENTS_MISSING` / `DOCUMENTS_NOT_VERIFIED`).
`REQUEST_CORRECTION` requires remarks and moves the claim to
`NEEDS_CORRECTION`.

**Decision** body:

```json
{
  "decision": "APPROVE",
  "remarks": "Eligible under the configured scheme rules."
}
```

`APPROVE` moves the claim to `PENDING_DISBURSEMENT`; `REJECT` requires remarks
of 10–1000 characters (`REMARKS_REQUIRED`); `REQUEST_CORRECTION` returns the
claim through the correction cycle. Only the assigned officer passes the guard
(`APPLICATION_FORBIDDEN` / `INVALID_STATE_TRANSITION` otherwise).

---

## 10. Documents

| Method | Path | Access | Purpose |
|---|---|---|---|
| `POST` | `/api/applications/{id}/documents` | Beneficiary owner, DEO | Multipart upload; `201` |
| `GET` | `/api/applications/{id}/documents/{documentId}/download` | Authorised scope | Stream file as attachment |
| `POST` | `/api/applications/{id}/documents/{documentId}/review` | Assigned Verifier | `{ "decision": "VERIFY"|"REJECT", "remarks": "…" }` |

Upload is `multipart/form-data` with:

| Part | Value |
|---|---|
| `documentType` | A `DocumentTypeCode` required by the scheme |
| `file` | Non-empty PDF, JPG/JPEG or PNG, ≤ 5 MB |

Controls enforced server-side: extension allow-list, magic-byte/content sniffing,
SHA-256 integrity record, server-generated storage name (no client path),
private storage outside the web root, versioning with the previous row marked
`SUPERSEDED`, and an audit row for every upload/download/review. A disallowed
extension returns `400 DOCUMENT_TYPE_NOT_ALLOWED`; content that does not match
the extension returns `400 DOCUMENT_CONTENT_INVALID`; a declared MIME type that
contradicts the extension returns `400 DOCUMENT_TYPE_MISMATCH`. A file above the
servlet multipart limit returns `413 FILE_TOO_LARGE`; the service-level size
guard uses `400 DOCUMENT_TOO_LARGE` when that limit is raised.

---

## 11. Disbursements

| Method | Path | Access | Purpose |
|---|---|---|---|
| `GET` | `/api/applications/{applicationId}/benefits` | Owner, scoped staff | Instalment history |
| `POST` | `/api/applications/{applicationId}/benefits` | Disbursement Officer | Record instalment; `201` |
| `PATCH` | `/api/benefits/{benefitId}` | Disbursement Officer | Correct payment status/reference |

**Record instalment**

```json
{
  "benefitType": "CASH",
  "amount": 1000.00,
  "disbursementDate": "2026-11-16",
  "paymentStatus": "COMPLETED",
  "paymentReference": "PAY-2026-0001",
  "remarks": "First instalment."
}
```

Only `PENDING_DISBURSEMENT` and `PARTIALLY_DISBURSED` applications accept a
record. The instalment number is allocated by the server under a row lock.
Guards: amount `> 0` and no more than the remaining entitlement
(`DISBURSEMENT_EXCEEDS_ENTITLEMENT`), no future date
(`FUTURE_PAYMENT_DATE`), instalment limit (`INSTALLMENT_LIMIT_REACHED`), and
duplicate allocation (`DUPLICATE_INSTALLMENT`). When cumulative completed
amounts reach the scheme entitlement the application becomes `DISBURSED`;
otherwise it becomes `PARTIALLY_DISBURSED` (or stays payable for a partial
single instalment).

Records are administrative only. No bank transfer or payment gateway is called.

---

## 12. Notifications

| Method | Path | Access | Purpose |
|---|---|---|---|
| `GET` | `/api/notifications?unreadOnly=&page=&size=` | Authenticated | Own notifications |
| `GET` | `/api/notifications/unread-count` | Authenticated | `{ "count": 2, "pollSeconds": 30 }` |
| `PATCH` | `/api/notifications/{id}/read` | Owner | `204` |
| `PATCH` | `/api/notifications/read-all` | Authenticated | `204` |

Reads and mutations are always scoped to the signed-in account. Another user's
notification id returns `404 NOTIFICATION_NOT_FOUND`. Delivery is in-app only
and the UI polls every 30 seconds by default
(`notifications.poll.interval.seconds`).

---

## 13. Reports and exports

| Method | Path | Access | Purpose |
|---|---|---|---|
| `GET` | `/api/reports/dashboard` | All authenticated | Role-shaped KPI payload |
| `GET` | `/api/reports/applications` | Administrator, Report Officer; operational staff role-scoped | Application register |
| `GET` | `/api/reports/beneficiaries` | Administrator, Report Officer | Beneficiary register |
| `GET` | `/api/reports/schemes` | Administrator, Report Officer | Scheme register (array) |
| `GET` | `/api/reports/disbursements` | Administrator, Report Officer, Disbursement Officer | Disbursement register |
| `GET` | `/api/reports/applications/by-status` | Administrator, Report Officer | Chart aggregate |
| `GET` | `/api/reports/applications/by-scheme` | Administrator, Report Officer | Chart aggregate |
| `GET` | `/api/reports/disbursements/summary` | Administrator, Report Officer, Disbursement Officer | Chart aggregate |
| `GET` | `/api/reports/{applications\|beneficiaries\|schemes\|disbursements}/export.csv` | Administrator, Report Officer | CSV download |

**Dashboard.** The payload is shaped by the caller's role:

```json
{
  "scope": "STAFF",
  "primaryRole": "ADMINISTRATOR",
  "reportDate": "2026-11-16",
  "system": {
    "totalBeneficiaries": 10,
    "activeSchemes": 4,
    "totalApplications": 14,
    "pendingApplications": 5,
    "approvedApplications": 4,
    "rejectedApplications": 1,
    "totalDisbursedAmount": 12500.00
  },
  "queues": [
    { "code": "PENDING_APPLICATIONS", "label": "Pending applications", "count": 5 }
  ]
}
```

`system` is returned only to roles allowed to see organisation-wide totals.
`personal` is returned only to a beneficiary. Every other role receives only its
own queue counters. A beneficiary therefore never sees global figures.

**Filters.** Application register/export supports `search`, `status`,
`schemeId`, `eligibility`, `from`, `to`; beneficiary register/export supports
`search`, `district`, `category`, `status`, `from`, `to`; scheme register/export
supports `status`, `from`, `to`; disbursement register/export supports `status`,
`schemeId`, `from`, `to`. An inverted range returns
`400 INVALID_REPORT_RANGE`.

**CSV.** Exports are UTF-8 with a BOM, RFC-4180 quoting, CRLF rows, a
`Content-Disposition` attachment filename, and cells beginning with
`= + - @` prefixed with an apostrophe to prevent spreadsheet formula injection.
Exports are capped at 5,000 rows and reuse the register filters.

---

## 14. Frontend page access

Server-side page rules complement the API guards (enabled by
`app.page-access.enabled`):

| Path | Roles |
|---|---|
| `/pages/admin/**` | Administrator |
| `/pages/beneficiary/**` | Beneficiary |
| `/pages/deo/**` | Data Entry Operator |
| `/pages/verifier/**` | Verifier |
| `/pages/officer/**` | Scheme Officer |
| `/pages/disbursement/**` | Disbursement Officer |
| `/pages/reports/**` | Report Officer |
| `/pages/shared/reports.html` | Any staff role |
| `/app.html`, `/pages/shared/**` | Any authenticated account |

The browser guard (`guard.js`) is a convenience only; it is never the security
boundary.

---

## 15. Known limitations

- Audit events and typed system settings are persisted but have **no HTTP
  read/update controller** in this prototype; administrators use the database
  tooling documented in the deployment guide.
- No official government eligibility formula, identity verification, bank
  integration, SMS/e-mail provider, PDF/Excel export, object storage,
  antivirus scanning or automated backup scheduler is included.
- CSV export is synchronous and in-memory, capped at 5,000 rows.
- Bulk operations are not provided; scheme rule/document sets are replaced
  wholesale.
- The OpenAPI description is generated from the controllers and DTOs; the
  narrative in this document remains the authoritative explanation of
  business rules.
