# GSBMS demo accounts

All accounts and people below are **fictional**. They are created automatically by
`DemoDataSeeder` when the `dev` profile starts against a database with no user
accounts (`app.seed-demo-data=true`).

Last verified: Phase 11 (2026-11-16). Passwords are case-sensitive.

## Copy-paste list

```text
admin          / Admin@2026          Administrator
officer        / Officer@2026        Scheme Officer
verifier       / Verifier@2026       Verifier
disbursement   / Disburse@2026       Disbursement Officer
reports        / Reports@2026        Report Officer
deo            / Deo@2026            Data Entry Operator
beneficiary1   / Beneficiary@2026    Beneficiary (Ananya Krishnan)
beneficiary2   / Beneficiary@2026    Beneficiary (Vikram Desai)
```

## Sign-in table

| Username | Password | Role | Fictional person |
|---|---|---|---|
| `admin` | `Admin@2026` | Administrator | Aarav Menon |
| `officer` | `Officer@2026` | Scheme Officer | Priya Raghavan |
| `verifier` | `Verifier@2026` | Verifier | Karthik Subramanian |
| `disbursement` | `Disburse@2026` | Disbursement Officer | Meera Iyer |
| `reports` | `Reports@2026` | Report Officer | Rahul Nair |
| `deo` | `Deo@2026` | Data Entry Operator | Sneha Pillai |
| `beneficiary1` | `Beneficiary@2026` | Beneficiary | Ananya Krishnan |
| `beneficiary2` | `Beneficiary@2026` | Beneficiary | Vikram Desai |

## What each account can open

| Account | Sidebar pages and powers |
|---|---|
| `admin` | Overview, Applications, Schemes, Beneficiaries, User management, Reports, Notifications. Creates users, changes roles, resets passwords, assigns verifier/officer, cancels and closes applications. |
| `officer` | Overview, Applications, Schemes, Reports, Notifications. Creates/edits schemes and rule/document sets. Claims the review queue and approves, rejects or requests correction. Cannot verify documents. |
| `verifier` | Overview, Applications, Schemes, Reports, Notifications. Claims submitted applications, verifies or rejects documents, completes verification or requests correction. Cannot decide or disburse. |
| `disbursement` | Overview, Applications, Schemes, Reports, Notifications. Records and corrects instalments on approved claims. Cannot approve or verify. |
| `reports` | Overview, Applications, Schemes, Beneficiaries, Reports, Notifications. Read-only registers, charts and CSV exports. No write actions. |
| `deo` | Overview, Applications, Schemes, Beneficiaries, Reports, Notifications. Registers citizens, edits their records, creates and submits drafts, uploads documents. Cannot verify, decide or disburse. |
| `beneficiary1` | Overview, Applications, Schemes, My profile, Notifications. Own applications only (Ananya: `APP-2026-000001` disbursed, `APP-2026-000011` closed). Can apply for active schemes. |
| `beneficiary2` | Overview, Applications, Schemes, My profile, Notifications. Own applications only (Vikram: `APP-2026-000002` submitted, `APP-2026-000012` withdrawn). |

## Seeded queues for a quick walkthrough

| Application | Citizen | Scheme | State | Try this as |
|---|---|---|---|---|
| `APP-2026-000002` | Vikram | Sunrise Rural Livelihood Grant | `SUBMITTED` | `verifier` — claim, review documents, complete verification |
| `APP-2026-000003` | Lakshmi | Neelgiri Senior Citizen Care Allowance | `UNDER_VERIFICATION` | `verifier` — completion blocked while the income certificate is unverified |
| `APP-2026-000005` | Fatima | Sakura Women Entrepreneurship Fund | `VERIFIED` | `officer` — claim review, then approve |
| `APP-2026-000006` | Arjun | Harbour Skills Equipment Support | `UNDER_REVIEW` | `officer` — reject without remarks to see the validation guard |
| `APP-2026-000007` | Divya | Green Valley Student Scholarship | `APPROVED` | `disbursement` — record an instalment |
| `APP-2026-000010` | Irfan | Sunrise Rural Livelihood Grant | `PENDING_DISBURSEMENT` | `disbursement` — record an instalment |
| `APP-2026-000013` | Fatima | Sunrise Rural Livelihood Grant | `PARTIALLY_DISBURSED` | `disbursement` — correct the pending second instalment to `COMPLETED` |
| `APP-2026-000009` | Priyanka | Sakura Women Entrepreneurship Fund | `DRAFT` | `deo` — upload documents and submit |
| `APP-2026-000001` | Ananya | Sunrise Rural Livelihood Grant | `DISBURSED` | `beneficiary1` — timeline and benefit history |
| `APP-2026-000011` | Ananya | Harbour Skills Equipment Support | `CLOSED` | `beneficiary1` — read-only closed claim |

## Notes

- Five failed sign-ins lock the account temporarily (15 minutes). Passwords are
  case-sensitive.
- Seed data is skipped if the database already contains any user account. To get
  a clean seed, run `scripts\apply-schema.cmd` and restart the app.
- Administrators can create additional staff accounts from **User management**;
  citizens can self-register while `auth.self-registration-enabled` is `true`.
- These credentials are for the local development database only. Never reuse
  them outside this prototype.
