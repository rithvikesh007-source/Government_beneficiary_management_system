# Phase 10 - Notifications and reports

Status: complete (2026-11-16)

This phase adds the in-app notification centre, a dashboard whose contents are
shaped by the caller's role, and live management reports with filters and CSV
export. Every figure is a database aggregate; nothing on these screens is
hard-coded sample data.

All data remains fictional and is used only for this academic prototype.

---

## 1. What was built

### Backend

| File | Purpose |
|---|---|
| `controller/NotificationController.java` | Paged list, unread count, mark-one-read and mark-all-read |
| `service/NotificationQueryService.java` | Ownership-scoped reads and updates for the signed-in user |
| `dto/notification/NotificationResponse.java` | One notification, including read state and related entity |
| `dto/notification/UnreadCountResponse.java` | Unread badge count plus the configured poll interval |
| `controller/ReportController.java` | Role-shaped `GET /api/reports/dashboard`, register, aggregate and CSV endpoints with method-level role rules |
| `service/ReportService.java` | Role-shaped dashboard, scoped registers, scheme performance, date validation and exports |
| `service/ReportCsvWriter.java` | UTF-8 BOM, RFC 4180 quoting and formula-injection neutralisation |
| `service/BusinessDate.java` | Configurable business calendar used by report dates and workflow checks |
| `dto/report/*` | Dashboard, queue, register and aggregate response records |
| `repository/ApplicationRepository.java` | Filtered report search, queue counts and scheme totals |
| `repository/BeneficiaryRepository.java` | Filtered beneficiary register |
| `repository/BenefitRepository.java` | Filtered disbursement register, status summary and scheme totals |

No schema change was required: the Phase 2 `notifications` table and the
existing report indexes already support these queries.

### Frontend

| File | Purpose |
|---|---|
| `static/pages/shared/reports.html` + `js/pages/reports.js` | Tabbed registers, filters, KPI cards, bar charts, pagination and CSV download |
| `static/pages/shared/notifications.html` + `js/pages/notifications.js` | Notification table, unread filter, mark-read and mark-all-read |
| `static/app.html` + `js/pages/app.js` | Role-shaped dashboard: personal cards, work queues or organisation totals, plus the slide-in notification panel |
| `static/css/components.css` | Tab bar, queue cards, notification panel, charts and empty-state text |
| `static/js/core/shell.js` | Navigation entries for reports and notifications |

The browser only hides actions a role cannot perform. Every rule is re-checked
on the server.

### Tests and documentation

| File | Purpose |
|---|---|
| `src/test/java/com/gsbms/integration/NotificationAndReportTest.java` | 10 integration tests covering notification ownership, dashboard shapes, register scoping and filters, date validation, CSV escaping and export permissions |
| `src/test/java/com/gsbms/integration/PageAccessSecurityTest.java` | Page-level access for the reports and notifications pages |
| `docs/10-notifications-and-reports.md` | This document |

---

## 2. Notifications

Notifications are addressed to exactly one user account. The service derives the
account from the authenticated session; a client never supplies a user id.

| Operation | Endpoint | Behaviour |
|---|---|---|
| List | `GET /api/notifications?unreadOnly=&page=&size=` | Newest first, maximum page size 50 |
| Unread count | `GET /api/notifications/unread-count` | Returns `count` and `pollSeconds` |
| Mark one read | `PATCH /api/notifications/{id}/read` | `404 NOTIFICATION_NOT_FOUND` when the row belongs to another user |
| Mark all read | `PATCH /api/notifications/read-all` | Bulk update of the caller's unread rows |

Notification creation happens inside the business operations that cause an
event, such as submission, verification, decision, disbursement and account
changes. Phase 10 adds the read side and the UI; it does not create synthetic
messages for display.

The overview page polls the unread count every `notifications.poll.interval.seconds`
(30 seconds by default, configurable). The push mechanism is therefore polling,
not WebSockets; that is deliberate for a session-based academic deployment.

---

## 3. Role-shaped dashboard

`GET /api/reports/dashboard` accepts any authenticated account and returns
`scope`, `primaryRole`, `reportDate`, optional `system`, optional `personal`, and
a list of `queues`.

| Caller | `scope` | Payload |
|---|---|---|
| `BENEFICIARY` | `BENEFICIARY` | `personal` only: own application counts, drafts, rejected count, completed amount received, unread notifications |
| `ADMINISTRATOR`, `REPORT_OFFICER` | `STAFF` | `system` totals plus their work queues |
| Other staff roles | `STAFF` | Queue counters only; no organisation-wide totals and no personal block |

Work queues are derived from the same status sets the application workspace
uses:

| Role | Queue cards |
|---|---|
| `VERIFIER` | Unclaimed submissions, cases assigned to me |
| `SCHEME_OFFICER` | Verified claims awaiting review, my review cases |
| `DISBURSEMENT_OFFICER` | Approved awaiting payment, partially disbursed, fully disbursed |
| `DATA_ENTRY_OPERATOR` | Draft and submitted applications, beneficiary records, active schemes |
| `ADMINISTRATOR` | Applications in progress, awaiting citizen correction, pending disbursement |

A beneficiary never receives `system` totals, even when the same account holds
another role: the beneficiary branch returns before organisation figures are
computed.

---

## 4. Report access matrix

| Report | ADMINISTRATOR | REPORT_OFFICER | Other staff | BENEFICIARY |
|---|---|---|---|---|
| Dashboard (`/api/reports/dashboard`) | Own queues + system | Own queues + system | Own queues | Personal only |
| Application register | All rows | All rows | Role-scoped rows | Denied |
| Beneficiary register | Yes | Yes | Denied | Denied |
| Scheme performance | Yes | Yes | Denied | Denied |
| Disbursement register and summary | Yes | Yes | `DISBURSEMENT_OFFICER` only | Denied |
| CSV exports | Yes | Yes | Denied | Denied |

Role scoping for the application register:

| Role | Rows |
|---|---|
| `ADMINISTRATOR`, `REPORT_OFFICER`, `DATA_ENTRY_OPERATOR` | Every application |
| `VERIFIER` | Applications assigned to the verifier, plus unclaimed `SUBMITTED`/`UNDER_VERIFICATION` rows |
| `SCHEME_OFFICER` | Applications assigned to the officer, plus unclaimed `VERIFIED` rows |
| `DISBURSEMENT_OFFICER` | `APPROVED`, `PENDING_DISBURSEMENT` and `PARTIALLY_DISBURSED` rows |

The scope is derived from the caller's roles. A query parameter cannot widen it.

---

## 5. Filters and dates

Registers accept the filters that make sense for their content:

| Report | Filters |
|---|---|
| Applications | Date range, scheme, lifecycle status, eligibility verdict, free text |
| Beneficiaries | Date range, district, category, status, free text |
| Schemes | Date range, scheme status |
| Disbursements | Date range, scheme, payment status |

Application ranges apply to `created_at`; beneficiary ranges apply to
`registered_at`; disbursement ranges apply to `disbursement_date`. Dates are
inclusive days in the configured business calendar.

`app.business-zone` (default `Asia/Kolkata`, override with `APP_BUSINESS_ZONE`)
is the single source of truth for "today". Scheme windows, future-payment checks
and report boundaries therefore agree even when the server runs in UTC.

An inverted range returns `400 INVALID_REPORT_RANGE` before any query runs.

---

## 6. CSV export

Endpoints:

- `GET /api/reports/applications/export.csv`
- `GET /api/reports/beneficiaries/export.csv`
- `GET /api/reports/schemes/export.csv`
- `GET /api/reports/disbursements/export.csv`

The export applies the same filters as the visible register and is limited to
5,000 rows per download. Safeguards:

- UTF-8 byte-order mark so spreadsheet software reads Indian-language text and
  the rupee symbol correctly.
- RFC 4180 quoting: commas, quotes and line breaks cannot shift columns.
- Cells beginning with `=`, `+`, `-` or `@` are prefixed with an apostrophe so a
  spreadsheet does not execute them as formulas.
- `Content-Disposition: attachment` and `X-Content-Type-Options: nosniff`.

Exports are restricted to `ADMINISTRATOR` and `REPORT_OFFICER`, matching the
approved permission matrix in `docs/00-project-plan.md`.

---

## 7. API summary

| Method | Path | Roles |
|---|---|---|
| `GET` | `/api/reports/dashboard` | Any authenticated account |
| `GET` | `/api/notifications` | Any authenticated account, own rows |
| `GET` | `/api/notifications/unread-count` | Any authenticated account |
| `PATCH` | `/api/notifications/{id}/read` | Owner only |
| `PATCH` | `/api/notifications/read-all` | Any authenticated account, own rows |
| `GET` | `/api/reports/dashboard` | `ADMINISTRATOR`, `REPORT_OFFICER` |
| `GET` | `/api/reports/applications` | Staff roles, scoped |
| `GET` | `/api/reports/applications/by-status` | `ADMINISTRATOR`, `REPORT_OFFICER` |
| `GET` | `/api/reports/applications/by-scheme` | `ADMINISTRATOR`, `REPORT_OFFICER` |
| `GET` | `/api/reports/beneficiaries` | `ADMINISTRATOR`, `REPORT_OFFICER` |
| `GET` | `/api/reports/schemes` | `ADMINISTRATOR`, `REPORT_OFFICER` |
| `GET` | `/api/reports/disbursements` | `ADMINISTRATOR`, `REPORT_OFFICER`, `DISBURSEMENT_OFFICER` |
| `GET` | `/api/reports/disbursements/summary` | `ADMINISTRATOR`, `REPORT_OFFICER`, `DISBURSEMENT_OFFICER` |
| `GET` | `/api/reports/*/export.csv` | `ADMINISTRATOR`, `REPORT_OFFICER` |

---

## 8. Error codes

| Code | Status | Meaning |
|---|---|---|
| `INVALID_REPORT_RANGE` | 400 | The start date is after the end date |
| `NOTIFICATION_NOT_FOUND` | 404 | The notification does not belong to the caller |
| `REPORT_FORBIDDEN` | 403 | Service-level guard rejected the caller's role |
| `ACCESS_DENIED` | 403 | Method or web security rejected the caller's role |

---

## 9. Page access

| Page | Access |
|---|---|
| `/pages/shared/reports.html` | Staff roles only; a beneficiary is redirected to the 403 page |
| `/pages/shared/notifications.html` | Any authenticated account |
| `/app.html` | Any authenticated account; the dashboard payload is shaped per role |

---

## 10. Verification

`scripts\dev.cmd test` passes with **107 tests, 0 failures, 0 errors**.

Phase 10 coverage:

- Notifications are listed, filtered, marked read and bulk-marked read only for
  their owner; another user's id returns 404.
- The unread count returns the configured poll interval.
- A beneficiary dashboard contains only self-scoped counts and money received.
- Administrator and report-officer dashboards include organisation totals;
  operational staff receive queue counters without global figures.
- The application register applies status, scheme, eligibility, text and date
  filters.
- Verifier, officer and disbursement scopes return only the expected rows.
- Beneficiary, scheme and disbursement reports reject roles outside their
  matrix.
- Inverted date ranges return `INVALID_REPORT_RANGE` on every register.
- CSV exports start with a BOM, quote commas/quotes, prefix formulas, honour
  filters and reject non-report roles.
- The reports page is closed to beneficiaries while the notifications page is
  open to every signed-in role.

---

## 11. Limitations

- Notifications are delivered by polling; there is no WebSocket or e-mail
  channel.
- Exports are capped at 5,000 rows and generated in memory rather than streamed.
- Report figures are live queries; there is no scheduled snapshot or data
  warehouse table.
- The scheme report lists every scheme, including drafts, for report roles; the
  scheme status filter narrows it.
- No official government reporting format or statutory return is claimed.
