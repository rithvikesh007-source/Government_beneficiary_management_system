# Phase 4 — Beneficiary management

Status: complete (2026-11-14)

This phase adds the citizen record lifecycle: staff registration, directory search,
record maintenance, administrator status control, self-service contact updates and
administrator-assisted account linking.

---

## 1. What was built

### Backend

| File | Purpose |
|---|---|
| `entity/Beneficiary.java` | Existing citizen entity used by the directory (no schema change) |
| `dto/beneficiary/CreateBeneficiaryRequest.java` | Validated staff registration payload |
| `dto/beneficiary/UpdateBeneficiaryRequest.java` | Validated full staff edit payload |
| `dto/beneficiary/UpdateOwnProfileRequest.java` | Contact fields a beneficiary may change |
| `dto/beneficiary/UpdateBeneficiaryStatusRequest.java` | Administrator status change |
| `dto/beneficiary/LinkBeneficiaryAccountRequest.java` | Login linking request |
| `dto/beneficiary/BeneficiarySummaryResponse.java` | Directory row contract |
| `dto/beneficiary/BeneficiaryDetailResponse.java` | Full record plus linked-login metadata |
| `service/BeneficiaryCodeAllocator.java` | Shared `BEN-YYYY-NNNN` allocator (also used by self-registration) |
| `service/NotificationService.java` | Creates in-app notifications for linked accounts |
| `service/BeneficiaryService.java` | Directory, create/update, status, self-service, linking and access gates |
| `controller/BeneficiaryController.java` | REST endpoints and method-level role rules |
| `repository/BeneficiaryRepository.java` | Detail fetch graph, own-record lookup, district list, account fetch for search |
| `repository/ApplicationRepository.java` | Assignment checks used for scoped staff reads |

### Frontend

| File | Purpose |
|---|---|
| `static/pages/shared/beneficiaries.html` | Shared directory page for DEO, administrator and report officer |
| `static/js/pages/beneficiaries.js` | Filters, pagination, detail, create/edit, status and linking dialogs |
| `static/pages/beneficiary/profile.html` | Beneficiary self-service profile |
| `static/js/pages/beneficiary-profile.js` | Loads `/api/beneficiaries/me` and saves contact details |
| `static/js/core/shell.js` | Role-aware navigation entries for the pages above |
| `static/css/components.css` | Reuses the Phase 3 table, filter and dialog system |

---

## 2. Permission model

| Capability | BENEFICIARY | DEO | VERIFIER | SCHEME_OFFICER | DISBURSEMENT_OFFICER | REPORT_OFFICER | ADMINISTRATOR |
|---|---|---|---|---|---|---|---|
| Read own record (`/me`) | yes | — | — | — | — | — | — |
| Update own contact details | yes | — | — | — | — | — | — |
| Directory search | — | yes | — | — | — | yes | yes |
| Register beneficiary | — | yes | — | — | — | — | yes |
| Update beneficiary | — | yes | — | — | — | — | yes |
| Read a specific record | own only | yes | assigned applications | assigned applications | approved applications | yes | yes |
| Change record status | — | — | — | — | — | — | yes |
| Link a login account | — | — | — | — | — | — | yes |

The UI hides unavailable actions, but every rule is enforced by `@PreAuthorize`
and by `BeneficiaryService.ensureCanRead()` on the server.

A beneficiary reading another citizen's id receives `403
BENEFICIARY_RECORD_FORBIDDEN`. A verifier or scheme officer without a matching
assignment receives the same response.

---

## 3. API endpoints

| Method | Path | Roles | Purpose |
|---|---|---|---|
| GET | `/api/beneficiaries` | DEO, ADMIN, REPORT_OFFICER | Search/filter/page the directory |
| GET | `/api/beneficiaries/districts` | DEO, ADMIN, REPORT_OFFICER | Filter options |
| POST | `/api/beneficiaries` | DEO, ADMIN | Register a citizen record |
| GET | `/api/beneficiaries/{id}` | owner or scoped staff | Record detail |
| PUT | `/api/beneficiaries/{id}` | DEO, ADMIN | Full record update |
| PATCH | `/api/beneficiaries/{id}/status` | ADMIN | Activate or deactivate |
| POST | `/api/beneficiaries/{id}/link-account` | ADMIN | Attach an existing login |
| GET | `/api/beneficiaries/me` | BENEFICIARY | Own record |
| PUT | `/api/beneficiaries/me` | BENEFICIARY | Own contact details |

### Validation highlights

- Full name required, at most 120 characters.
- Date of birth must be in the past and correspond to age 0–120.
- Phone matches `^[6-9][0-9]{9}$`; PIN matches `^[1-9][0-9]{5}$`.
- Annual income must be non-negative with at most two decimals.
- A duplicate phone number plus date of birth is rejected with
  `409 DUPLICATE_BENEFICIARY`.
- Self-service updates ignore staff-controlled fields (identity, income,
  category and status).

### Behaviour

- New records start `ACTIVE` and receive the next `BEN-YYYY-NNNN` code.
- Every create, update, status change and link writes an audit row
  (`BENEFICIARY_CREATED`, `BENEFICIARY_UPDATED`,
  `BENEFICIARY_STATUS_CHANGED`, `ROLE_ASSIGNED`).
- When a record has a linked login, staff updates and status changes create
  in-app notifications for that account. Linking grants the `BENEFICIARY` role
  if it is missing.
- An account may be linked to only one citizen record, and a record to only one
  account.

---

## 4. How to run

```cmd
scripts\dev.cmd
```

Open <http://localhost:8080> and sign in as `deo` / `Deo@2026` (directory and
registration), `admin` / `Admin@2026` (status and linking), `reports` /
`Reports@2026` (read-only directory) or `beneficiary1` / `Beneficiary@2026`
(self-service profile).

---

## 5. How to test

```cmd
scripts\dev.cmd -q "-Dtest=BeneficiaryManagementTest,PageAccessSecurityTest" test
```

`BeneficiaryManagementTest` covers creation, validation, duplicate rejection,
directory role gates, ownership (IDOR), staff-controlled field protection,
assignment-scoped reads, status notification, account linking and audit rows.

Manual checks:

1. As `deo`, open **Beneficiaries**, register a citizen, then search by name,
   code and phone and filter by district and status.
2. As `admin`, deactivate the record and confirm the linked account receives a
   notification. Reopen the record detail to confirm the new status.
3. As `beneficiary1`, open **My profile**, change the phone and address, and
   confirm identity and income cannot be edited.
4. Open another beneficiary's id directly in the URL while signed in as
   `beneficiary1` and confirm the API returns `403`.

---

## 6. Known limitations

- The shared directory is a single page for the three read roles rather than
  separate DEO/admin/report copies; access is still role-gated on the server.
- Positioning (district) is free text; there is no reference master list.
- Notifications created in this phase are visible in later phases when the
  notification centre is delivered.

---

## 7. Next phase

Phase 5 — scheme management: scheme catalogue, status control, eligibility-rule
configuration, required-document configuration and staff/public scheme pages.