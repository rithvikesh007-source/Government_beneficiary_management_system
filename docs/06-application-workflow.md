# Phase 6 — Application workflow

Status: complete (2026-11-14)

This phase delivers the controlled application lifecycle: draft creation on
behalf of a citizen, submission guards, role-scoped work queues, verifier and
officer claims, verification, correction cycles, officer decisions, administrator
assignment and cancellation, with a complete append-only timeline, audit rows and
notifications.

---

## 1. What was built

### Backend

| File | Purpose |
|---|---|
| `dto/application/CreateApplicationRequest.java`, `UpdateApplicationRequest.java` | Draft creation and scheme change |
| `dto/application/WithdrawApplicationRequest.java`, `CancelApplicationRequest.java` | Applicant withdrawal and administrator cancellation |
| `dto/application/AssignStaffRequest.java` | Verifier/officer assignment |
| `dto/application/VerificationRequest.java`, `DecisionRequest.java` | Verification outcome and review decision |
| `dto/application/ApplicationSummaryResponse.java` | Queue row contract |
| `dto/application/ApplicationDetailResponse.java` | Full record, snapshot, staff references and timeline |
| `dto/application/ApplicationHistoryResponse.java` | One timeline entry |
| `dto/application/ApplicationBeneficiaryResponse.java`, `ApplicationSchemeResponse.java` | Embedded citizen and scheme contracts |
| `domain/enums/VerificationOutcome.java` | `COMPLETE`, `REQUEST_CORRECTION` |
| `domain/enums/ReviewDecision.java` | `APPROVE`, `REJECT`, `REQUEST_CORRECTION` |
| `service/ApplicationCodeAllocator.java` | Sequential `APP-YYYY-NNNNNN` application numbers |
| `service/ApplicationWorkflowService.java` | Lifecycle rules, role scoping, ownership and assignment guards, history, notifications and audit |
| `controller/ApplicationController.java` | Action endpoints and role gates |
| `repository/ApplicationRepository.java` | Role-scoped search queries, duplicate probe and workflow fetch graph |
| `repository/ApplicationHistoryRepository.java` | Ordered timeline and DEO draft-ownership lookup |

### Frontend

| File | Purpose |
|---|---|
| `static/pages/shared/applications.html` | Role-aware application workspace for every authenticated role |
| `static/js/pages/applications.js` | Queue, detail, timeline, draft form, verification, decision, withdrawal, cancellation and assignment dialogs |
| `static/js/core/shell.js` | "Applications" navigation entry |
| `static/css/components.css` | Timeline presentation added to the existing component system |

---

## 2. Lifecycle and transitions

```
DRAFT ──submit──▶ SUBMITTED ──claim──▶ UNDER_VERIFICATION
   ▲                                        │
   │                              verify    ├──▶ VERIFIED ──claim──▶ UNDER_REVIEW
   │                                        │                          │
   │                         request correction                        ├── approve ──▶ APPROVED ──▶ PENDING_DISBURSEMENT
   │                                        ▼                          ├── reject  ──▶ REJECTED (terminal)
   └────────── resubmit ◀── NEEDS_CORRECTION ◀──────────────────────────┘
                                      │
                                      └── applicant may withdraw ──▶ WITHDRAWN (terminal)
```

| Action | From | To | Who |
|---|---|---|---|
| Create draft | — | `DRAFT` | Beneficiary (own record) or DEO (on behalf) |
| Update draft | `DRAFT` | `DRAFT` | Beneficiary owner or the DEO who created the draft |
| Submit | `DRAFT` | `SUBMITTED` | Beneficiary owner or the creating DEO |
| Withdraw | `DRAFT`, `NEEDS_CORRECTION` | `WITHDRAWN` | Beneficiary owner only |
| Claim verification | `SUBMITTED`, `UNDER_VERIFICATION` (unassigned) | `UNDER_VERIFICATION` | Verifier |
| Verify | `UNDER_VERIFICATION` | `VERIFIED` | Assigned verifier |
| Request correction | `UNDER_VERIFICATION`, `UNDER_REVIEW` | `NEEDS_CORRECTION` | Assigned verifier or officer |
| Resubmit | `NEEDS_CORRECTION` | `UNDER_VERIFICATION` | Beneficiary owner or creating DEO |
| Claim review | `VERIFIED`, `UNDER_REVIEW` (unassigned) | `UNDER_REVIEW` | Scheme officer |
| Approve | `UNDER_REVIEW` | `APPROVED` → `PENDING_DISBURSEMENT` | Assigned officer |
| Reject | `UNDER_REVIEW` | `REJECTED` | Assigned officer |
| Assign verifier | `SUBMITTED`, `UNDER_VERIFICATION` | unchanged / `UNDER_VERIFICATION` | Administrator |
| Assign officer | `VERIFIED`, `UNDER_REVIEW` | unchanged / `UNDER_REVIEW` | Administrator |
| Cancel | any non-terminal | `CANCELLED` | Administrator, with a reason |

Any action outside this table returns `409 INVALID_STATE_TRANSITION`. Terminal
states (`REJECTED`, `WITHDRAWN`, `CANCELLED`, `CLOSED`) release the one-live-
application guard so the citizen may apply to the same scheme again.

---

## 3. Visibility and queue scoping

| Role | Visible applications |
|---|---|
| Beneficiary | Own applications only |
| Data Entry Operator | All applications |
| Verifier | Assigned applications plus unclaimed `SUBMITTED` rows |
| Scheme Officer | Assigned applications plus unclaimed `VERIFIED` rows |
| Disbursement Officer | `APPROVED`, `PENDING_DISBURSEMENT`, `PARTIALLY_DISBURSED`, `DISBURSED`, `CLOSED` |
| Report Officer | All applications |
| Administrator | All applications |

Detail reads apply the same rules: a verifier or officer may read an assigned
record or the next unclaimed record in their stage; a beneficiary may read only
their own record; a disbursement officer may read only disbursement-stage
records. Any other request returns `403 APPLICATION_FORBIDDEN`.

The UI shows only actions that the current role, state, ownership and assignment
permit. The backend re-checks every action; the UI is not the security boundary.

---

## 4. API endpoints

| Method | Path | Roles | Purpose |
|---|---|---|---|
| GET | `/api/applications` | authenticated | Role-scoped search, status filter and paging |
| GET | `/api/applications/{id}` | authenticated, read-scoped | Full application, snapshot and timeline |
| GET | `/api/applications/{id}/history` | authenticated, read-scoped | Append-only timeline |
| POST | `/api/applications` | BENEFICIARY, DEO | Create a draft |
| PUT | `/api/applications/{id}` | BENEFICIARY, DEO | Change the draft scheme |
| POST | `/api/applications/{id}/submit` | BENEFICIARY, DEO | Submit a draft |
| POST | `/api/applications/{id}/resubmit` | BENEFICIARY, DEO | Resubmit after correction |
| POST | `/api/applications/{id}/withdraw` | BENEFICIARY | Withdraw a draft or a claim awaiting correction (only `DRAFT`, `NEEDS_CORRECTION`) |
| POST | `/api/applications/{id}/cancel` | ADMINISTRATOR | Cancel with a mandatory reason |
| POST | `/api/applications/{id}/claim-verification` | VERIFIER | Self-claim from the verification queue |
| POST | `/api/applications/{id}/assign-verifier` | ADMINISTRATOR | Assign or reassign a verifier |
| POST | `/api/applications/{id}/verification` | VERIFIER | Complete verification or request correction |
| POST | `/api/applications/{id}/claim-review` | SCHEME_OFFICER | Self-claim from the review queue |
| POST | `/api/applications/{id}/assign-officer` | ADMINISTRATOR | Assign or reassign an officer |
| POST | `/api/applications/{id}/decision` | SCHEME_OFFICER | Approve, reject or request correction |

### Submission guards

1. The beneficiary record must be `ACTIVE` (`409 BENEFICIARY_INACTIVE`).
2. The scheme must be `ACTIVE` and inside its application window
   (`409 SCHEME_NOT_ACCEPTING`).
3. Every mandatory document type must have a current uploaded document
   (`409 MANDATORY_DOCUMENTS_MISSING`). Document verification is not required at
   submission; it is required before verification and approval can complete.
4. When `applications.eligibility-blocking-enabled` is `true` (default) and the
   advisory result is `INELIGIBLE`, submission is blocked
   (`409 APPLICATION_INELIGIBLE`). The setting is read from `system_settings`, so
   an administrator can change the policy without a code change. Rule evaluation
   itself arrives in Phase 8.

### Other guards

- A second live application for the same beneficiary and scheme returns
  `409 DUPLICATE_APPLICATION`; the database unique guard remains the final
  defence against concurrent requests.
- Only the DEO who created a draft may edit or submit it; another DEO receives
  `403`.
- Withdrawal is restricted to the beneficiary owner. Administrators use
  cancellation instead, with a recorded reason.
- A correction request and a rejection require remarks of at least 10
  characters (`400 REMARKS_REQUIRED`); cancellation requires a reason of at
  least 10 characters.
- Assignment validates the target account's role and `ACTIVE` status
  (`400 INVALID_ASSIGNEE`).
- Verification and approval re-check that every mandatory document has been
  verified by a verifier (`409 MANDATORY_DOCUMENTS_NOT_VERIFIED`). Until Phase 7
  supplies real document decisions, seeded documents already carry verified
  state; the complete document workflow is delivered in the next phase.

### Notifications and audit

Submission, verification, correction requests, resubmission, approval and
rejection notify the linked beneficiary account. Administrator cancellation
notifies the beneficiary. Every action writes an `ApplicationHistory` row and a
typed `AuditAction` row: creation, update, submission, claim, verification,
correction request/resubmission, approval, rejection, withdrawal and
cancellation.

---

## 5. How to run

```cmd
scripts\dev.cmd spring-boot:run
```

Open <http://localhost:8080> and sign in with:

- `beneficiary1` / `Beneficiary@2026` — create, edit, submit and withdraw drafts;
- `deo` / `Deo@2026` — create drafts for a selected citizen;
- `verifier` / `Verifier@2026` — claim submitted applications and verify;
- `officer` / `Officer@2026` — claim verified applications and decide;
- `admin` / `Admin@2026` — inspect everything, assign staff and cancel;
- `disbursement` / `Disburse@2026` — read the approved disbursement queue;
- `reports` / `Reports@2026` — read all applications.

Demo data is seeded automatically when the database has no users. Some seeded
applications start at each of the fourteen states, so every queue has content.

---

## 6. How to test

```cmd
scripts\dev.cmd -q -Dtest=ApplicationWorkflowTest test
```

`ApplicationWorkflowTest` (10 tests, H2 MySQL mode) covers:

1. Beneficiary creates and submits; the timeline records `CREATED` then
   `SUBMITTED`; audit and notification rows exist.
2. Beneficiary cannot create for another citizen or read another citizen's
   application (IDOR).
3. A second live application is blocked; withdrawal frees the pair for a new
   draft.
4. DEO creation on behalf, creator-only draft editing/submission, and the
   citizen's read access.
5. Inactive beneficiary, closed scheme, missing mandatory documents and advisory
   ineligibility all block submission; an inactive scheme cannot be chosen.
6. Verifier/officer claim, separation of duties, approval queuing
   `PENDING_DISBURSEMENT`, timeline entries and approval notification.
7. The full correction cycle through both verification and review, then
   rejection; a terminal rejection allows a fresh application.
8. Invalid state transitions return `409`; terminal applications cannot be
   cancelled.
9. Administrator assignment role validation, claimant conflict, cancellation
   reason validation, audit coverage.
10. Work-queue scoping for verifier, second verifier, officer, disbursement,
    report officer, DEO, beneficiary and administrator.

Manual checks:

1. Sign in as `beneficiary1`, open **Applications**, create a draft, submit it.
2. Sign in as `verifier`, claim the submitted application and complete
   verification.
3. Sign in as `officer`, claim the verified application and approve it.
4. Sign in as `admin`, open the record and confirm the timeline, assignment and
   audit-backed state history. Cancel another application and confirm the
   mandatory reason.
5. Confirm the dispatcher (`disbursement`) sees the approved application and no
   earlier states.

The full suite is run with:

```cmd
scripts\dev.cmd test
```

---

## 7. Known limitations

- Document upload and per-document verification decisions are delivered in
  Phase 7; submission only checks that a current mandatory document exists.
- Eligibility rules are not evaluated yet; Phase 8 supplies the advisory engine
  and the eligibility-check endpoint. The submission guard already honours a
  stored `INELIGIBLE` result.
- Disbursement actions, notification centre and operational reports are later
  phases. The disbursement officer currently has a read-only approved queue.
- Application cancellation is available to administrators only; there is no
  automatic closure when a scheme window ends.
- The UI polls on navigation and after each action; there is no live push.

---

## 8. Next phase

Phase 7 — document management: validated uploads, private storage, SHA-256
integrity, versioning, authorised download, per-document verifier decisions and
the documents panel inside the application detail dialog.
