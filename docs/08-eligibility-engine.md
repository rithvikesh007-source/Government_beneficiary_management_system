# Phase 8 - Eligibility engine

Status: complete (2026-11-15)

This phase turns the configurable eligibility rows from Phase 5 into an advisory
evaluation engine. Every application now carries a verdict, the time it was
computed, and a per-condition explanation showing the beneficiary value that was
compared with the configured value. Automated results remain advisory; the
official decision is still recorded by a scheme officer.

---

## 1. What was built

### Backend

| File | Purpose |
|---|---|
| `domain/enums/RuleField.java`, `RuleOperator.java` | Existing typed rule vocabulary (age, gender, income, category, state, district, occupation) |
| `service/EligibilityRuleEvaluator.java` | Typed comparison of one rule with the beneficiary record, including case-insensitive text matching and missing-value handling |
| `service/EligibilityService.java` | Evaluates the active rule set, builds the summary and advisory notice, and applies the verdict to the application |
| `dto/eligibility/EligibilityRuleOutcome.java` | One comparison result with expected value, recorded value and rule message |
| `dto/eligibility/EligibilityAssessment.java` | Verdict, timestamp, rule outcomes and the JSON explanation document |
| `exception/EligibilityBlockedException.java` | Non-rollback conflict raised when an INELIGIBLE result blocks submission |
| `service/ApplicationWorkflowService.java` | Evaluation on draft creation, scheme change, submission, resubmission and manual re-check; blocking guard |
| `controller/ApplicationController.java` | `POST /api/applications/{id}/eligibility-check` |
| `config/DemoDataSeeder.java` | Seeds `applications.eligibility-blocking-enabled` without overwriting administrator values |
| `domain/enums/ApplicationAction.java`, `AuditAction.java` | Existing `ELIGIBILITY_CHECKED` actions now produced |

### Frontend

| File | Purpose |
|---|---|
| `static/js/pages/applications.js` | Eligibility panel with verdict, checked time, rule table and re-check button |
| `static/js/pages/schemes.js` | Advisory note under the configured conditions |
| `static/css/components.css` | No new component; existing tables, badges and buttons are reused |

---

## 2. Evaluation rules

| Field | Type | Supported operators | Recorded value |
|---|---|---|---|
| `AGE` | Numeric | `EQ`, `NEQ`, `GT`, `GTE`, `LT`, `LTE`, `BETWEEN` | Whole years on the evaluation date, for example `35 years` |
| `ANNUAL_INCOME` | Numeric | `EQ`, `NEQ`, `GT`, `GTE`, `LT`, `LTE`, `BETWEEN` | Plain decimal, for example `210000.00` |
| `GENDER` | Text | `EQ`, `NEQ`, `IN` | Enum name, for example `FEMALE` |
| `CATEGORY` | Text | `EQ`, `NEQ`, `IN` | Enum name, for example `SC` |
| `STATE` | Text | `EQ`, `NEQ`, `IN` | Beneficiary record value |
| `DISTRICT` | Text | `EQ`, `NEQ`, `IN` | Beneficiary record value |
| `OCCUPATION` | Text | `EQ`, `NEQ`, `IN` | Beneficiary record value |

Comparison rules:

- Text comparison is case-insensitive and trims surrounding whitespace.
- `IN` splits its configured value on commas; `Tamil Nadu,Kerala` means either.
- `BETWEEN` is inclusive of both numeric bounds.
- A text detail that is not recorded (for example a null occupation) never
  satisfies a text rule. The explanation shows `Not recorded` and the rule fails.
- A rule whose configured numeric value cannot be parsed fails with an explicit
  note instead of silently passing.
- Only active rules are evaluated. Inactive rows stay visible in the scheme
  catalogue but do not affect the verdict.
- A scheme with no active rules evaluates as `ELIGIBLE` with the summary
  "No eligibility conditions are configured for this scheme".

The overall verdict is `ELIGIBLE` when every active rule passes and
`INELIGIBLE` when at least one fails. `NOT_EVALUATED` remains the initial value
for records created before this phase.

---

## 3. Persistence and audit

Each evaluation writes three things:

1. `applications.eligibility_result`, `eligibility_checked_at` and
   `eligibility_details`.
2. An `ELIGIBILITY_CHECKED` timeline row explaining whether the check was
   triggered by draft creation, a scheme change, submission, resubmission or a
   manual re-check.
3. An `ELIGIBILITY_CHECKED` audit event with the actor, request metadata and the
   resulting verdict.

The `eligibility_details` document has this shape:

```json
{
  "checkedAt": "2026-11-15T06:40:00Z",
  "result": "INELIGIBLE",
  "summary": "1 of 3 configured conditions is not met by the recorded beneficiary details.",
  "advisoryNotice": "Automated eligibility results are advisory only and are not an official decision.",
  "rulesEvaluated": 3,
  "rulesFailed": 1,
  "rules": [
    {
      "ruleId": 12,
      "field": "ANNUAL_INCOME",
      "fieldLabel": "Annual household income",
      "operator": "LTE",
      "expected": "250000",
      "actual": "640000.00",
      "passed": false,
      "failureMessage": "Annual household income must not exceed INR 2,50,000."
    }
  ]
}
```

Timestamps are ISO-8601 UTC strings.

---

## 4. When evaluation runs

| Trigger | Endpoint | Notes |
|---|---|---|
| Draft created | `POST /api/applications` | The applicant sees the verdict immediately |
| Scheme changed on a draft | `PUT /api/applications/{id}` | The new scheme's rules are applied |
| Submission | `POST /api/applications/{id}/submit` | Re-evaluated before the blocking guard |
| Resubmission after correction | `POST /api/applications/{id}/resubmit` | Re-evaluated before the blocking guard |
| Manual re-check | `POST /api/applications/{id}/eligibility-check` | Available until a decision is recorded |

Manual re-checks are allowed in `DRAFT`, `NEEDS_CORRECTION`, `SUBMITTED`,
`UNDER_VERIFICATION`, `VERIFIED` and `UNDER_REVIEW`. Once the application is
`APPROVED` or in a disbursement or terminal state the endpoint returns
`409 ELIGIBILITY_CHECK_CLOSED`.

---

## 5. Blocking behaviour

`applications.eligibility-blocking-enabled` defaults to `true` and is created on
startup if missing. When it is true and the freshly computed result is
`INELIGIBLE`, submission and resubmission fail with `409 APPLICATION_INELIGIBLE`
and a message that quotes up to three failed conditions.

The blocking exception is explicitly non-rollback, so the verdict that caused the
block is committed. A draft therefore stays in `DRAFT` with an `INELIGIBLE`
result and an `ELIGIBILITY_CHECKED` timeline row, which is what the applicant
needs to see.

Because the check is advisory, an administrator can set the flag to `false`.
Submission is then allowed and the `INELIGIBLE` verdict stays visible for the
verifier and officer. Turning blocking off never hides the result.

---

## 6. Permissions

| Role | Re-check | Notes |
|---|---|---|
| Beneficiary | Yes | Only for their own application |
| Data entry operator | Yes | Only for drafts they created |
| Verifier | Yes | Only applications they can already read (assigned, or unclaimed `SUBMITTED`) |
| Scheme officer | Yes | Only applications they can already read (assigned, or unclaimed `VERIFIED`) |
| Administrator | Yes | Any application in a checkable state |
| Report officer | No | Read-only access to applications |
| Disbursement officer | No | Read-only access to disbursement-stage applications |

A user who cannot read the application receives `403` from the existing access
check before the eligibility guard runs.

---

## 7. User interface

The application workspace gains an **Eligibility check** section between the
scheme summary and the captured record:

- The advisory notice, verdict badge, checked timestamp and summary sentence.
- A table with one row per active condition: field, configured comparison,
  recorded value, and Met / Not met.
- The rule's own explanatory message and any configuration note.
- A **Re-run check** button for users allowed to refresh the verdict.
- An explicit "not evaluated yet" message for historical records.

The scheme catalogue states that automated conditions are advisory and that the
official decision remains manual.

---

## 8. How to run

```powershell
scripts\start-db.cmd
scripts\apply-schema.cmd     # only when resetting the development database
scripts\dev.cmd spring-boot:run
```

Then sign in and create a draft. The demo schemes contain real configured rule
sets, for example:

- Sunrise Rural Livelihood Grant: age 18-60, income up to 2,50,000, state in
  Tamil Nadu or Kerala.
- Green Valley Student Scholarship: age 16-25, income up to 4,00,000, category
  in SC, ST, OBC or EWS.
- Neelgiri Senior Citizen Care Allowance: age at least 60, income up to 2,00,000.
- Sakura Women Entrepreneurship Fund: female applicants, age 21-55, income up to
  5,00,000.

Useful accounts: `beneficiary1` / `Beneficiary@2026`, `deo` / `Deo@2026`,
`verifier` / `Verifier@2026`, `admin` / `Admin@2026`.

---

## 9. How to test

```powershell
# Phase 8 suite only
scripts\dev.cmd -q "-Dtest=EligibilityManagementTest" test

# Full suite
scripts\dev.cmd -q test
```

`EligibilityManagementTest` covers:

1. Draft creation evaluates every active rule and stores an explanation with a
   timeline row and audit row.
2. An ineligible draft explains each failed condition with the recorded value.
3. Submission is blocked while blocking is enabled, and the verdict survives the
   rollback-free conflict.
4. Disabling the setting allows submission without hiding the verdict.
5. A manual re-check refreshes the verdict after the beneficiary record changes.
6. Inactive rules are ignored and a rule-free scheme is advisory eligible.
7. Typed comparisons across every field and operator, including case-insensitive
   text, `IN`, `BETWEEN` and a missing occupation.
8. Re-check permissions (owner, creating DEO, verifier, administrator) and the
   closed-state guard.
9. The creating data entry operator can re-check a draft they entered.

Expected: **9 tests, 0 failures, 0 errors** for this suite.

---

## 10. Known limitations

- The engine evaluates the beneficiary's current record, not the frozen
  submission snapshot. A re-check after the record changes reflects the new
  values; the timeline preserves the fact that the verdict changed.
- Rules are combined with AND only. There is no grouping or OR expression, by
  design, so a scheme's conditions remain a short, auditable list.
- Rule configuration errors are surfaced as failed conditions rather than
  preventing the application from being created.
- `NOT_EVALUATED` records from earlier phases stay unevaluated until someone
  re-checks them.
- Automated results never change the application status; only staff actions do.

---

## 11. Next phase

Phase 9 - disbursement: recording instalments for approved applications,
tracking paid, partially paid and failed payments, and keeping the application
status in step with the recorded benefit rows.
