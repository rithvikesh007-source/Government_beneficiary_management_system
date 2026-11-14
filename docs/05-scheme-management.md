# Phase 5 — Scheme management

Status: complete (2026-11-14)

This phase delivers the scheme catalogue: scheme creation and maintenance,
administrator status control, configurable eligibility conditions and required
document sets, plus a role-aware catalogue page.

---

## 1. What was built

### Backend

| File | Purpose |
|---|---|
| `dto/scheme/CreateSchemeRequest.java` | Validated creation payload |
| `dto/scheme/UpdateSchemeRequest.java` | Validated full update payload |
| `dto/scheme/UpdateSchemeStatusRequest.java` | Administrator status change |
| `dto/scheme/EligibilityRuleRequest.java`, `ReplaceEligibilityRulesRequest.java` | Replacement rule set |
| `dto/scheme/RequiredDocumentRequest.java`, `ReplaceRequiredDocumentsRequest.java` | Replacement document set |
| `dto/scheme/SchemeSummaryResponse.java` | Catalogue row contract |
| `dto/scheme/SchemeDetailResponse.java` | Full scheme plus rules and documents |
| `dto/scheme/EligibilityRuleResponse.java`, `RequiredDocumentResponse.java` | Configuration row contracts |
| `service/EligibilityRuleValidator.java` | Field/operator compatibility and numeric formatting checks |
| `service/SchemeCodeAllocator.java` | Sequential `SCH-YYYY-NNN` codes |
| `service/SchemeService.java` | Visibility scoping, create/update, status, rule/document replacement, audit |
| `controller/SchemeController.java` | REST endpoints and role gates |
| `repository/SchemeRepository.java` | Detail fetch graph, catalogue search, code-sequence probe |

### Frontend

| File | Purpose |
|---|---|
| `static/pages/shared/schemes.html` | Scheme catalogue for every authenticated role |
| `static/js/pages/schemes.js` | Filters, detail, create/edit, status, rule editor and document editor |
| `static/js/core/shell.js` | "Schemes" navigation entry |
| `static/css/components.css` | Reuses the existing table, badge, dialog and form system |

---

## 2. Visibility and permission model

| Capability | Beneficiary | DEO | Verifier | Scheme Officer | Disbursement Officer | Report Officer | Administrator |
|---|---|---|---|---|---|---|---|
| Browse active schemes | yes | yes | yes | yes | yes | yes | yes |
| View draft/inactive schemes | — | — | — | yes | — | yes | yes |
| Create/update scheme | — | — | — | yes | — | — | yes |
| Change scheme status | — | — | — | — | — | — | yes |
| Read rules/documents | — | staff | staff | yes | staff | yes | yes |
| Replace rules/documents | — | — | — | yes | — | — | yes |

Beneficiaries and operational staff receive `404` when requesting a non-active
scheme by id, so the existence of draft schemes is not disclosed. The catalogue
list is forced to `ACTIVE` for those roles even when a different status filter
is supplied.

---

## 3. API endpoints

| Method | Path | Roles | Purpose |
|---|---|---|---|
| GET | `/api/schemes` | authenticated | Search/filter/page the catalogue |
| GET | `/api/schemes/active` | authenticated | Active schemes for applicant pickers |
| GET | `/api/schemes/{id}` | authenticated, visibility-scoped | Detail with rules and documents |
| POST | `/api/schemes` | SCHEME_OFFICER, ADMIN | Create a draft scheme |
| PUT | `/api/schemes/{id}` | SCHEME_OFFICER, ADMIN | Update catalogue and benefit fields |
| PATCH | `/api/schemes/{id}/status` | ADMIN | Draft/active/inactive |
| GET | `/api/schemes/{id}/eligibility-rules` | staff | Configured conditions |
| PUT | `/api/schemes/{id}/eligibility-rules` | SCHEME_OFFICER, ADMIN | Replace the rule set |
| GET | `/api/schemes/{id}/required-documents` | staff | Document requirements |
| PUT | `/api/schemes/{id}/required-documents` | SCHEME_OFFICER, ADMIN | Replace the document set |

### Validation and behaviour

- Scheme names are unique, case-insensitively (`409 SCHEME_NAME_TAKEN`).
- A new scheme starts as `DRAFT` with a generated `SCH-YYYY-NNN` code.
- The application closing date cannot be before the opening date
  (`INVALID_APPLICATION_WINDOW`).
- When instalments are enabled at least two are required; when disabled the
  stored maximum is normalised to `1` (`INVALID_INSTALLMENT_CONFIGURATION`).
- Numeric rule fields (`AGE`, `ANNUAL_INCOME`) accept `EQ`, `NEQ`, `GT`, `GTE`,
  `LT`, `LTE`, `BETWEEN`; text fields accept `EQ`, `NEQ`, `IN`.
- `BETWEEN` requires a second numeric value; any other operator rejects one.
- `IN` list values are trimmed and normalised to upper case; gender and category
  equality values are upper-cased for consistent matching.
- A document type may appear only once per scheme
  (`400 DUPLICATE_DOCUMENT_TYPE`).
- Rule and document sets are replaced transactionally as a whole; an empty list
  clears the configuration.
- Create, update, status change and configuration replacement write
  `SCHEME_*` audit rows. Scheme configuration does not create user
  notifications; it is a catalogue change rather than an individual decision.

---

## 4. How to run

```cmd
scripts\dev.cmd
```

Open <http://localhost:8080> and sign in as:

- `officer` / `Officer@2026` — create/edit schemes and configure rules/documents;
- `admin` / `Admin@2026` — everything above plus status control;
- `beneficiary1` / `Beneficiary@2026` — browse active schemes only.

---

## 5. How to test

```cmd
scripts\dev.cmd -q -Dtest=SchemeManagementTest test
```

`SchemeManagementTest` covers:

1. Officer creation with generated code, draft status and audit row.
2. Active-only listing and detail visibility for beneficiaries and DEOs.
3. Full visibility for officers and report officers.
4. Configuration role gates (beneficiary, DEO, verifier, officer vs admin).
5. Duplicate-name, reversed-window and invalid-instalment rejection.
6. Scheme update and rename collision.
7. Rule compatibility, numeric validation and value normalisation.
8. Document duplicate rejection and ordered replacement.
9. Activation making a draft visible to beneficiaries.

Manual checks:

1. As `officer`, open **Schemes**, create a scheme, then add two eligibility
   conditions and two required documents.
2. As `admin`, change it to **Active**, sign in as `beneficiary1` and confirm it
   appears in the catalogue with its conditions and document list.
3. As `beneficiary1`, request `/api/schemes/{id}` for a draft scheme and confirm
   the API returns `404`.
4. As `verifier`, confirm the catalogue is readable but create/edit/status
   actions are absent and rejected by the API.

---

## 6. Known limitations

- Scheme configuration is a full replacement, not per-row editing; this matches
  how a reviewed rule set is submitted and keeps ordering deterministic.
- Application windows are inclusive local dates; there is no per-time-zone
  scheduling or automatic status transition when a window closes.
- Eligibility conditions are stored and validated but not yet evaluated; the
  advisory check is delivered in Phase 8.
- There is no scheme image or external reference link; only text fields are
  modelled.

---

## 7. Next phase

Phase 6 — application workflow: draft creation, submission, role-scoped queues,
verification and review transitions, history timeline and duplicate-claim guard.