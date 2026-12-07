import { api } from "../core/api.js";
import { roleLabel } from "../core/auth.js";
import { initShell } from "../core/shell.js";
import {
    escapeHtml,
    formatDateTime,
    setBusy,
    showFieldErrors,
    toast
} from "../core/ui.js";

const PAGE_PATH = "/pages/shared/applications.html";

const state = {
    me: null,
    roles: [],
    items: [],
    page: 0,
    size: 20,
    search: "",
    status: "",
    totalPages: 0,
    totalElements: 0,
    detailId: null,
    detail: null,
    editingId: null
};

const elements = {
    alert: document.getElementById("applications-alert"),
    intro: document.getElementById("applications-intro"),
    filters: document.getElementById("application-filters"),
    search: document.getElementById("application-search"),
    status: document.getElementById("application-status"),
    reset: document.getElementById("reset-filters"),
    count: document.getElementById("applications-count"),
    loading: document.getElementById("applications-loading"),
    empty: document.getElementById("applications-empty"),
    tableWrap: document.getElementById("applications-table-wrap"),
    tbody: document.getElementById("applications-tbody"),
    prev: document.getElementById("prev-page"),
    next: document.getElementById("next-page"),
    pageInfo: document.getElementById("page-info"),
    newButton: document.getElementById("new-application-button"),

    detailDialog: document.getElementById("detail-dialog"),
    detailTitle: document.getElementById("detail-dialog-title"),
    detailSubtitle: document.getElementById("detail-dialog-subtitle"),
    detailBody: document.getElementById("detail-dialog-body"),
    detailActions: document.getElementById("detail-actions"),

    applicationForm: document.getElementById("application-form"),
    applicationDialog: document.getElementById("application-dialog"),
    applicationFormAlert: document.getElementById("application-form-alert"),
    applicationId: document.getElementById("application-id"),
    applicationScheme: document.getElementById("application-scheme"),
    applicationBeneficiary: document.getElementById("application-beneficiary"),
    applicationDialogTitle: document.getElementById("application-dialog-title"),
    applicationDialogDescription: document.getElementById("application-dialog-description"),
    applicationSubmit: document.getElementById("application-submit"),
    beneficiaryPicker: document.getElementById("beneficiary-picker"),
    beneficiarySearch: document.getElementById("beneficiary-picker-search"),
    beneficiarySearchButton: document.getElementById("beneficiary-search-button"),

    verificationForm: document.getElementById("verification-form"),
    verificationAlert: document.getElementById("verification-alert"),
    verificationId: document.getElementById("verification-id"),
    verificationSubtitle: document.getElementById("verification-subtitle"),
    verificationOutcome: document.getElementById("verification-outcome"),
    verificationRemarks: document.getElementById("verification-remarks"),
    verificationSubmit: document.getElementById("verification-submit"),

    decisionForm: document.getElementById("decision-form"),
    decisionAlert: document.getElementById("decision-alert"),
    decisionId: document.getElementById("decision-id"),
    decisionSubtitle: document.getElementById("decision-subtitle"),
    decisionOutcome: document.getElementById("decision-outcome"),
    decisionRemarks: document.getElementById("decision-remarks"),
    decisionSubmit: document.getElementById("decision-submit"),

    reasonForm: document.getElementById("reason-form"),
    reasonAlert: document.getElementById("reason-alert"),
    reasonId: document.getElementById("reason-id"),
    reasonMode: document.getElementById("reason-mode"),
    reasonTitle: document.getElementById("reason-dialog-title"),
    reasonDescription: document.getElementById("reason-dialog-description"),
    reasonLabel: document.getElementById("reason-label"),
    reasonHint: document.getElementById("reason-hint"),
    reasonText: document.getElementById("reason-text"),
    reasonSubmit: document.getElementById("reason-submit"),

    assignForm: document.getElementById("assign-form"),
    assignAlert: document.getElementById("assign-alert"),
    assignId: document.getElementById("assign-id"),
    assignKind: document.getElementById("assign-kind"),
    assignTitle: document.getElementById("assign-dialog-title"),
    assignDescription: document.getElementById("assign-dialog-description"),
    assignLabel: document.getElementById("assign-label"),
    assignUser: document.getElementById("assign-user"),
    assignSubmit: document.getElementById("assign-submit"),

    documentUploadForm: document.getElementById("document-upload-form"),
    documentUploadAlert: document.getElementById("document-upload-alert"),
    documentUploadApplicationId: document.getElementById("document-upload-application-id"),
    documentUploadType: document.getElementById("document-upload-type"),
    documentUploadFile: document.getElementById("document-upload-file"),
    documentUploadDescription: document.getElementById("document-upload-description"),
    documentUploadSubmit: document.getElementById("document-upload-submit"),

    documentReviewForm: document.getElementById("document-review-form"),
    documentReviewAlert: document.getElementById("document-review-alert"),
    documentReviewApplicationId: document.getElementById("document-review-application-id"),
    documentReviewDocumentId: document.getElementById("document-review-document-id"),
    documentReviewSubtitle: document.getElementById("document-review-subtitle"),
    documentReviewDecision: document.getElementById("document-review-decision"),
    documentReviewRemarks: document.getElementById("document-review-remarks"),
    documentReviewSubmit: document.getElementById("document-review-submit"),

    disbursementForm: document.getElementById("disbursement-form"),
    disbursementAlert: document.getElementById("disbursement-alert"),
    disbursementApplicationId: document.getElementById("disbursement-application-id"),
    disbursementBenefitId: document.getElementById("disbursement-benefit-id"),
    disbursementMode: document.getElementById("disbursement-mode"),
    disbursementTitle: document.getElementById("disbursement-dialog-title"),
    disbursementSubtitle: document.getElementById("disbursement-dialog-subtitle"),
    disbursementType: document.getElementById("disbursement-type"),
    disbursementStatus: document.getElementById("disbursement-status"),
    disbursementAmount: document.getElementById("disbursement-amount"),
    disbursementAmountHint: document.getElementById("disbursement-amount-hint"),
    disbursementDate: document.getElementById("disbursement-date"),
    disbursementReference: document.getElementById("disbursement-reference"),
    disbursementRemarks: document.getElementById("disbursement-remarks"),
    disbursementSubmit: document.getElementById("disbursement-submit")
};

const statusLabels = {
    DRAFT: "Draft",
    SUBMITTED: "Submitted",
    UNDER_VERIFICATION: "Under verification",
    NEEDS_CORRECTION: "Needs correction",
    VERIFIED: "Verified",
    UNDER_REVIEW: "Under review",
    APPROVED: "Approved",
    REJECTED: "Rejected",
    PENDING_DISBURSEMENT: "Pending disbursement",
    PARTIALLY_DISBURSED: "Partially disbursed",
    DISBURSED: "Disbursed",
    CLOSED: "Closed",
    WITHDRAWN: "Withdrawn",
    CANCELLED: "Cancelled"
};

const statusTones = {
    DRAFT: "neutral",
    SUBMITTED: "info",
    UNDER_VERIFICATION: "info",
    NEEDS_CORRECTION: "warning",
    VERIFIED: "info",
    UNDER_REVIEW: "info",
    APPROVED: "success",
    PENDING_DISBURSEMENT: "success",
    PARTIALLY_DISBURSED: "success",
    DISBURSED: "success",
    CLOSED: "neutral",
    REJECTED: "danger",
    WITHDRAWN: "neutral",
    CANCELLED: "danger"
};

const eligibilityLabels = {
    ELIGIBLE: "Meets conditions",
    INELIGIBLE: "Does not meet conditions",
    NOT_EVALUATED: "Not evaluated"
};

const eligibilityTones = {
    ELIGIBLE: "success",
    INELIGIBLE: "danger",
    NOT_EVALUATED: "neutral"
};

const eligibilityFieldLabels = {
    AGE: "Age",
    GENDER: "Gender",
    ANNUAL_INCOME: "Annual household income",
    CATEGORY: "Social category",
    STATE: "State",
    DISTRICT: "District",
    OCCUPATION: "Occupation"
};

const ruleOperatorLabels = {
    EQ: "equals",
    NEQ: "does not equal",
    GT: "greater than",
    GTE: "at least",
    LT: "less than",
    LTE: "at most",
    IN: "one of",
    BETWEEN: "between"
};

const ELIGIBILITY_CHECKABLE_STATUSES = new Set([
    "DRAFT",
    "NEEDS_CORRECTION",
    "SUBMITTED",
    "UNDER_VERIFICATION",
    "VERIFIED",
    "UNDER_REVIEW"
]);

const documentStatusLabels = {
    PENDING: "Pending review",
    VERIFIED: "Verified",
    REJECTED: "Rejected",
    SUPERSEDED: "Superseded"
};

const documentStatusTones = {
    PENDING: "warning",
    VERIFIED: "success",
    REJECTED: "danger",
    SUPERSEDED: "neutral"
};

const paymentStatusLabels = {
    PENDING: "Pending",
    PARTIAL: "Partial",
    COMPLETED: "Completed",
    FAILED: "Failed"
};

const paymentStatusTones = {
    PENDING: "warning",
    PARTIAL: "info",
    COMPLETED: "success",
    FAILED: "danger"
};

const benefitTypeLabels = {
    CASH: "Cash",
    KIT: "Kit",
    SERVICE: "Service",
    SCHOLARSHIP: "Scholarship"
};

const actionLabels = {
    CREATED: "Created",
    UPDATED: "Updated",
    SUBMITTED: "Submitted",
    CLAIMED_FOR_VERIFICATION: "Claimed for verification",
    VERIFICATION_STARTED: "Verification started",
    DOCUMENT_VERIFIED: "Document verified",
    DOCUMENT_REJECTED: "Document rejected",
    CORRECTION_REQUESTED: "Correction requested",
    CORRECTION_RESUBMITTED: "Corrections resubmitted",
    ELIGIBILITY_CHECKED: "Eligibility checked",
    VERIFIED: "Verification completed",
    CLAIMED_FOR_REVIEW: "Claimed for review",
    APPROVED: "Approved",
    QUEUED_FOR_DISBURSEMENT: "Queued for disbursement",
    REJECTED: "Rejected",
    WITHDRAWN: "Withdrawn",
    CANCELLED: "Cancelled",
    DISBURSEMENT_RECORDED: "Disbursement recorded",
    DISBURSEMENT_UPDATED: "Disbursement updated",
    CLOSED: "Closed"
};

const TERMINAL_STATUSES = new Set(["REJECTED", "CLOSED", "WITHDRAWN", "CANCELLED"]);

/** Snapshot of the instalment being corrected, used to send only real changes. */
let disbursementOriginal = null;

/* ------------------------------------------------------------------ */
/* Small helpers                                                      */
/* ------------------------------------------------------------------ */

function has(role) {
    return state.roles.includes(role);
}

function isBeneficiary() {
    return has("BENEFICIARY");
}

function isDeo() {
    return has("DATA_ENTRY_OPERATOR");
}

function isVerifier() {
    return has("VERIFIER");
}

function isOfficer() {
    return has("SCHEME_OFFICER");
}

function isAdmin() {
    return has("ADMINISTRATOR");
}

function isDisbursementOfficer() {
    return has("DISBURSEMENT_OFFICER");
}

function openDialog(id) {
    const dialog = document.getElementById(id);
    if (!dialog) {
        return;
    }
    if (dialog.open) {
        return;
    }
    if (typeof dialog.showModal === "function") {
        dialog.showModal();
    } else {
        dialog.setAttribute("open", "");
    }
}

function closeDialog(id) {
    const dialog = document.getElementById(id);
    if (!dialog) {
        return;
    }
    if (typeof dialog.close === "function" && dialog.open) {
        dialog.close();
    } else {
        dialog.removeAttribute("open");
    }
}

document.querySelectorAll("[data-close-dialog]").forEach((button) => {
    button.addEventListener("click", () => closeDialog(button.dataset.closeDialog));
});

document.querySelectorAll("dialog").forEach((dialog) => {
    dialog.addEventListener("click", (event) => {
        if (event.target === dialog) {
            closeDialog(dialog.id);
        }
    });
});

elements.detailDialog?.addEventListener("close", () => {
    state.detailId = null;
});

function showError(id, message) {
    const box = document.getElementById(id);
    if (!box) {
        return;
    }
    box.textContent = message;
    box.hidden = false;
}

function hideError(id) {
    const box = document.getElementById(id);
    if (box) {
        box.hidden = true;
        box.textContent = "";
    }
}

function clearFormErrors(form, alertId) {
    hideError(alertId);
    form?.querySelectorAll("[data-error-for]").forEach((node) => node.remove());
    form?.querySelectorAll(".is-invalid").forEach((node) => node.classList.remove("is-invalid"));
}

function apiErrorMessage(error, fallback) {
    return error?.message || fallback;
}

function badge(label, tone) {
    return `<span class="badge badge--${tone}">${escapeHtml(label)}</span>`;
}

function statusBadge(status) {
    return badge(statusLabels[status] ?? status, statusTones[status] ?? "neutral");
}

function eligibilityBadge(result) {
    return badge(eligibilityLabels[result] ?? result, eligibilityTones[result] ?? "neutral");
}

function documentBadge(status) {
    return badge(documentStatusLabels[status] ?? status,
        documentStatusTones[status] ?? "neutral");
}

function paymentBadge(status) {
    return badge(paymentStatusLabels[status] ?? status,
        paymentStatusTones[status] ?? "neutral");
}

function formatBytes(value) {
    const bytes = Number(value);
    if (!Number.isFinite(bytes) || bytes <= 0) {
        return "-";
    }
    if (bytes < 1024) {
        return `${bytes} B`;
    }
    if (bytes < 1024 * 1024) {
        return `${(bytes / 1024).toFixed(1)} KB`;
    }
    return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}

function formatAmount(value) {
    if (value === null || value === undefined || value === "") {
        return "—";
    }
    return `₹${Number(value).toLocaleString(undefined, { maximumFractionDigits: 2 })}`;
}

function formatDate(value) {
    if (!value) {
        return "—";
    }
    const date = new Date(`${value}T00:00:00`);
    if (Number.isNaN(date.getTime())) {
        return value;
    }
    return new Intl.DateTimeFormat(undefined, { dateStyle: "medium" }).format(date);
}

function text(value) {
    return value === null || value === undefined || value === "" ? "—" : value;
}

/* ------------------------------------------------------------------ */
/* Queue                                                              */
/* ------------------------------------------------------------------ */

async function loadApplications() {
    hideError("applications-alert");
    if (elements.loading) {
        elements.loading.hidden = false;
    }
    if (elements.empty) {
        elements.empty.hidden = true;
    }
    if (elements.tableWrap) {
        elements.tableWrap.hidden = true;
    }

    const params = new URLSearchParams();
    params.set("page", String(state.page));
    params.set("size", String(state.size));
    if (state.search) {
        params.set("search", state.search);
    }
    if (state.status) {
        params.set("status", state.status);
    }

    try {
        const page = await api.get(`/api/applications?${params.toString()}`);
        state.items = page.content ?? [];
        state.page = page.page ?? 0;
        state.totalPages = page.totalPages ?? 0;
        state.totalElements = page.totalElements ?? 0;
        renderTable();
        renderPagination(page);
    } catch (error) {
        if (error.status === 401) {
            window.location.replace("/index.html?session=expired");
            return;
        }
        showError("applications-alert",
            apiErrorMessage(error, "The application queue could not be loaded."));
        if (elements.count) {
            elements.count.textContent = "Applications could not be loaded.";
        }
    } finally {
        if (elements.loading) {
            elements.loading.hidden = true;
        }
    }
}

function renderTable() {
    const hasItems = state.items.length > 0;
    if (elements.empty) {
        elements.empty.hidden = hasItems;
    }
    if (elements.tableWrap) {
        elements.tableWrap.hidden = !hasItems;
    }
    if (elements.count) {
        elements.count.textContent = state.totalElements === 0
            ? "No applications found."
            : `${state.totalElements} application${state.totalElements === 1 ? "" : "s"} in this view.`;
    }
    if (!hasItems || !elements.tbody) {
        if (elements.tbody) {
            elements.tbody.innerHTML = "";
        }
        return;
    }

    elements.tbody.innerHTML = state.items.map((item) => {
        const actions = [
            `<button class="btn btn--secondary btn--sm" type="button" data-action="open" data-id="${item.id}">Open</button>`
        ];
        if (isVerifier() && item.status === "SUBMITTED" && !item.assignedVerifierId) {
            actions.push(`<button class="btn btn--primary btn--sm" type="button" data-action="claim-verification" data-id="${item.id}">Claim</button>`);
        }
        if (isVerifier() && item.status === "UNDER_VERIFICATION"
                && item.assignedVerifierId === state.me.id) {
            actions.push(`<button class="btn btn--primary btn--sm" type="button" data-action="verify" data-id="${item.id}" data-label="${escapeHtml(item.applicationNo)}">Verify</button>`);
        }
        if (isOfficer() && item.status === "VERIFIED" && !item.assignedOfficerId) {
            actions.push(`<button class="btn btn--primary btn--sm" type="button" data-action="claim-review" data-id="${item.id}">Claim review</button>`);
        }
        if (isOfficer() && item.status === "UNDER_REVIEW"
                && item.assignedOfficerId === state.me.id) {
            actions.push(`<button class="btn btn--primary btn--sm" type="button" data-action="decide" data-id="${item.id}" data-label="${escapeHtml(item.applicationNo)}">Review</button>`);
        }

        return `
            <tr>
                <td>
                    <div class="table-primary">${escapeHtml(item.applicationNo)}</div>
                    <div class="table-secondary">${escapeHtml(item.schemeName)}
                        · ${escapeHtml(item.schemeCode)}</div>
                </td>
                <td>
                    <div class="table-primary">${escapeHtml(item.beneficiaryName)}</div>
                    <div class="table-secondary">${escapeHtml(item.beneficiaryCode)}</div>
                </td>
                <td>${statusBadge(item.status)}</td>
                <td>${eligibilityBadge(item.eligibilityResult)}</td>
                <td>
                    <div class="table-primary">${escapeHtml(item.assignedVerifierName
                        || item.assignedOfficerName || "Unassigned")}</div>
                    <div class="table-secondary">${item.assignedVerifierName && item.assignedOfficerName
                        ? `Verifier · Officer: ${escapeHtml(item.assignedOfficerName)}`
                        : item.assignedVerifierName ? "Verifier" : item.assignedOfficerName ? "Scheme officer" : "No officer yet"}</div>
                </td>
                <td>${item.submittedAt ? formatDateTime(item.submittedAt) : "Not submitted"}</td>
                <td><div class="table-actions">${actions.join("")}</div></td>
            </tr>`;
    }).join("");
}

function renderPagination(page) {
    if (elements.prev) {
        elements.prev.disabled = page.first !== false && state.page <= 0;
    }
    if (elements.next) {
        elements.next.disabled = page.last !== false;
    }
    if (elements.pageInfo) {
        const displayPage = state.totalPages === 0 ? 0 : state.page + 1;
        elements.pageInfo.textContent = `Page ${displayPage} of ${Math.max(state.totalPages, 1)}`;
    }
}

/* ------------------------------------------------------------------ */
/* Detail                                                             */
/* ------------------------------------------------------------------ */

async function openDetail(id) {
    try {
        const detail = await api.get(`/api/applications/${id}`);
        state.detailId = detail.id;
        state.detail = detail;
        renderDetail(detail);
        openDialog("detail-dialog");
    } catch (error) {
        toast(apiErrorMessage(error, "The application could not be loaded."), "danger");
    }
}

function renderDetail(detail) {
    const scheme = detail.scheme ?? {};
    const beneficiary = detail.beneficiary ?? {};
    const snapshot = detail.beneficiarySnapshot ?? {};
    const history = detail.history ?? [];

    if (elements.detailTitle) {
        elements.detailTitle.textContent = detail.applicationNo;
    }
    if (elements.detailSubtitle) {
        elements.detailSubtitle.textContent =
            `${beneficiary.fullName ?? ""} · ${scheme.name ?? ""}`;
    }

    const summaryRows = [
        ["Status", statusBadge(detail.status)],
        ["Eligibility check", eligibilityBadge(detail.eligibilityResult)],
        ["Submitted", detail.submittedAt ? formatDateTime(detail.submittedAt) : "Not submitted"],
        ["Created", formatDateTime(detail.createdAt)],
        ["Last updated", formatDateTime(detail.updatedAt)],
        ["Corrections requested", String(detail.correctionCount ?? 0)],
        ["Assigned verifier", detail.assignedVerifier
            ? `${detail.assignedVerifier.fullName} (${detail.assignedVerifier.username})`
            : "Unassigned"],
        ["Assigned scheme officer", detail.assignedOfficer
            ? `${detail.assignedOfficer.fullName} (${detail.assignedOfficer.username})`
            : "Unassigned"],
        ["Decided by", detail.decidedBy
            ? `${detail.decidedBy.fullName} (${detail.decidedBy.username})`
            : "—"],
        ["Verified at", detail.verifiedAt ? formatDateTime(detail.verifiedAt) : "—"],
        ["Reviewed at", detail.reviewedAt ? formatDateTime(detail.reviewedAt) : "—"]
    ];

    const recordRows = [
        ["Beneficiary code", beneficiary.beneficiaryCode],
        ["Date of birth", formatDate(beneficiary.dateOfBirth)],
        ["Age", beneficiary.age === null || beneficiary.age === undefined
            ? "—" : `${beneficiary.age}`],
        ["Gender", beneficiary.gender],
        ["Phone", beneficiary.phone],
        ["Email", beneficiary.email],
        ["District / state", `${text(beneficiary.district)} · ${text(beneficiary.state)}`],
        ["Social category", beneficiary.category],
        ["Annual income", formatAmount(beneficiary.annualIncome)],
        ["Beneficiary status", beneficiary.status]
    ];

    const schemeRows = [
        ["Scheme code", scheme.schemeCode],
        ["Benefit type", scheme.benefitType],
        ["Fixed benefit amount", formatAmount(scheme.defaultBenefitAmount)],
        ["Instalments", scheme.allowsInstallments
            ? `Up to ${scheme.maxInstallments}`
            : "Single payment"],
        ["Application window", scheme.applicationOpenFrom || scheme.applicationOpenTo
            ? `${scheme.applicationOpenFrom ? formatDate(scheme.applicationOpenFrom) : "Open"} – ${scheme.applicationOpenTo ? formatDate(scheme.applicationOpenTo) : "No close date"}`
            : "Always open while active"],
        ["Scheme status", scheme.status]
    ];

    const snapshotRows = Object.keys(snapshot).length === 0
        ? []
        : [
            ["Full name", snapshot.fullName],
            ["Date of birth", snapshot.dateOfBirth ? formatDate(snapshot.dateOfBirth) : "—"],
            ["Gender", snapshot.gender],
            ["Phone", snapshot.phone],
            ["Email", snapshot.email],
            ["Address", snapshot.addressLine],
            ["District / state", `${text(snapshot.district)} · ${text(snapshot.state)}`],
            ["Pincode", snapshot.pincode],
            ["Annual income", formatAmount(snapshot.annualIncome)],
            ["Social category", snapshot.category],
            ["Occupation", snapshot.occupation],
            ["Captured at", snapshot.capturedAt ? formatDateTime(snapshot.capturedAt) : "—"]
        ];

    const remarks = [];
    if (detail.verificationRemarks) {
        remarks.push(`<h3 class="mt-5">Verification remarks</h3>
            <p>${escapeHtml(detail.verificationRemarks)}</p>`);
    }
    if (detail.decisionRemarks) {
        remarks.push(`<h3 class="mt-5">Decision remarks</h3>
            <p>${escapeHtml(detail.decisionRemarks)}</p>`);
    }

    const historyHtml = history.length === 0
        ? '<p class="muted small">No timeline entries have been recorded.</p>'
        : `<ol class="timeline">
               ${history.map((entry) => {
                   const actor = entry.actorName
                       ? `${entry.actorName}${entry.actorRole ? ` · ${roleLabel(entry.actorRole)}` : ""}`
                       : "System";
                   const transition = entry.fromStatus
                       ? `${statusLabels[entry.fromStatus] ?? entry.fromStatus} → ${statusLabels[entry.toStatus] ?? entry.toStatus}`
                       : statusLabels[entry.toStatus] ?? entry.toStatus;
                   return `
                       <li class="timeline__item">
                           <div class="row row--between">
                               <span class="strong">${escapeHtml(actionLabels[entry.action] ?? entry.action)}</span>
                               <span class="small muted">${formatDateTime(entry.createdAt)}</span>
                           </div>
                           <p class="small muted">${escapeHtml(transition)} · ${escapeHtml(actor)}</p>
                           ${entry.remarks ? `<p class="small">${escapeHtml(entry.remarks)}</p>` : ""}
                       </li>`;
               }).join("")}
           </ol>`;

    elements.detailBody.innerHTML = `
        <dl class="detail-list">
            ${summaryRows.map(([label, value]) => `
                <div class="detail-row">
                    <dt>${escapeHtml(label)}</dt>
                    <dd>${label === "Status" || label === "Eligibility check"
                        ? value : escapeHtml(value)}</dd>
                </div>`).join("")}
        </dl>

        <h3 class="mt-5">Citizen record</h3>
        <dl class="detail-list">
            ${recordRows.map(([label, value]) => `
                <div class="detail-row">
                    <dt>${escapeHtml(label)}</dt>
                    <dd>${escapeHtml(value)}</dd>
                </div>`).join("")}
        </dl>

        <h3 class="mt-5">Scheme</h3>
        <dl class="detail-list">
            ${schemeRows.map(([label, value]) => `
                <div class="detail-row">
                    <dt>${escapeHtml(label)}</dt>
                    <dd>${escapeHtml(value)}</dd>
                </div>`).join("")}
        </dl>

        ${renderEligibility(detail)}

        ${snapshotRows.length === 0 ? "" : `
            <h3 class="mt-5">Record captured at submission</h3>
            <p class="muted small">
                This is the applicant's recorded detail at the moment the application was submitted.
            </p>
            <dl class="detail-list">
                ${snapshotRows.map(([label, value]) => `
                    <div class="detail-row">
                        <dt>${escapeHtml(label)}</dt>
                        <dd>${escapeHtml(value)}</dd>
                    </div>`).join("")}
            </dl>`}

        ${remarks.join("")}

        <h3 class="mt-5">Documents</h3>
        ${renderDocuments(detail)}

        ${renderDisbursement(detail)}

        <h3 class="mt-5">Timeline</h3>
        ${historyHtml}`;

    renderDetailActions(detail);
}

function renderEligibility(detail) {
    const details = detail.eligibilityDetails ?? {};
    const rules = Array.isArray(details.rules) ? details.rules : [];
    const createdByMe = (detail.history ?? []).some((entry) =>
        entry.action === "CREATED" && entry.actorId === state.me?.id);
    const canCheck = ELIGIBILITY_CHECKABLE_STATUSES.has(detail.status)
        && (isAdmin() || isVerifier() || isOfficer() || isBeneficiary()
            || (isDeo() && createdByMe));
    const notice = details.advisoryNotice
        ?? "Automated eligibility results are advisory only and are not an official decision.";

    const header = `
        <div class="row row--between">
            <h3 class="mt-5">Eligibility check</h3>
            ${canCheck ? `<button class="btn btn--secondary btn--sm" type="button"
                data-eligibility-action="check" data-id="${detail.id}">Re-run check</button>` : ""}
        </div>
        <p class="muted small">${escapeHtml(notice)}</p>`;

    if (!details.checkedAt) {
        return `${header}
            <p class="muted small">This application has not been evaluated against the
                scheme's configured conditions yet.</p>`;
    }

    const ruleRows = rules.length === 0
        ? '<p class="muted small">This scheme has no configured eligibility conditions.</p>'
        : `<div class="table-wrap">
               <table class="data-table">
                   <caption class="visually-hidden">Eligibility conditions</caption>
                   <thead>
                   <tr>
                       <th scope="col">Condition</th>
                       <th scope="col">Configured</th>
                       <th scope="col">Recorded</th>
                       <th scope="col">Outcome</th>
                   </tr>
                   </thead>
                   <tbody>
                   ${rules.map((rule) => `
                       <tr>
                           <td>
                               <div class="table-primary">${escapeHtml(
                                   rule.fieldLabel ?? eligibilityFieldLabels[rule.field]
                                       ?? rule.field)}</div>
                               <div class="table-secondary">${escapeHtml(rule.failureMessage ?? "")}</div>
                           </td>
                           <td>${escapeHtml(ruleOperatorLabels[rule.operator] ?? rule.operator)}
                               ${escapeHtml(rule.expected ?? "")}</td>
                           <td>${escapeHtml(rule.actual ?? "Not recorded")}</td>
                           <td>${rule.passed
                               ? badge("Met", "success") : badge("Not met", "danger")}
                               ${rule.note
                                   ? `<div class="table-secondary">${escapeHtml(rule.note)}</div>` : ""}
                           </td>
                       </tr>`).join("")}
                   </tbody>
               </table>
           </div>`;

    return `${header}
        <dl class="detail-list">
            <div class="detail-row">
                <dt>Result</dt>
                <dd>${eligibilityBadge(detail.eligibilityResult)}</dd>
            </div>
            <div class="detail-row">
                <dt>Checked</dt>
                <dd>${details.checkedAt ? formatDateTime(details.checkedAt) : "-"}</dd>
            </div>
            <div class="detail-row">
                <dt>Summary</dt>
                <dd>${escapeHtml(details.summary ?? "")}</dd>
            </div>
        </dl>
        ${ruleRows}`;
}

function renderDocuments(detail) {
    const requirements = detail.scheme?.requiredDocuments ?? [];
    const documents = detail.documents ?? [];
    const status = detail.status;
    const createdByMe = (detail.history ?? []).some((entry) =>
        entry.action === "CREATED" && entry.actorId === state.me?.id);
    const canUpload = (status === "DRAFT" || status === "NEEDS_CORRECTION")
        && (isBeneficiary() || (isDeo() && createdByMe));
    const canReview = isVerifier() && status === "UNDER_VERIFICATION"
        && detail.assignedVerifier?.id === state.me?.id;
    const currentByType = new Map(
        documents.filter((document) => document.current)
            .map((document) => [document.documentTypeCode, document]));

    const actionButtons = (document, requirement) => {
        const buttons = [];
        if (document) {
            buttons.push(`<a class="btn btn--secondary btn--sm"
                href="/api/applications/${detail.id}/documents/${document.id}/download">Download</a>`);
        }
        if (canReview && document && document.status === "PENDING") {
            buttons.push(`<button class="btn btn--primary btn--sm" type="button"
                data-document-action="review" data-id="${detail.id}"
                data-document-id="${document.id}" data-decision="VERIFY"
                data-label="${escapeHtml(document.label)}">Verify</button>`);
            buttons.push(`<button class="btn btn--danger btn--sm" type="button"
                data-document-action="review" data-id="${detail.id}"
                data-document-id="${document.id}" data-decision="REJECT"
                data-label="${escapeHtml(document.label)}">Reject</button>`);
        }
        if (canUpload && requirement) {
            buttons.push(`<button class="btn btn--secondary btn--sm" type="button"
                data-document-action="upload" data-id="${detail.id}"
                data-type="${requirement.documentTypeCode}"
                data-label="${escapeHtml(requirement.label)}">${document ? "Replace" : "Upload"}</button>`);
        }
        return buttons.join("");
    };

    const requirementRows = requirements.map((requirement) => {
        const document = currentByType.get(requirement.documentTypeCode) ?? null;
        return `
            <tr>
                <td>
                    <div class="table-primary">${escapeHtml(requirement.label)}</div>
                    <div class="table-secondary">${escapeHtml(requirement.documentTypeCode)}</div>
                </td>
                <td>${requirement.mandatory
                    ? badge("Mandatory", "info") : badge("Optional", "neutral")}</td>
                <td>${document ? documentBadge(document.status)
                    : badge("Not uploaded", "neutral")}</td>
                <td>${document ? `v${document.versionNo}` : "-"}</td>
                <td>${document
                    ? `${escapeHtml(document.uploadedByName ?? "-")}
                       <div class="table-secondary">${formatDateTime(document.uploadedAt)}</div>`
                    : "-"}</td>
                <td><div class="table-actions">${actionButtons(document, requirement)}</div></td>
            </tr>`;
    }).join("");

    const extraTypes = [...currentByType.keys()]
        .filter((code) => !requirements.some((requirement) => requirement.documentTypeCode === code));
    const extraRows = extraTypes.map((code) => {
        const document = currentByType.get(code);
        return `
            <tr>
                <td>
                    <div class="table-primary">${escapeHtml(document.label)}</div>
                    <div class="table-secondary">${escapeHtml(code)}</div>
                </td>
                <td>${badge("Not configured", "neutral")}</td>
                <td>${documentBadge(document.status)}</td>
                <td>v${document.versionNo}</td>
                <td>${escapeHtml(document.uploadedByName ?? "-")}
                    <div class="table-secondary">${formatDateTime(document.uploadedAt)}</div></td>
                <td><div class="table-actions">${actionButtons(document, null)}</div></td>
            </tr>`;
    }).join("");

    const requiredHtml = requirementRows.length === 0
        ? '<p class="muted small">This scheme does not require any documents.</p>'
        : `<div class="table-wrap">
               <table class="data-table">
                   <caption class="visually-hidden">Required documents</caption>
                   <thead>
                   <tr>
                       <th scope="col">Document</th>
                       <th scope="col">Requirement</th>
                       <th scope="col">Status</th>
                       <th scope="col">Version</th>
                       <th scope="col">Uploaded</th>
                       <th scope="col"><span class="visually-hidden">Actions</span></th>
                   </tr>
                   </thead>
                   <tbody>${requirementRows}${extraRows}</tbody>
               </table>
           </div>`;

    const historyHtml = documents.length === 0
        ? ""
        : `<h4 class="mt-4">All uploaded versions</h4>
           <div class="table-wrap">
               <table class="data-table">
                   <caption class="visually-hidden">Uploaded document versions</caption>
                   <thead>
                   <tr>
                       <th scope="col">Document</th>
                       <th scope="col">Version</th>
                       <th scope="col">Status</th>
                       <th scope="col">File</th>
                       <th scope="col">Uploaded</th>
                       <th scope="col">Reviewed by</th>
                       <th scope="col"><span class="visually-hidden">Actions</span></th>
                   </tr>
                   </thead>
                   <tbody>
                       ${documents.map((document) => `
                           <tr>
                               <td>
                                   <div class="table-primary">${escapeHtml(document.label)}</div>
                                   <div class="table-secondary">${document.current
                                       ? badge("Current", "info") : badge("Superseded", "neutral")}</div>
                               </td>
                               <td>v${document.versionNo}</td>
                               <td>${documentBadge(document.status)}</td>
                               <td>${escapeHtml(document.originalFilename)}
                                   <div class="table-secondary">${formatBytes(document.sizeBytes)}</div></td>
                               <td>${escapeHtml(document.uploadedByName ?? "-")}
                                   <div class="table-secondary">${formatDateTime(document.uploadedAt)}</div></td>
                               <td>${document.verifiedByName
                                   ? `${escapeHtml(document.verifiedByName)}
                                      <div class="table-secondary">${formatDateTime(document.verifiedAt)}</div>`
                                   : "-"}
                                   ${document.verificationRemarks
                                       ? `<div class="table-secondary">${escapeHtml(document.verificationRemarks)}</div>`
                                       : ""}</td>
                               <td><div class="table-actions">
                                   <a class="btn btn--secondary btn--sm"
                                      href="/api/applications/${detail.id}/documents/${document.id}/download">Download</a>
                               </div></td>
                           </tr>`).join("")}
                   </tbody>
               </table>
           </div>`;

    return `${requiredHtml}${historyHtml}`;
}

function renderDisbursement(detail) {
    const summary = detail.disbursement;
    if (!summary) {
        return "";
    }
    const records = summary.records ?? [];
    const canRecord = isDisbursementOfficer() && summary.canRecord;
    const canUpdate = isDisbursementOfficer() && detail.status !== "CLOSED";

    const summaryCards = [
        ["Entitlement", summary.entitlementConfigured
            ? formatAmount(summary.entitlementAmount) : "Not configured"],
        ["Completed", formatAmount(summary.completedAmount ?? 0)],
        ["Partial", formatAmount(summary.partialAmount ?? 0)],
        ["Pending", formatAmount(summary.pendingAmount ?? 0)],
        ["Scheduled", formatAmount(summary.scheduledAmount ?? 0)],
        ["Remaining", summary.remainingAmount === null
            || summary.remainingAmount === undefined
            ? "—" : formatAmount(summary.remainingAmount)],
        ["Instalments", summary.allowsInstallments
            ? `${summary.installmentCount ?? 0} of ${summary.maxInstallments}`
            : "Single payment"],
        ["Payment state", summary.fullyDisbursed
            ? badge("Fully disbursed", "success")
            : badge("Not fully paid", "warning")]
    ];

    const recordRows = records.length === 0
        ? `<p class="muted small">No disbursement has been recorded yet.</p>`
        : `<div class="table-wrap">
               <table class="data-table">
                   <caption class="visually-hidden">Disbursement instalments</caption>
                   <thead>
                   <tr>
                       <th scope="col">Instalment</th>
                       <th scope="col">Benefit</th>
                       <th scope="col">Amount</th>
                       <th scope="col">Date</th>
                       <th scope="col">Payment status</th>
                       <th scope="col">Reference</th>
                       <th scope="col">Recorded by</th>
                       <th scope="col"><span class="visually-hidden">Actions</span></th>
                   </tr>
                   </thead>
                   <tbody>
                   ${records.map((record) => `
                       <tr>
                           <td>
                               <div class="table-primary">#${record.installmentNo}</div>
                               <div class="table-secondary">${escapeHtml(
                                   paymentStatusLabels[record.paymentStatus] ?? record.paymentStatus)}</div>
                           </td>
                           <td>${escapeHtml(benefitTypeLabels[record.benefitType]
                               ?? record.benefitType)}</td>
                           <td>${formatAmount(record.amount)}</td>
                           <td>${formatDate(record.disbursementDate)}</td>
                           <td>${paymentBadge(record.paymentStatus)}
                               ${record.remarks
                                   ? `<div class="table-secondary">${escapeHtml(record.remarks)}</div>`
                                   : ""}</td>
                           <td>${escapeHtml(record.paymentReference ?? "—")}</td>
                           <td>${escapeHtml(record.recordedByName ?? "—")}
                               <div class="table-secondary">${formatDateTime(record.recordedAt)}</div></td>
                           <td><div class="table-actions">
                               ${canUpdate ? `<button class="btn btn--secondary btn--sm" type="button"
                                   data-disbursement-action="update" data-id="${detail.id}"
                                   data-benefit-id="${record.id}">Update</button>` : ""}
                           </div></td>
                       </tr>`).join("")}
                   </tbody>
               </table>
           </div>`;

    return `
        <div class="row row--between">
            <h3 class="mt-5">Benefit disbursement</h3>
            ${canRecord ? `<button class="btn btn--primary btn--sm" type="button"
                data-disbursement-action="record" data-id="${detail.id}">
                Record instalment #${summary.nextInstallmentNo}</button>` : ""}
        </div>
        <p class="muted small">${escapeHtml(summary.advisoryNote ?? "")}</p>
        ${summary.entitlementConfigured ? "" : `
            <div class="alert alert--warning" role="status">
                <p><strong>Entitlement not configured.</strong>
                    A scheme manager must set the fixed benefit amount before any
                    disbursement can be recorded for this scheme.</p>
            </div>`}
        <div class="grid grid--4 mt-4">
            ${summaryCards.map(([label, value]) => `
                <div class="card">
                    <p class="stat-card__label">${escapeHtml(label)}</p>
                    <p class="stat-card__value stat-card__value--small">${value}</p>
                </div>`).join("")}
        </div>
        ${recordRows}`;
}

function renderDetailActions(detail) {
    if (!elements.detailActions) {
        return;
    }

    const status = detail.status;
    const createdByMe = (detail.history ?? []).some((entry) =>
        entry.action === "CREATED" && entry.actorId === state.me.id);

    const actions = [];
    const add = (action, label, tone = "secondary") => {
        actions.push(`<button class="btn btn--${tone} btn--sm" type="button" data-action="${action}" data-id="${detail.id}">${label}</button>`);
    };

    if (status === "DRAFT" && isBeneficiary()) {
        add("submit", "Submit application", "primary");
        if (detail.scheme?.status === "ACTIVE") {
            add("edit", "Edit draft");
        }
        add("withdraw", "Withdraw", "danger");
    }
    if (status === "DRAFT" && isDeo() && createdByMe) {
        add("submit", "Submit application", "primary");
        if (detail.scheme?.status === "ACTIVE") {
            add("edit", "Edit draft");
        }
    }
    if (status === "NEEDS_CORRECTION") {
        if (isBeneficiary() || (isDeo() && createdByMe)) {
            add("resubmit", "Resubmit corrections", "primary");
            if (isBeneficiary()) {
                add("withdraw", "Withdraw", "danger");
            }
        }
    }

    if (isVerifier() && !detail.assignedVerifier
            && (status === "SUBMITTED" || status === "UNDER_VERIFICATION")) {
        add("claim-verification", "Claim for verification", "primary");
    }
    if (isVerifier() && status === "UNDER_VERIFICATION"
            && detail.assignedVerifier?.id === state.me.id) {
        add("verify", "Record verification", "primary");
    }

    if (isOfficer() && !detail.assignedOfficer
            && (status === "VERIFIED" || status === "UNDER_REVIEW")) {
        add("claim-review", "Claim for review", "primary");
    }
    if (isOfficer() && status === "UNDER_REVIEW"
            && detail.assignedOfficer?.id === state.me.id) {
        add("decide", "Record decision", "primary");
    }

    if (isDisbursementOfficer() && detail.disbursement?.canRecord) {
        add("record-disbursement", "Record disbursement", "primary");
    }

    if (isAdmin() && (status === "SUBMITTED" || status === "UNDER_VERIFICATION")) {
        add("assign-verifier", "Assign verifier");
    }
    if (isAdmin() && (status === "VERIFIED" || status === "UNDER_REVIEW")) {
        add("assign-officer", "Assign officer");
    }
    if (isAdmin() && !TERMINAL_STATUSES.has(status)) {
        add("cancel", "Cancel application", "danger");
    }
    if (isAdmin() && status !== "CLOSED"
            && (status === "DISBURSED" || TERMINAL_STATUSES.has(status))) {
        add("close", "Close application");
    }

    elements.detailActions.innerHTML = actions.join("");
}

async function refreshAfterAction(id, message) {
    toast(message, "success");
    await loadApplications();
    if (state.detailId === id && elements.detailDialog?.open) {
        await openDetail(id);
    }
}

async function runEligibilityCheck(id, button) {
    setBusy(button, true, "Checking...");
    try {
        const detail = await api.post(`/api/applications/${id}/eligibility-check`);
        state.detail = detail;
        await loadApplications();
        renderDetail(detail);
        const verdict = eligibilityLabels[detail.eligibilityResult]
            ?? detail.eligibilityResult;
        toast(`Eligibility check complete: ${verdict}.`, "success");
    } catch (error) {
        toast(apiErrorMessage(error, "The eligibility check could not be completed."),
            "danger");
    } finally {
        setBusy(button, false);
    }
}

/* ------------------------------------------------------------------ */
/* Applicant actions                                                  */
/* ------------------------------------------------------------------ */

async function loadActiveSchemes(selectedId = null) {
    if (!elements.applicationScheme) {
        return;
    }
    elements.applicationScheme.innerHTML = '<option value="">Loading active schemes…</option>';
    try {
        const schemes = await api.get("/api/schemes/active");
        const options = ['<option value="">Select a scheme…</option>'];
        for (const scheme of schemes) {
            const suffix = scheme.acceptingApplications ? "" : " — not currently accepting";
            options.push(`<option value="${scheme.id}">${escapeHtml(scheme.name)} (${escapeHtml(scheme.schemeCode)})${suffix}</option>`);
        }
        if (selectedId !== null
                && !schemes.some((scheme) => scheme.id === selectedId)) {
            options.push(`<option value="${selectedId}">Current scheme (no longer active)</option>`);
        }
        elements.applicationScheme.innerHTML = options.join("");
        if (selectedId !== null) {
            elements.applicationScheme.value = String(selectedId);
        }
    } catch (error) {
        elements.applicationScheme.innerHTML = '<option value="">Schemes could not be loaded</option>';
        toast(apiErrorMessage(error, "Active schemes could not be loaded."), "danger");
    }
}

function resetApplicationForm() {
    elements.applicationForm?.reset();
    clearFormErrors(elements.applicationForm, "application-form-alert");
    if (elements.applicationId) {
        elements.applicationId.value = "";
    }
    state.editingId = null;
    if (elements.beneficiarySearch) {
        elements.beneficiarySearch.value = "";
    }
    if (elements.applicationBeneficiary) {
        elements.applicationBeneficiary.innerHTML = '<option value="">Search and select a citizen…</option>';
    }
}

async function openCreate() {
    resetApplicationForm();
    if (elements.applicationDialogTitle) {
        elements.applicationDialogTitle.textContent = "New application";
    }
    if (elements.applicationDialogDescription) {
        elements.applicationDialogDescription.textContent = isDeo()
            ? "Select the citizen and an active scheme. The draft is recorded against your account."
            : "Select an active scheme. The application starts as a draft.";
    }
    if (elements.applicationSubmit) {
        elements.applicationSubmit.textContent = "Create draft";
    }
    if (elements.beneficiaryPicker) {
        elements.beneficiaryPicker.hidden = !isDeo();
    }

    await loadActiveSchemes();
    if (isDeo()) {
        await searchBeneficiaries();
    }
    openDialog("application-dialog");
}

async function openEdit(detail) {
    resetApplicationForm();
    state.editingId = detail.id;
    if (elements.applicationId) {
        elements.applicationId.value = String(detail.id);
    }
    if (elements.applicationDialogTitle) {
        elements.applicationDialogTitle.textContent = "Edit draft";
    }
    if (elements.applicationDialogDescription) {
        elements.applicationDialogDescription.textContent =
            "Change the scheme for this draft, then save. The citizen cannot be changed.";
    }
    if (elements.applicationSubmit) {
        elements.applicationSubmit.textContent = "Save changes";
    }
    if (elements.beneficiaryPicker) {
        elements.beneficiaryPicker.hidden = true;
    }
    await loadActiveSchemes(detail.scheme?.id ?? null);
    openDialog("application-dialog");
}

async function submitApplicationForm(event) {
    event.preventDefault();
    const form = elements.applicationForm;
    if (!form) {
        return;
    }
    clearFormErrors(form, "application-form-alert");

    const schemeId = Number(elements.applicationScheme?.value);
    if (!schemeId) {
        showFieldErrors(form, [{ field: "schemeId", message: "Select a scheme." }]);
        return;
    }

    const editingId = state.editingId;
    const beneficiaryId = isDeo() && !editingId
        ? Number(elements.applicationBeneficiary?.value) : null;
    if (isDeo() && !editingId && !beneficiaryId) {
        showFieldErrors(form, [{ field: "beneficiaryId", message: "Select the beneficiary." }]);
        return;
    }

    const payload = { schemeId };
    if (beneficiaryId) {
        payload.beneficiaryId = beneficiaryId;
    }

    setBusy(elements.applicationSubmit, true, "Saving…");
    try {
        const detail = editingId
            ? await api.put(`/api/applications/${editingId}`, payload)
            : await api.post("/api/applications", payload);
        closeDialog("application-dialog");
        toast(editingId ? "Draft updated." : "Draft created.", "success");
        await loadApplications();
        await openDetail(detail.id);
    } catch (error) {
        if (error.status === 401) {
            window.location.replace("/index.html?session=expired");
            return;
        }
        showError("application-form-alert",
            apiErrorMessage(error, "The application could not be saved."));
        showFieldErrors(form, error.fieldErrors ?? []);
    } finally {
        setBusy(elements.applicationSubmit, false);
    }
}

async function searchBeneficiaries() {
    if (!elements.applicationBeneficiary) {
        return;
    }
    const search = elements.beneficiarySearch?.value.trim() ?? "";
    const params = new URLSearchParams({ status: "ACTIVE", size: "50" });
    if (search) {
        params.set("search", search);
    }
    elements.applicationBeneficiary.innerHTML = '<option value="">Searching…</option>';
    try {
        const page = await api.get(`/api/beneficiaries?${params.toString()}`);
        const items = page.content ?? [];
        if (items.length === 0) {
            elements.applicationBeneficiary.innerHTML =
                '<option value="">No active beneficiaries match that search.</option>';
            return;
        }
        elements.applicationBeneficiary.innerHTML =
            ['<option value="">Select a citizen…</option>']
                .concat(items.map((item) =>
                    `<option value="${item.id}">${escapeHtml(item.fullName)} (${escapeHtml(item.beneficiaryCode)})</option>`))
                .join("");
    } catch (error) {
        elements.applicationBeneficiary.innerHTML =
            '<option value="">Beneficiaries could not be loaded.</option>';
        toast(apiErrorMessage(error, "Beneficiaries could not be loaded."), "danger");
    }
}

async function submitDraft(id) {
    try {
        await api.post(`/api/applications/${id}/submit`);
        await refreshAfterAction(id, "Application submitted for verification.");
    } catch (error) {
        toast(apiErrorMessage(error, "The application could not be submitted."), "danger");
    }
}

async function resubmitDraft(id) {
    try {
        await api.post(`/api/applications/${id}/resubmit`);
        await refreshAfterAction(id, "Corrections resubmitted for verification.");
    } catch (error) {
        toast(apiErrorMessage(error, "The application could not be resubmitted."), "danger");
    }
}

/* ------------------------------------------------------------------ */
/* Withdraw and cancel                                                */
/* ------------------------------------------------------------------ */

function openWithdraw(id, applicationNo) {
    if (elements.reasonId) {
        elements.reasonId.value = String(id);
    }
    if (elements.reasonMode) {
        elements.reasonMode.value = "withdraw";
    }
    if (elements.reasonTitle) {
        elements.reasonTitle.textContent = "Withdraw application";
    }
    if (elements.reasonDescription) {
        elements.reasonDescription.textContent =
            `Withdraw ${applicationNo}? The application will close and can no longer be processed.`;
    }
    if (elements.reasonLabel) {
        elements.reasonLabel.textContent = "Reason (optional)";
    }
    if (elements.reasonHint) {
        elements.reasonHint.textContent =
            "A reason is recorded on the timeline for the board's records.";
    }
    if (elements.reasonSubmit) {
        elements.reasonSubmit.textContent = "Withdraw application";
    }
    if (elements.reasonText) {
        elements.reasonText.value = "";
    }
    hideError("reason-alert");
    openDialog("reason-dialog");
}

function openCancel(id, applicationNo) {
    if (elements.reasonId) {
        elements.reasonId.value = String(id);
    }
    if (elements.reasonMode) {
        elements.reasonMode.value = "cancel";
    }
    if (elements.reasonTitle) {
        elements.reasonTitle.textContent = "Cancel application";
    }
    if (elements.reasonDescription) {
        elements.reasonDescription.textContent =
            `Cancel ${applicationNo} as an administrator. The reason is recorded and the applicant is notified.`;
    }
    if (elements.reasonLabel) {
        elements.reasonLabel.textContent = "Cancellation reason";
    }
    if (elements.reasonHint) {
        elements.reasonHint.textContent =
            "A reason of at least 10 characters is required.";
    }
    if (elements.reasonSubmit) {
        elements.reasonSubmit.textContent = "Cancel application";
    }
    if (elements.reasonText) {
        elements.reasonText.value = "";
    }
    hideError("reason-alert");
    openDialog("reason-dialog");
}

function openClose(id, applicationNo) {
    if (elements.reasonId) {
        elements.reasonId.value = String(id);
    }
    if (elements.reasonMode) {
        elements.reasonMode.value = "close";
    }
    if (elements.reasonTitle) {
        elements.reasonTitle.textContent = "Close application";
    }
    if (elements.reasonDescription) {
        elements.reasonDescription.textContent =
            `Close ${applicationNo}? Closure is final. Only fully disbursed or already `
            + `terminal applications may be closed.`;
    }
    if (elements.reasonLabel) {
        elements.reasonLabel.textContent = "Closure reason (optional)";
    }
    if (elements.reasonHint) {
        elements.reasonHint.textContent =
            "The reason, the closing administrator and the timestamp are recorded.";
    }
    if (elements.reasonSubmit) {
        elements.reasonSubmit.textContent = "Close application";
    }
    if (elements.reasonText) {
        elements.reasonText.value = "";
    }
    hideError("reason-alert");
    openDialog("reason-dialog");
}

async function submitReasonForm(event) {
    event.preventDefault();
    const id = Number(elements.reasonId?.value);
    const mode = elements.reasonMode?.value;
    const reason = elements.reasonText?.value.trim() ?? "";

    if (mode === "cancel" && reason.length < 10) {
        showError("reason-alert",
            "The cancellation reason must be at least 10 characters.");
        return;
    }

    setBusy(elements.reasonSubmit, true, "Working…");
    try {
        const payload = reason ? { reason } : {};
        if (mode === "cancel") {
            await api.post(`/api/applications/${id}/cancel`, payload);
            closeDialog("reason-dialog");
            await refreshAfterAction(id, "Application cancelled.");
        } else if (mode === "close") {
            await api.post(`/api/applications/${id}/close`, payload);
            closeDialog("reason-dialog");
            await refreshAfterAction(id, "Application closed.");
        } else {
            await api.post(`/api/applications/${id}/withdraw`, payload);
            closeDialog("reason-dialog");
            await refreshAfterAction(id, "Application withdrawn.");
        }
    } catch (error) {
        showError("reason-alert",
            apiErrorMessage(error, "The application could not be updated."));
    } finally {
        setBusy(elements.reasonSubmit, false);
    }
}

/* ------------------------------------------------------------------ */
/* Verification and review                                            */
/* ------------------------------------------------------------------ */

function openVerification(id, applicationNo) {
    if (elements.verificationId) {
        elements.verificationId.value = String(id);
    }
    if (elements.verificationSubtitle) {
        elements.verificationSubtitle.textContent = applicationNo ?? "";
    }
    if (elements.verificationOutcome) {
        elements.verificationOutcome.value = "COMPLETE";
    }
    if (elements.verificationRemarks) {
        elements.verificationRemarks.value = "";
    }
    hideError("verification-alert");
    openDialog("verification-dialog");
}

async function submitVerificationForm(event) {
    event.preventDefault();
    const id = Number(elements.verificationId?.value);
    const outcome = elements.verificationOutcome?.value;
    const remarks = elements.verificationRemarks?.value.trim() ?? "";

    if (outcome === "REQUEST_CORRECTION" && remarks.length < 10) {
        showError("verification-alert",
            "A correction request needs a reason of at least 10 characters.");
        return;
    }

    setBusy(elements.verificationSubmit, true, "Saving…");
    try {
        await api.post(`/api/applications/${id}/verification`, { outcome, remarks });
        closeDialog("verification-dialog");
        await refreshAfterAction(id, "Verification recorded.");
    } catch (error) {
        showError("verification-alert",
            apiErrorMessage(error, "The verification could not be recorded."));
    } finally {
        setBusy(elements.verificationSubmit, false);
    }
}

function openDecision(id, applicationNo) {
    if (elements.decisionId) {
        elements.decisionId.value = String(id);
    }
    if (elements.decisionSubtitle) {
        elements.decisionSubtitle.textContent = applicationNo ?? "";
    }
    if (elements.decisionOutcome) {
        elements.decisionOutcome.value = "APPROVE";
    }
    if (elements.decisionRemarks) {
        elements.decisionRemarks.value = "";
    }
    hideError("decision-alert");
    openDialog("decision-dialog");
}

async function submitDecisionForm(event) {
    event.preventDefault();
    const id = Number(elements.decisionId?.value);
    const decision = elements.decisionOutcome?.value;
    const remarks = elements.decisionRemarks?.value.trim() ?? "";

    if (decision !== "APPROVE" && remarks.length < 10) {
        showError("decision-alert",
            "A rejection or correction request needs a reason of at least 10 characters.");
        return;
    }

    setBusy(elements.decisionSubmit, true, "Saving…");
    try {
        await api.post(`/api/applications/${id}/decision`, { decision, remarks });
        closeDialog("decision-dialog");
        await refreshAfterAction(id, "Decision recorded.");
    } catch (error) {
        showError("decision-alert",
            apiErrorMessage(error, "The decision could not be recorded."));
    } finally {
        setBusy(elements.decisionSubmit, false);
    }
}

async function claimVerification(id) {
    try {
        await api.post(`/api/applications/${id}/claim-verification`);
        await refreshAfterAction(id, "Application claimed for verification.");
    } catch (error) {
        toast(apiErrorMessage(error, "The application could not be claimed."), "danger");
    }
}

async function claimReview(id) {
    try {
        await api.post(`/api/applications/${id}/claim-review`);
        await refreshAfterAction(id, "Application claimed for review.");
    } catch (error) {
        toast(apiErrorMessage(error, "The application could not be claimed."), "danger");
    }
}

/* ------------------------------------------------------------------ */
/* Administrator assignment                                           */
/* ------------------------------------------------------------------ */

async function openAssign(kind, id, applicationNo) {
    if (elements.assignId) {
        elements.assignId.value = String(id);
    }
    if (elements.assignKind) {
        elements.assignKind.value = kind;
    }
    if (elements.assignTitle) {
        elements.assignTitle.textContent = kind === "verifier"
            ? "Assign a verifier" : "Assign a scheme officer";
    }
    if (elements.assignDescription) {
        elements.assignDescription.textContent = kind === "verifier"
            ? `Assign the verification stage of ${applicationNo} to a verifier.`
            : `Assign the review stage of ${applicationNo} to a scheme officer.`;
    }
    if (elements.assignLabel) {
        elements.assignLabel.innerHTML = kind === "verifier"
            ? 'Verifier <span class="required-mark">*</span>'
            : 'Scheme officer <span class="required-mark">*</span>';
    }
    if (elements.assignUser) {
        elements.assignUser.innerHTML = '<option value="">Loading staff…</option>';
    }
    hideError("assign-alert");
    openDialog("assign-dialog");

    const role = kind === "verifier" ? "VERIFIER" : "SCHEME_OFFICER";
    try {
        const page = await api.get(`/api/users?role=${role}&status=ACTIVE&size=100`);
        const staff = page.content ?? [];
        if (staff.length === 0) {
            elements.assignUser.innerHTML =
                '<option value="">No active staff with that role.</option>';
            return;
        }
        elements.assignUser.innerHTML =
            ['<option value="">Select a staff member…</option>']
                .concat(staff.map((user) =>
                    `<option value="${user.id}">${escapeHtml(user.fullName)} (${escapeHtml(user.username)})</option>`))
                .join("");
    } catch (error) {
        elements.assignUser.innerHTML = '<option value="">Staff could not be loaded.</option>';
        showError("assign-alert",
            apiErrorMessage(error, "The staff directory could not be loaded."));
    }
}

async function submitAssignForm(event) {
    event.preventDefault();
    const id = Number(elements.assignId?.value);
    const kind = elements.assignKind?.value;
    const userId = Number(elements.assignUser?.value);
    if (!userId) {
        showError("assign-alert", "Select a staff member.");
        return;
    }

    setBusy(elements.assignSubmit, true, "Assigning…");
    try {
        const path = kind === "verifier" ? "assign-verifier" : "assign-officer";
        await api.post(`/api/applications/${id}/${path}`, { userId });
        closeDialog("assign-dialog");
        await refreshAfterAction(id, "Staff member assigned.");
    } catch (error) {
        showError("assign-alert",
            apiErrorMessage(error, "The staff member could not be assigned."));
    } finally {
        setBusy(elements.assignSubmit, false);
    }
}

/* ------------------------------------------------------------------ */
/* Documents                                                          */
/* ------------------------------------------------------------------ */

function openDocumentUpload(applicationId, documentType) {
    const detail = state.detail && state.detail.id === applicationId ? state.detail : null;
    const requirements = detail?.scheme?.requiredDocuments ?? [];
    if (!elements.documentUploadType || requirements.length === 0) {
        toast("This scheme has no configured document types to upload.", "danger");
        return;
    }
    elements.documentUploadType.innerHTML = requirements
        .map((requirement) =>
            `<option value="${requirement.documentTypeCode}">${escapeHtml(requirement.label)}${
                requirement.mandatory ? " (mandatory)" : ""}</option>`)
        .join("");
    if (documentType) {
        elements.documentUploadType.value = documentType;
    }
    const selected = requirements.find((requirement) =>
        requirement.documentTypeCode === (documentType ?? elements.documentUploadType.value));
    if (elements.documentUploadApplicationId) {
        elements.documentUploadApplicationId.value = String(applicationId);
    }
    if (elements.documentUploadDescription) {
        elements.documentUploadDescription.textContent = detail
            ? `Upload ${selected?.label ?? "a document"} for ${detail.applicationNo}.`
            : "";
    }
    if (elements.documentUploadFile) {
        elements.documentUploadFile.value = "";
    }
    hideError("document-upload-alert");
    openDialog("document-upload-dialog");
}

async function submitDocumentUpload(event) {
    event.preventDefault();
    const id = Number(elements.documentUploadApplicationId?.value);
    const documentType = elements.documentUploadType?.value;
    const file = elements.documentUploadFile?.files?.[0] ?? null;

    if (!documentType) {
        showError("document-upload-alert", "Select the document type.");
        return;
    }
    if (!file) {
        showError("document-upload-alert", "Choose a file to upload.");
        return;
    }

    const formData = new FormData();
    formData.append("documentType", documentType);
    formData.append("file", file);

    setBusy(elements.documentUploadSubmit, true, "Uploading...");
    try {
        await api.post(`/api/applications/${id}/documents`, formData);
        closeDialog("document-upload-dialog");
        await refreshAfterAction(id, "Document uploaded.");
    } catch (error) {
        showError("document-upload-alert",
            apiErrorMessage(error, "The document could not be uploaded."));
    } finally {
        setBusy(elements.documentUploadSubmit, false);
    }
}

function openDocumentReview(applicationId, documentId, decision, label) {
    if (elements.documentReviewApplicationId) {
        elements.documentReviewApplicationId.value = String(applicationId);
    }
    if (elements.documentReviewDocumentId) {
        elements.documentReviewDocumentId.value = String(documentId);
    }
    if (elements.documentReviewSubtitle) {
        elements.documentReviewSubtitle.textContent = label ?? "";
    }
    if (elements.documentReviewDecision) {
        elements.documentReviewDecision.value = decision ?? "VERIFY";
    }
    if (elements.documentReviewRemarks) {
        elements.documentReviewRemarks.value = "";
    }
    hideError("document-review-alert");
    openDialog("document-review-dialog");
}

async function submitDocumentReview(event) {
    event.preventDefault();
    const id = Number(elements.documentReviewApplicationId?.value);
    const documentId = Number(elements.documentReviewDocumentId?.value);
    const decision = elements.documentReviewDecision?.value;
    const remarks = elements.documentReviewRemarks?.value.trim() ?? "";

    if (decision === "REJECT" && remarks.length < 10) {
        showError("document-review-alert",
            "A rejection reason of at least 10 characters is required.");
        return;
    }

    setBusy(elements.documentReviewSubmit, true, "Saving...");
    try {
        await api.post(`/api/applications/${id}/documents/${documentId}/review`,
            { decision, remarks });
        closeDialog("document-review-dialog");
        await refreshAfterAction(id, "Document review saved.");
    } catch (error) {
        showError("document-review-alert",
            apiErrorMessage(error, "The document review could not be saved."));
    } finally {
        setBusy(elements.documentReviewSubmit, false);
    }
}

/* ------------------------------------------------------------------ */
/* Disbursements                                                      */
/* ------------------------------------------------------------------ */

function todayIso() {
    const now = new Date();
    const local = new Date(now.getTime() - now.getTimezoneOffset() * 60000);
    return local.toISOString().slice(0, 10);
}

function disbursementHint(summary) {
    if (!summary?.entitlementConfigured) {
        return "No fixed entitlement is configured for this scheme.";
    }
    return `Entitlement ${formatAmount(summary.entitlementAmount)} · `
        + `scheduled ${formatAmount(summary.scheduledAmount)} · `
        + `remaining ${formatAmount(summary.remainingSchedulableAmount)}.`;
}

function openDisbursementRecord(detail) {
    const summary = detail?.disbursement;
    if (!summary || !summary.canRecord) {
        toast("This application cannot accept another disbursement record.", "danger");
        return;
    }
    disbursementOriginal = null;
    const applicationId = Number(detail.id);
    if (elements.disbursementApplicationId) {
        elements.disbursementApplicationId.value = String(applicationId);
    }
    if (elements.disbursementBenefitId) {
        elements.disbursementBenefitId.value = "";
    }
    if (elements.disbursementMode) {
        elements.disbursementMode.value = "record";
    }
    if (elements.disbursementTitle) {
        elements.disbursementTitle.textContent =
            `Record instalment #${summary.nextInstallmentNo}`;
    }
    if (elements.disbursementSubtitle) {
        elements.disbursementSubtitle.textContent =
            `${detail.applicationNo} · ${detail.scheme?.name ?? ""}`;
    }
    if (elements.disbursementType) {
        elements.disbursementType.value = detail.scheme?.benefitType ?? "CASH";
    }
    if (elements.disbursementStatus) {
        elements.disbursementStatus.value = "COMPLETED";
    }
    if (elements.disbursementAmount) {
        const suggested = summary.remainingSchedulableAmount;
        elements.disbursementAmount.value = suggested === null || suggested === undefined
            ? "" : Number(suggested).toFixed(2);
    }
    if (elements.disbursementAmountHint) {
        elements.disbursementAmountHint.textContent = disbursementHint(summary);
    }
    if (elements.disbursementDate) {
        elements.disbursementDate.value = todayIso();
    }
    if (elements.disbursementReference) {
        elements.disbursementReference.value = "";
    }
    if (elements.disbursementRemarks) {
        elements.disbursementRemarks.value = "";
    }
    if (elements.disbursementSubmit) {
        elements.disbursementSubmit.textContent = "Record disbursement";
    }
    hideError("disbursement-alert");
    openDialog("disbursement-dialog");
}

function openDisbursementUpdate(detail, benefitId) {
    const summary = detail?.disbursement;
    const record = (summary?.records ?? [])
        .find((item) => Number(item.id) === Number(benefitId));
    if (!record) {
        toast("The disbursement record could not be found. Reload the application.", "danger");
        return;
    }
    disbursementOriginal = {
        benefitType: record.benefitType ?? "CASH",
        amount: Number(record.amount ?? 0).toFixed(2),
        disbursementDate: record.disbursementDate ?? "",
        paymentStatus: record.paymentStatus ?? "PENDING",
        paymentReference: record.paymentReference ?? "",
        remarks: record.remarks ?? ""
    };
    if (elements.disbursementApplicationId) {
        elements.disbursementApplicationId.value = String(detail.id);
    }
    if (elements.disbursementBenefitId) {
        elements.disbursementBenefitId.value = String(record.id);
    }
    if (elements.disbursementMode) {
        elements.disbursementMode.value = "update";
    }
    if (elements.disbursementTitle) {
        elements.disbursementTitle.textContent = `Update instalment #${record.installmentNo}`;
    }
    if (elements.disbursementSubtitle) {
        elements.disbursementSubtitle.textContent =
            `${detail.applicationNo} · ${detail.scheme?.name ?? ""}`;
    }
    if (elements.disbursementType) {
        elements.disbursementType.value = record.benefitType ?? "CASH";
    }
    if (elements.disbursementStatus) {
        elements.disbursementStatus.value = record.paymentStatus ?? "PENDING";
    }
    if (elements.disbursementAmount) {
        elements.disbursementAmount.value = Number(record.amount ?? 0).toFixed(2);
    }
    if (elements.disbursementAmountHint) {
        elements.disbursementAmountHint.textContent = disbursementHint(summary);
    }
    if (elements.disbursementDate) {
        elements.disbursementDate.value = record.disbursementDate ?? todayIso();
    }
    if (elements.disbursementReference) {
        elements.disbursementReference.value = record.paymentReference ?? "";
    }
    if (elements.disbursementRemarks) {
        elements.disbursementRemarks.value = record.remarks ?? "";
    }
    if (elements.disbursementSubmit) {
        elements.disbursementSubmit.textContent = "Save changes";
    }
    hideError("disbursement-alert");
    openDialog("disbursement-dialog");
}

async function submitDisbursementForm(event) {
    event.preventDefault();
    const mode = elements.disbursementMode?.value ?? "record";
    const applicationId = Number(elements.disbursementApplicationId?.value);
    const benefitId = Number(elements.disbursementBenefitId?.value);
    const benefitType = elements.disbursementType?.value;
    const paymentStatus = elements.disbursementStatus?.value;
    const amount = Number(elements.disbursementAmount?.value);
    const disbursementDate = elements.disbursementDate?.value;
    const paymentReference = elements.disbursementReference?.value.trim() ?? "";
    const remarks = elements.disbursementRemarks?.value.trim() ?? "";

    if (!benefitType || !paymentStatus || !disbursementDate) {
        showError("disbursement-alert", "Benefit type, payment status and date are required.");
        return;
    }
    if (!Number.isFinite(amount) || amount <= 0) {
        showError("disbursement-alert", "Enter a disbursement amount greater than zero.");
        return;
    }
    if ((paymentStatus === "COMPLETED" || paymentStatus === "PARTIAL")
            && disbursementDate > todayIso()) {
        showError("disbursement-alert",
            "A completed or partial payment cannot have a future disbursement date.");
        return;
    }

    const payload = {
        benefitType,
        amount,
        disbursementDate,
        paymentStatus,
        paymentReference,
        remarks
    };

    let requestBody = payload;
    if (mode === "update") {
        const original = disbursementOriginal;
        if (!original) {
            showError("disbursement-alert",
                "Reload the application before correcting this instalment.");
            return;
        }
        requestBody = {};
        if (benefitType !== original.benefitType) {
            requestBody.benefitType = benefitType;
        }
        if (Math.abs(amount - Number(original.amount)) > 0.0001) {
            requestBody.amount = amount;
        }
        if (disbursementDate !== original.disbursementDate) {
            requestBody.disbursementDate = disbursementDate;
        }
        if (paymentStatus !== original.paymentStatus) {
            requestBody.paymentStatus = paymentStatus;
        }
        if (paymentReference !== original.paymentReference) {
            requestBody.paymentReference = paymentReference;
        }
        if (remarks !== original.remarks) {
            requestBody.remarks = remarks;
        }
        if (Object.keys(requestBody).length === 0) {
            showError("disbursement-alert", "Change at least one value before saving.");
            return;
        }
    }

    setBusy(elements.disbursementSubmit, true, "Saving…");
    try {
        if (mode === "update") {
            await api.patch(`/api/benefits/${benefitId}`, requestBody);
        } else {
            await api.post(`/api/applications/${applicationId}/benefits`, requestBody);
        }
        closeDialog("disbursement-dialog");
        await refreshAfterAction(applicationId,
            mode === "update" ? "Disbursement updated." : "Disbursement recorded.");
    } catch (error) {
        showError("disbursement-alert",
            apiErrorMessage(error, "The disbursement could not be saved."));
    } finally {
        setBusy(elements.disbursementSubmit, false);
    }
}

/* ------------------------------------------------------------------ */
/* Action routing                                                     */
/* ------------------------------------------------------------------ */

async function dispatchAction(action, id, label) {
    switch (action) {
        case "open":
            await openDetail(id);
            break;
        case "edit": {
            const detail = await api.get(`/api/applications/${id}`);
            await openEdit(detail);
            break;
        }
        case "submit":
            await submitDraft(id);
            break;
        case "resubmit":
            await resubmitDraft(id);
            break;
        case "withdraw":
            openWithdraw(id, label ?? `application ${id}`);
            break;
        case "cancel":
            openCancel(id, label ?? `application ${id}`);
            break;
        case "verify":
            openVerification(id, label);
            break;
        case "decide":
            openDecision(id, label);
            break;
        case "record-disbursement":
            if (state.detail && state.detail.id === id) {
                openDisbursementRecord(state.detail);
            } else {
                await openDetail(id);
            }
            break;
        case "close":
            openClose(id, label ?? `application ${id}`);
            break;
        case "claim-verification":
            await claimVerification(id);
            break;
        case "claim-review":
            await claimReview(id);
            break;
        case "assign-verifier":
            await openAssign("verifier", id, label ?? `application ${id}`);
            break;
        case "assign-officer":
            await openAssign("officer", id, label ?? `application ${id}`);
            break;
        default:
            break;
    }
}

elements.tbody?.addEventListener("click", (event) => {
    const button = event.target.closest("button[data-action]");
    if (!button) {
        return;
    }
    dispatchAction(button.dataset.action, Number(button.dataset.id), button.dataset.label);
});

elements.detailActions?.addEventListener("click", (event) => {
    const button = event.target.closest("button[data-action]");
    if (!button) {
        return;
    }
    const id = Number(button.dataset.id);
    const label = state.detailId === id && elements.detailTitle
        ? elements.detailTitle.textContent : undefined;
    dispatchAction(button.dataset.action, id, label);
});

elements.detailBody?.addEventListener("click", (event) => {
    const disbursementButton = event.target.closest("button[data-disbursement-action]");
    if (disbursementButton) {
        const action = disbursementButton.dataset.disbursementAction;
        if (action === "record" && state.detail) {
            openDisbursementRecord(state.detail);
        } else if (action === "update" && state.detail) {
            openDisbursementUpdate(state.detail,
                Number(disbursementButton.dataset.benefitId));
        }
        return;
    }
    const eligibilityButton = event.target.closest("button[data-eligibility-action]");
    if (eligibilityButton) {
        if (eligibilityButton.dataset.eligibilityAction === "check") {
            runEligibilityCheck(Number(eligibilityButton.dataset.id), eligibilityButton);
        }
        return;
    }
    const button = event.target.closest("button[data-document-action]");
    if (!button) {
        return;
    }
    const id = Number(button.dataset.id);
    if (button.dataset.documentAction === "upload") {
        openDocumentUpload(id, button.dataset.type);
    } else if (button.dataset.documentAction === "review") {
        openDocumentReview(id, Number(button.dataset.documentId),
            button.dataset.decision, button.dataset.label);
    }
});

/* ------------------------------------------------------------------ */
/* Filters, paging and forms                                          */
/* ------------------------------------------------------------------ */

elements.filters?.addEventListener("submit", (event) => {
    event.preventDefault();
    state.search = elements.search?.value.trim() ?? "";
    state.status = elements.status?.value ?? "";
    state.page = 0;
    loadApplications();
});

elements.reset?.addEventListener("click", () => {
    elements.filters?.reset();
    state.search = "";
    state.status = "";
    state.page = 0;
    loadApplications();
});

elements.prev?.addEventListener("click", () => {
    if (state.page > 0) {
        state.page -= 1;
        loadApplications();
    }
});

elements.next?.addEventListener("click", () => {
    if (state.page + 1 < state.totalPages) {
        state.page += 1;
        loadApplications();
    }
});

elements.newButton?.addEventListener("click", openCreate);
elements.beneficiarySearchButton?.addEventListener("click", searchBeneficiaries);
elements.beneficiarySearch?.addEventListener("keydown", (event) => {
    if (event.key === "Enter") {
        event.preventDefault();
        searchBeneficiaries();
    }
});

elements.applicationForm?.addEventListener("submit", submitApplicationForm);
elements.verificationForm?.addEventListener("submit", submitVerificationForm);
elements.decisionForm?.addEventListener("submit", submitDecisionForm);
elements.reasonForm?.addEventListener("submit", submitReasonForm);
elements.assignForm?.addEventListener("submit", submitAssignForm);
elements.documentUploadForm?.addEventListener("submit", submitDocumentUpload);
elements.documentReviewForm?.addEventListener("submit", submitDocumentReview);
elements.disbursementForm?.addEventListener("submit", submitDisbursementForm);

/* ------------------------------------------------------------------ */
/* Start-up                                                           */
/* ------------------------------------------------------------------ */

async function initialise() {
    state.me = await initShell({ pageTitle: "Applications", activePath: PAGE_PATH });
    if (!state.me) {
        return;
    }
    state.roles = state.me.roles ?? [];

    const canCreate = isBeneficiary() || isDeo();
    if (elements.newButton) {
        elements.newButton.hidden = !canCreate;
    }
    if (elements.intro && isVerifier()) {
        elements.intro.textContent = "Your verification queue shows submitted applications, "
            + "including any already assigned to you. Claim an application to begin verification.";
    } else if (elements.intro && isOfficer()) {
        elements.intro.textContent = "Your review queue shows verified applications, including any "
            + "already assigned to you. Claim an application to record a decision.";
    } else if (elements.intro && has("DISBURSEMENT_OFFICER")) {
        elements.intro.textContent = "Approved applications that are ready for disbursement are shown here.";
    } else if (elements.intro && isAdmin()) {
        elements.intro.textContent = "All applications are visible. You can assign verifiers and "
            + "scheme officers, and cancel applications with a recorded reason.";
    }

    await loadApplications();
}

initialise();
