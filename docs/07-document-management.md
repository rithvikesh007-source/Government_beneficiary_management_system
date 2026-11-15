# Phase 7 - Document management

Status: complete (2026-11-15)

This phase delivers private, validated document uploads for applications,
immutable version history, SHA-256 integrity checks, authorised downloads and
per-document verifier decisions. Files never live under the static web root and
are never exposed through a public URL.

---

## 1. What was built

### Backend

| File | Purpose |
|---|---|
| `domain/enums/DocumentDecision.java` | `VERIFY`, `REJECT` decision set for one document version |
| `dto/document/DocumentResponse.java` | One version: type, label, mandatory flag, file metadata, status, uploader and reviewer |
| `dto/document/DocumentDecisionRequest.java` | Review request with validation (remarks up to 1000 characters) |
| `dto/document/DocumentFile.java` | Authorised download payload (resource, filename, content type, size) |
| `service/DocumentStorageService.java` | Private storage, path containment, extension/content-type/magic-byte/size validation, SHA-256 digest, integrity check and orphan cleanup |
| `service/ApplicationWorkflowService.java` | Document listing, upload, version supersession, review decisions and downloads with role scoping |
| `controller/ApplicationController.java` | Document list, multipart upload, download and review endpoints |
| `dto/application/ApplicationSchemeResponse.java` | Now carries the scheme's `requiredDocuments` |
| `dto/application/ApplicationDetailResponse.java` | Now carries the application's `documents` |
| `domain/enums/AuditAction.java` | New `DOCUMENT_DOWNLOADED` action (upload/verify/reject already existed) |

### Frontend

| File | Purpose |
|---|---|
| `static/pages/shared/applications.html` | Upload and review dialogs added to the application workspace |
| `static/js/pages/applications.js` | Documents panel, required-document checklist, version table, upload/replace, download links and verifier decisions |
| `static/css/components.css` | No new component required; existing tables, badges and dialogs are reused |

---

## 2. Storage design

- The upload root is `app.upload-dir` (default `./storage/uploads`), resolved to
  an absolute normalised path at startup outside the classpath and web root.
- Each file is written to
  `applications/<applicationId>/<uuid>.<extension>`. The original filename is
  never part of the path.
- `stored_filename` is the random UUID (36 characters) and is unique in the
  database.
- Metadata (`original_filename`, `content_type`, `size_bytes`, `sha256`,
  `status`, `is_current`, `version_no`) is stored on the `documents` row.
- The digest is recomputed before every download. A mismatch returns
  `409 DOCUMENT_INTEGRITY_FAILED` instead of serving corrupted bytes.
- If the metadata transaction fails after a file is written, the service deletes
  the orphaned file.

The test profile uses `target/test-uploads`, so test runs never touch developer
files.

---

## 3. Upload validation

Every upload must pass all checks before the file is written:

| Check | Failure code |
|---|---|
| File present and non-empty | `DOCUMENT_REQUIRED` |
| Type is configured for the scheme and slug matches the app | `DOCUMENT_TYPE_NOT_REQUIRED` |
| Extension is allowed (`pdf`, `jpg`, `jpeg`, `png` by default) | `DOCUMENT_TYPE_NOT_ALLOWED` |
| Declared content type matches the extension (`application/octet-stream` tolerated) | `DOCUMENT_TYPE_MISMATCH` |
| Size is within `documents.max.size.mb` (default 5 MB, settings-driven) | `DOCUMENT_TOO_LARGE` |
| Leading magic bytes match the extension | `DOCUMENT_CONTENT_INVALID` |

Settings are read on each upload, so an administrator can adjust the limit and
allowed extensions without a restart. Spring's multipart cap remains an outer
bound at 5 MB for a single file in `application.yml`.

---

## 4. Versioning and review rules

1. Uploading the same document type again marks the previous current row
   `SUPERSEDED` and `is_current = false`.
2. The new row receives `version_no = max(version) + 1`, `is_current = true`
   and status `PENDING`.
3. The `uk_document_version` unique key on
   `(application_id, document_type_code, version_no)` remains as defence in
   depth.
4. Only the current version can be reviewed. Superseded or already-reviewed
   versions return `409 DOCUMENT_NOT_CURRENT` or
   `409 DOCUMENT_ALREADY_REVIEWED`.
5. `VERIFY` stores the reviewer, timestamp and optional remarks.
6. `REJECT` requires at least 10 characters of remarks and notifies the
   applicant. The application stays in `UNDER_VERIFICATION`; the verifier then
   requests correction so the applicant can re-upload.

Uploads are allowed only while the application is `DRAFT` or
`NEEDS_CORRECTION`, and only by the beneficiary owner or the data entry operator
who created the draft. Document review is allowed only by the assigned verifier
while the application is `UNDER_VERIFICATION`.

The existing submission and decision guards consume these rows:

- Submission requires a current document for every mandatory type.
- Verification completion and approval require every mandatory type to be
  `VERIFIED` and no current document to be `REJECTED`.

---

## 5. Permissions

| Action | Beneficiary owner | Creating DEO | Assigned verifier | Other verifier | Administrator | Report officer | Disbursement officer |
|---|---|---|---|---|---|---|---|
| List/download documents | Yes | Yes (all applications) | Yes (assigned or unclaimed `SUBMITTED`) | No | Yes | Yes | Yes (disbursement statuses) |
| Upload/replace | Yes | Yes (own draft) | No | No | No | No | No |
| Verify/reject | No | No | Yes (`UNDER_VERIFICATION`) | No | No | No | No |

Downloads reuse `ensureCanRead`, so a user who cannot read the application
cannot download its files. Every successful download writes an audit event.

---

## 6. API endpoints

| Method | Path | Role | Notes |
|---|---|---|---|
| `GET` | `/api/applications/{id}/documents` | Scoped reader | All versions, current first within each type |
| `POST` | `/api/applications/{id}/documents` | Beneficiary, DEO | Multipart fields `documentType` and `file`; returns the updated application detail |
| `GET` | `/api/applications/{id}/documents/{documentId}/download` | Scoped reader | Streams the file with `Content-Disposition: attachment` |
| `POST` | `/api/applications/{id}/documents/{documentId}/review` | Verifier | Body `{ "decision": "VERIFY" \| "REJECT", "remarks": "..." }` |

The application detail response now includes:

- `scheme.requiredDocuments`: ordered configuration rows.
- `documents`: every uploaded version with label, mandatory flag, status,
  version, uploader, reviewer and remarks.

---

## 7. User interface

The application detail dialog gains a **Documents** section:

- A checklist table of every configured document type, showing mandatory or
  optional status, current review state, version and uploader.
- Upload/Replace buttons while the application is editable.
- Download links for every uploaded version.
- Verify and Reject buttons for the assigned verifier on pending versions.
- An **All uploaded versions** table preserving the full history, including
  superseded rows and reviewer remarks.

Required file types and the size limit are stated in the upload dialog. The
review dialog enforces the 10-character rejection reason client-side and the
server enforces it again.

---

## 8. How to run

```powershell
# From the repository root
scripts\start-db.cmd
scripts\apply-schema.cmd     # development reset; confirmation guarded
scripts\dev.cmd spring-boot:run
```

Then sign in as a beneficiary or DEO, open an application in `DRAFT`, and use
the Documents section.

Useful accounts:

- `beneficiary1` / `Beneficiary@2026`
- `deo` / `Deo@2026`
- `verifier` / `Verifier@2026`
- `admin` / `Admin@2026`

---

## 9. How to test

```powershell
# Phase 7 suite only
scripts\dev.cmd -q "-Dtest=DocumentManagementTest" test

# Full suite
scripts\dev.cmd -q test
```

`DocumentManagementTest` covers:

1. Upload, second-version supersession, current-first listing, download headers
   and upload/download audit rows.
2. Rejection of a disallowed extension, fake PDF content, an unconfigured
   document type and an oversize file.
3. Submission blocked until mandatory documents exist, verification blocked
   until they are verified, and successful completion afterwards.
4. Assigned-verifier-only review, rejection remark validation, correction
   request, re-upload as version 2 and final verification.
5. Download scoping (owner, DEO and administrator allowed; unrelated
   beneficiary forbidden) and digest-mismatch failure.
6. Owner/creating-DEO-only uploads and rejection once the application leaves
   the editable states.
7. Explicit empty document sets for a scheme without required documents.

Expected: **7 tests, 0 failures, 0 errors** for this suite.

---

## 10. Known limitations

- Files are stored on the local filesystem; a shared object store is out of
  scope for this prototype.
- There is no virus scanner. Magic-byte validation reduces, but does not
  eliminate, the risk of a crafted file.
- Deleting an application or document is not supported; superseded files remain
  on disk for audit purposes.
- Uploads are limited to the types configured on the scheme; there is no
  free-form "other document" upload.
- The multipart servlet cap (5 MB) is static in configuration while the
  business limit can be changed through settings; raising the business limit
  above 5 MB requires a matching `application.yml` change.

---

## 11. Next phase

Phase 8 - eligibility evaluation and advisory checks: typed rule evaluation
against the beneficiary record, persisted result and explanation, a
re-check endpoint with audit coverage, and eligibility presentation in the
application workspace and scheme catalogue. Automated eligibility remains
advisory, not an official approval.
