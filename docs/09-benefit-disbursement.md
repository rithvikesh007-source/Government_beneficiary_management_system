# Phase 9 - Benefit disbursement

Status: complete (2026-11-15)

This phase turns an approved application into a tracked disbursement record.
A disbursement officer records one or more instalments against the scheme's
configured fixed entitlement, tracks each payment through `PENDING`, `PARTIAL`,
`COMPLETED` and `FAILED`, and the application status follows the money that has
actually been paid. Every write keeps the application timeline, the audit log
and the beneficiary notification in step.

Disbursement in this academic prototype is an **administrative record**. No
payment gateway, bank transfer or official government payment is performed.

---

## 1. What was built

### Backend

| File | Purpose |
|---|---|
| `service/DisbursementService.java` | Role/state/entitlement/instalment/amount/date guards, next instalment allocation under a row lock, status recomputation, history, audit and notification writes |
| `controller/BenefitController.java` | `GET`/`POST /api/applications/{id}/benefits`, `PATCH /api/benefits/{id}` |
| `dto/disbursement/RecordDisbursementRequest.java` | New instalment request: type, amount, date, payment status, reference, remarks |
| `dto/disbursement/UpdateDisbursementRequest.java` | Partial correction request; `null` leaves a field unchanged |
| `dto/disbursement/DisbursementResponse.java` | One recorded instalment |
| `dto/disbursement/DisbursementSummaryResponse.java` | Aggregate totals, limits, next instalment, action hint and the instalment list |
| `dto/application/CloseApplicationRequest.java` | Optional closure reason |
| `dto/application/ApplicationDetailResponse.java` | New `disbursement` field, populated only for roles allowed to see it |
| `service/ApplicationWorkflowService.java` | Embeds the disbursement summary in the detail response and adds administrator `close()` |
| `controller/ApplicationController.java` | `POST /api/applications/{id}/close` for administrators |
| `repository/ApplicationRepository.java` | `findForUpdateById` with `PESSIMISTIC_WRITE` to serialise instalment allocation |
| `repository/BenefitRepository.java` | Instalment listing fetches the recording officer |

No database migration was required: the Phase 2 `benefits` table already has
the unique `(application_id, installment_no)` key, the amount check, the payment
status indexes and the `recorded_by` reference.

### Frontend

| File | Purpose |
|---|---|
| `static/pages/shared/applications.html` | Disbursement dialog: benefit type, payment status, amount, date, reference and remarks |
| `static/js/pages/applications.js` | Disbursement panel and totals, instalment table, record/update dialog logic, close action, payment badges and role gating |

The UI only hides actions a role cannot perform. Every rule is re-checked on the
server.

### Tests and documentation

| File | Purpose |
|---|---|
| `src/test/java/com/gsbms/integration/DisbursementManagementTest.java` | 13 integration tests covering recording, totals, limits, dates, corrections, permissions, lifecycle guards, read scoping, closure and an end-to-end approval-to-payment flow |
| `docs/09-benefit-disbursement.md` | This document |

---

## 2. Configuration assumptions

The approved design fixes the entitlement per scheme (Decision D8). This phase
does not invent a separate sanction amount.

| Item | Source | Rule |
|---|---|---|
| Entitlement | `schemes.default_benefit_amount` | Must be greater than zero; otherwise `409 SCHEME_ENTITLEMENT_NOT_CONFIGURED` |
| Instalments allowed | `schemes.allows_installments` | Single payment when false |
| Instalment limit | `schemes.max_installments` | `max(value, 1)` when instalments are allowed, otherwise `1` |
| Default benefit type | `schemes.benefit_type` | Used when the officer does not choose a type |
| Recorded by | signed-in `DISBURSEMENT_OFFICER` | Stored on the row; shown in the panel |

Schemes whose entitlement is null or zero still display in the application, but
no disbursement can be recorded until an authorised scheme manager configures
the amount.

---

## 3. Recording rules

A new record is accepted only when **all** of the following hold:

1. The caller holds `DISBURSEMENT_OFFICER`.
2. The application is `APPROVED`, `PENDING_DISBURSEMENT` or
   `PARTIALLY_DISBURSED`. `APPROVED` is retained for historical seed rows;
   normal approval moves straight to `PENDING_DISBURSEMENT`.
3. The scheme entitlement is configured and positive.
4. The scheme's instalment count has not been reached.
5. The amount is greater than zero and has at most two decimal places.
6. The amount plus every non-failed instalment does not exceed the entitlement.
7. A payment status and a disbursement date are supplied.
8. A `COMPLETED` or `PARTIAL` payment is not dated in the future.

The instalment number is never accepted from the client. It is
`max(existing instalment_no) + 1`, allocated while the application row is locked
with `PESSIMISTIC_WRITE`. The unique database key is the final guard if two
officers still race; that case returns `409 DUPLICATE_INSTALLMENT`.

`FAILED` rows do not count toward the scheduled amount, so the money can be
scheduled again. They do keep their instalment slot; the correct workflow is to
update the failed row rather than add a duplicate instalment.

### Payment status meaning

| Status | Meaning | Counts as scheduled | Counts as paid |
|---|---|---|---|
| `PENDING` | Recorded, awaiting payment | Yes | No |
| `PARTIAL` | Part of the instalment received | Yes | No |
| `COMPLETED` | Payment received in full | Yes | Yes |
| `FAILED` | Payment did not complete | No | No |

### Application status recomputation

After every record or correction the service recalculates the status from the
persisted rows:

| Condition | Resulting application status |
|---|---|
| Cumulative `COMPLETED` >= entitlement | `DISBURSED` |
| Scheme allows instalments and any `COMPLETED` or `PARTIAL` amount exists | `PARTIALLY_DISBURSED` |
| Otherwise | `PENDING_DISBURSEMENT` |

A single-payment scheme with a `PARTIAL` record therefore stays
`PENDING_DISBURSEMENT` until the existing row is corrected to `COMPLETED`. A
correction can also reopen a `DISBURSED` application when a payment was recorded
in error.

---

## 4. Correcting a record

`PATCH /api/benefits/{id}` accepts any subset of the fields. A `null` field
leaves the stored value untouched; an empty reference or remarks value clears
that field.

The same amount, status and date checks apply. In addition:

- The application must not be `CLOSED`.
- The application must be `APPROVED`, `PENDING_DISBURSEMENT`,
  `PARTIALLY_DISBURSED` or `DISBURSED`.
- At least one value must actually change (`400 NO_CHANGES`).
- The corrected total of all non-failed instalments must stay within the
  entitlement.

Each successful correction writes `DISBURSEMENT_UPDATED` to the timeline and
audit log, and notifies the beneficiary.

---

## 5. Permissions and visibility

Server-side checks are authoritative; the frontend only reflects them.

| Action | Allowed roles |
|---|---|
| Record an instalment | `DISBURSEMENT_OFFICER` |
| Correct an instalment | `DISBURSEMENT_OFFICER` |
| List an application's instalments | `ADMINISTRATOR`, `REPORT_OFFICER`, the beneficiary owner, `DISBURSEMENT_OFFICER` (for approved/later states), the assigned `SCHEME_OFFICER` |
| See the disbursement panel in application detail | Same as listing |
| Close a finished application | `ADMINISTRATOR` |

`DATA_ENTRY_OPERATOR` and `VERIFIER` can read the application but receive no
disbursement panel. `DISBURSEMENT_OFFICER` cannot see unapproved work
(`DRAFT` to `UNDER_REVIEW`). A scheme officer only sees disbursements for
applications assigned to them.

### Administrative closure

Only a `DISBURSED` application or an already terminal application (`REJECTED`,
`WITHDRAWN`, `CANCELLED`) can be closed. Active work must be cancelled with a
reason instead. A closed application keeps its disbursement history readable but
rejects new records and corrections.

---

## 6. API

### List instalments

```
GET /api/applications/{applicationId}/benefits
```

Returns the instalments ordered by instalment number:

```json
[
  {
    "id": 14,
    "applicationId": 27,
    "applicationNo": "APP-2026-000027",
    "installmentNo": 1,
    "benefitType": "CASH",
    "amount": 2500.00,
    "disbursementDate": "2026-11-14",
    "paymentStatus": "COMPLETED",
    "paymentReference": "UPI-1001",
    "remarks": "First instalment",
    "recordedById": 97,
    "recordedByName": "Disbursement Officer",
    "recordedAt": "2026-11-15T02:15:22Z",
    "updatedAt": "2026-11-15T02:15:22Z"
  }
]
```

### Record an instalment

```
POST /api/applications/{applicationId}/benefits
```

```json
{
  "benefitType": "CASH",
  "amount": 2500.00,
  "disbursementDate": "2026-11-14",
  "paymentStatus": "COMPLETED",
  "paymentReference": "UPI-1001",
  "remarks": "First instalment"
}
```

`benefitType`, `paymentReference` and `remarks` are optional. Returns `201` with
the created instalment.

### Correct an instalment

```
PATCH /api/benefits/{benefitId}
```

```json
{
  "paymentStatus": "COMPLETED",
  "disbursementDate": "2026-11-14",
  "remarks": "Cheque cleared"
}
```

Returns `200` with the updated instalment.

### Application detail summary

`GET /api/applications/{id}` includes a `disbursement` object for permitted
roles:

```json
{
  "applicationId": 27,
  "entitlementConfigured": true,
  "entitlementAmount": 10000.00,
  "scheduledAmount": 2500.00,
  "completedAmount": 2500.00,
  "partialAmount": 0,
  "pendingAmount": 0,
  "failedAmount": 0,
  "remainingAmount": 7500.00,
  "remainingSchedulableAmount": 7500.00,
  "allowsInstallments": true,
  "maxInstallments": 4,
  "installmentCount": 1,
  "nextInstallmentNo": 2,
  "canRecord": true,
  "fullyDisbursed": false,
  "advisoryNote": "Disbursements are administrative records ...",
  "records": []
}
```

`canRecord` is a convenience hint. The service repeats every check when the
request arrives.

### Error codes

| HTTP | Code | Meaning |
|---|---|---|
| 400 | `VALIDATION_FAILED` | Missing/invalid field, non-positive amount, more than two decimals |
| 400 | `FUTURE_PAYMENT_DATE` | `COMPLETED` or `PARTIAL` dated after today |
| 400 | `DISBURSEMENT_DATE_REQUIRED` | No date supplied |
| 400 | `NO_CHANGES` | Correction did not alter any value |
| 403 | `ACCESS_DENIED` | Role lacks the endpoint permission |
| 403 | `DISBURSEMENT_FORBIDDEN` | Caller may not view this history |
| 409 | `INVALID_STATE_TRANSITION` | Application is not in a state that accepts the action |
| 409 | `SCHEME_ENTITLEMENT_NOT_CONFIGURED` | Scheme amount is null or zero |
| 409 | `INSTALLMENT_LIMIT_REACHED` | Scheme instalment count is exhausted |
| 409 | `DISBURSEMENT_EXCEEDS_ENTITLEMENT` | Scheduled total would exceed the entitlement |
| 409 | `DUPLICATE_INSTALLMENT` | Concurrent allocation hit the unique key |
| 409 | `APPLICATION_CLOSED` | Correction attempted on a closed application |
| 409 | `APPLICATION_ALREADY_CLOSED` | Closure attempted twice |

---

## 7. Trail and notifications

Every successful write, in the same transaction as the instalment:

| Record | Content |
|---|---|
| `application_history` | `DISBURSEMENT_RECORDED` or `DISBURSEMENT_UPDATED`, previous/next status, instalment summary, actor and role |
| `audit_events` | Action, `Benefit` entity id, application number, instalment number, status, amount and reference |
| `notifications` | `DISBURSEMENT_RECORDED` to the beneficiary's linked account |

Closing an application writes `ApplicationAction.CLOSED`, audit action
`APPLICATION_CLOSED`, and a `SYSTEM` notification to the beneficiary.

---

## 8. Frontend behaviour

The application workspace shows a **Benefit disbursement** panel when the role
may read it:

- Entitlement, completed, partial, pending, scheduled and remaining amounts.
- Instalment count against the limit, or "Single payment".
- A warning when the scheme has no configured entitlement.
- An instalment table with type, amount, date, payment status, reference,
  recording officer and remarks.
- **Record instalment** for disbursement officers when `canRecord` is true.
- **Update** on each instalment for disbursement officers while the application
  is not closed.
- **Close application** for administrators on fully disbursed or terminal
  applications.
- Payment badges use the existing components: completed `success`, partial
  `info`, pending `warning`, failed `danger`.

The record dialog pre-fills the scheme's benefit type and the remaining
schedulable amount. The update dialog pre-fills the stored values. Client-side
checks mirror the future-date and amount rules for quick feedback; the server
still owns the decision.

---

## 9. Verification

`DisbursementManagementTest` covers:

| Scenario | Result |
|---|---|
| Instalments accumulate to `PARTIALLY_DISBURSED`, then `DISBURSED` at the entitlement | Pass |
| Sequential instalment numbers and ordered history | Pass |
| Single-payment scheme completes and rejects further records | Pass |
| Instalment limit rejects an extra record while a payment is still pending | Pass |
| Amount cap returns the remaining schedulable amount | Pass |
| `PENDING`/`PARTIAL` do not count as paid; correction to `COMPLETED` does | Pass |
| Future dates rejected only for `COMPLETED`/`PARTIAL` | Pass |
| Zero, over-precision, missing status and missing date rejected | Pass |
| Correction recalculation, `NO_CHANGES`, over-entitlement correction, type/amount change | Pass |
| Null and zero entitlement blocked with a clear error and panel warning | Pass |
| Only `DISBURSEMENT_OFFICER` records/corrects; every other role gets 403 | Pass |
| Unapproved, rejected, withdrawn, cancelled, closed and already-disbursed states get 409 | Pass |
| Historical `APPROVED` rows are accepted | Pass |
| Read scoping for owner, other beneficiary, admin, reports, DEO, verifier, assigned/officer | Pass |
| Closed claims stay readable but reject writes | Pass |
| Administrator closure rules, double closure, terminal closure and freeze | Pass |
| Full flow: draft -> submit -> verify -> approve -> payment queue -> disbursed | Pass |

Run the Phase 9 suite:

```powershell
.\scripts\dev.cmd -Dtest=DisbursementManagementTest test
```

Run the whole suite:

```powershell
.\scripts\dev.cmd test
```

Latest result: **94 tests, 0 failures, 0 errors** (13 in
`DisbursementManagementTest`).

---

## 10. Known limitations

- No payment gateway, bank integration or automatic reconciliation; statuses are
  entered by the disbursement officer.
- Entitlement is always the scheme's fixed amount. A per-application sanctioned
  amount is outside the approved schema (Decision D8).
- There is no global `GET /api/benefits` search endpoint yet; cross-application
  reporting belongs to Phase 10.
- Automatic closure after a configured number of days is not implemented;
  closure is an explicit administrator action.
- A failed instalment keeps its slot. The officer should correct that row rather
  than create a new one.
- The UI does not yet paginate instalments; schemes in this prototype have a
  small configured maximum.

---

## 11. Next phase

Phase 10 - notifications and reports: the notification centre, role-shaped
dashboards, application/scheme/beneficiary/disbursement reports, filters and CSV
export backed by live database aggregates.
