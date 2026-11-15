import { api, ApiError } from "../core/api.js";
import { initShell } from "../core/shell.js";
import { escapeHtml, formatDateTime, setBusy, showFieldErrors, toast } from "../core/ui.js";

const state = {
    me: null,
    canConfigure: false,
    canAdminister: false,
    fullVisibility: false,
    items: [],
    page: 0,
    size: 20,
    search: "",
    status: "",
    totalPages: 0,
    totalElements: 0
};

const elements = {
    alert: document.getElementById("schemes-alert"),
    filters: document.getElementById("scheme-filters"),
    search: document.getElementById("scheme-search"),
    status: document.getElementById("scheme-status"),
    statusField: document.getElementById("status-filter-field"),
    reset: document.getElementById("reset-filters"),
    count: document.getElementById("schemes-count"),
    loading: document.getElementById("schemes-loading"),
    empty: document.getElementById("schemes-empty"),
    tableWrap: document.getElementById("schemes-table-wrap"),
    tbody: document.getElementById("schemes-tbody"),
    prev: document.getElementById("prev-page"),
    next: document.getElementById("next-page"),
    pageInfo: document.getElementById("page-info"),
    newButton: document.getElementById("new-scheme-button")
};

const statusLabels = { DRAFT: "Draft", ACTIVE: "Active", INACTIVE: "Inactive" };
const statusTones = { DRAFT: "warning", ACTIVE: "success", INACTIVE: "neutral" };
const benefitLabels = {
    CASH: "Cash",
    KIT: "Kit",
    SERVICE: "Service",
    SCHOLARSHIP: "Scholarship"
};
const fieldLabels = {
    AGE: "Age",
    ANNUAL_INCOME: "Annual income",
    GENDER: "Gender",
    CATEGORY: "Social category",
    STATE: "State",
    DISTRICT: "District",
    OCCUPATION: "Occupation"
};
const operatorLabels = {
    EQ: "equals",
    NEQ: "not equals",
    GT: "greater than",
    GTE: "greater than or equal",
    LT: "less than",
    LTE: "less than or equal",
    IN: "in list",
    BETWEEN: "between"
};
const documentLabels = {
    IDENTITY_PROOF: "Identity proof",
    INCOME_CERTIFICATE: "Income certificate",
    RESIDENCE_PROOF: "Residence proof",
    BANK_PASSBOOK: "Bank passbook",
    PHOTO: "Photograph",
    DISABILITY_CERTIFICATE: "Disability certificate",
    STUDENT_PROOF: "Student proof",
    LAND_RECORD: "Land record",
    OTHER: "Other"
};

/* ------------------------------------------------------------------ */
/* Dialog helpers                                                     */
/* ------------------------------------------------------------------ */

function openDialog(id) {
    const dialog = document.getElementById(id);
    if (!dialog) {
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
    if (typeof dialog.close === "function") {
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
    if (error instanceof ApiError && error.fieldErrors.length > 0) {
        return error.fieldErrors.map((item) => item.message).join(" ");
    }
    return error?.message || fallback;
}

/* ------------------------------------------------------------------ */
/* Catalogue                                                          */
/* ------------------------------------------------------------------ */

async function loadSchemes() {
    hideError("schemes-alert");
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
    if (state.status && state.fullVisibility) {
        params.set("status", state.status);
    }

    try {
        const page = await api.get(`/api/schemes?${params.toString()}`);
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
        showError("schemes-alert", error?.message || "The scheme catalogue could not be loaded.");
        if (elements.count) {
            elements.count.textContent = "Schemes could not be loaded.";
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
            ? "No schemes found."
            : `${state.totalElements} scheme${state.totalElements === 1 ? "" : "s"} found.`;
    }
    if (!hasItems || !elements.tbody) {
        if (elements.tbody) {
            elements.tbody.innerHTML = "";
        }
        return;
    }

    elements.tbody.innerHTML = state.items.map((item) => {
        const actions = [
            `<button class="btn btn--secondary btn--sm" type="button" data-action="view" data-id="${item.id}">View</button>`
        ];
        if (state.canConfigure) {
            actions.push(`<button class="btn btn--secondary btn--sm" type="button" data-action="edit" data-id="${item.id}">Edit</button>`);
            actions.push(`<button class="btn btn--secondary btn--sm" type="button" data-action="rules" data-id="${item.id}">Conditions</button>`);
            actions.push(`<button class="btn btn--secondary btn--sm" type="button" data-action="documents" data-id="${item.id}">Documents</button>`);
        }
        if (state.canAdminister) {
            actions.push(`<button class="btn btn--secondary btn--sm" type="button" data-action="status" data-id="${item.id}">Status</button>`);
        }

        const window = item.applicationOpenFrom || item.applicationOpenTo
            ? `${item.applicationOpenFrom ? formatDate(item.applicationOpenFrom) : "Open"} – ${item.applicationOpenTo ? formatDate(item.applicationOpenTo) : "No close date"}`
            : "Always open while active";
        const installments = item.allowsInstallments
            ? `Up to ${item.maxInstallments}`
            : "Single payment";

        return `
            <tr>
                <td>
                    <div class="table-primary">${escapeHtml(item.name)}</div>
                    <div class="table-secondary">${escapeHtml(item.schemeCode)}</div>
                </td>
                <td>
                    <div>${escapeHtml(benefitLabels[item.benefitType] ?? item.benefitType)}</div>
                    <div class="table-secondary">${item.defaultBenefitAmount === null
                        ? "Amount set per case"
                        : `₹${formatAmount(item.defaultBenefitAmount)}`}</div>
                </td>
                <td>${escapeHtml(window)}</td>
                <td>${escapeHtml(installments)}</td>
                <td>
                    <span class="badge badge--${statusTones[item.status] ?? "neutral"}">
                        ${escapeHtml(statusLabels[item.status] ?? item.status)}
                    </span>
                </td>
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

function formatAmount(value) {
    if (value === null || value === undefined) {
        return "—";
    }
    return Number(value).toLocaleString(undefined, { maximumFractionDigits: 2 });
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

/* ------------------------------------------------------------------ */
/* Detail                                                             */
/* ------------------------------------------------------------------ */

async function viewScheme(id) {
    try {
        const scheme = await api.get(`/api/schemes/${id}`);
        const rules = scheme.eligibilityRules ?? [];
        const documents = scheme.requiredDocuments ?? [];
        const details = [
            ["Scheme code", scheme.schemeCode],
            ["Benefit type", benefitLabels[scheme.benefitType] ?? scheme.benefitType],
            ["Fixed amount", scheme.defaultBenefitAmount === null
                ? "Set per case"
                : `₹${formatAmount(scheme.defaultBenefitAmount)}`],
            ["Instalments", scheme.allowsInstallments
                ? `Up to ${scheme.maxInstallments}`
                : "Single payment"],
            ["Application window", scheme.applicationOpenFrom || scheme.applicationOpenTo
                ? `${scheme.applicationOpenFrom ? formatDate(scheme.applicationOpenFrom) : "Open"} – ${scheme.applicationOpenTo ? formatDate(scheme.applicationOpenTo) : "No close date"}`
                : "Always open while active"],
            ["Accepting applications", scheme.acceptingApplications
                ? "Yes, applications are open"
                : "No, not currently accepting applications"],
            ["Created by", scheme.createdByName || "System"],
            ["Last updated", formatDateTime(scheme.updatedAt)]
        ];

        document.getElementById("detail-dialog-title").textContent = scheme.name;
        document.getElementById("detail-dialog-subtitle").textContent =
            `${scheme.schemeCode} · ${statusLabels[scheme.status] ?? scheme.status}`;

        const rulesHtml = rules.length === 0
            ? '<p class="muted small">No automated conditions are configured.</p>'
            : `<div class="table-wrap">
                   <table class="data-table">
                       <caption class="visually-hidden">Eligibility conditions</caption>
                       <thead><tr><th scope="col">Order</th><th scope="col">Condition</th><th scope="col">Message</th><th scope="col">Active</th></tr></thead>
                       <tbody>
                       ${rules.map((rule) => `
                           <tr>
                               <td>${rule.displayOrder}</td>
                               <td>${escapeHtml(fieldLabels[rule.fieldCode] ?? rule.fieldCode)}
                                   ${escapeHtml(operatorLabels[rule.operator] ?? rule.operator)}
                                   ${escapeHtml(rule.value1)}${rule.value2 ? ` and ${escapeHtml(rule.value2)}` : ""}</td>
                               <td>${escapeHtml(rule.failureMessage)}</td>
                               <td>${rule.active ? "Yes" : "No"}</td>
                           </tr>`).join("")}
                       </tbody>
                   </table>
               </div>`;

        const documentsHtml = documents.length === 0
            ? '<p class="muted small">No documents are required.</p>'
            : `<div class="table-wrap">
                   <table class="data-table">
                       <caption class="visually-hidden">Required documents</caption>
                       <thead><tr><th scope="col">Order</th><th scope="col">Document</th><th scope="col">Mandatory</th></tr></thead>
                       <tbody>
                       ${documents.map((document) => `
                           <tr>
                               <td>${document.displayOrder}</td>
                               <td><div class="table-primary">${escapeHtml(document.label)}</div>
                                   <div class="table-secondary">${escapeHtml(documentLabels[document.documentTypeCode] ?? document.documentTypeCode)}</div></td>
                               <td>${document.mandatory ? "Yes" : "No"}</td>
                           </tr>`).join("")}
                       </tbody>
                   </table>
               </div>`;

        document.getElementById("detail-dialog-body").innerHTML = `
            <p>${escapeHtml(scheme.description)}</p>
            <dl class="detail-list">
                ${details.map(([label, value]) => `
                    <div class="detail-row">
                        <dt>${escapeHtml(label)}</dt>
                        <dd>${escapeHtml(value)}</dd>
                    </div>`).join("")}
            </dl>
            <h3 class="mt-5">Eligibility criteria summary</h3>
            <p>${escapeHtml(scheme.eligibilityCriteria)}</p>
            <h3 class="mt-4">Benefit details</h3>
            <p>${escapeHtml(scheme.benefitDetails)}</p>
            <h3 class="mt-5">Automated conditions</h3>
            ${rulesHtml}
            <p class="muted small">These conditions are evaluated when an application is
                created or re-checked. The automated result is advisory only; a scheme
                officer still records the official decision.</p>
            <h3 class="mt-5">Required documents</h3>
            ${documentsHtml}`;
        openDialog("detail-dialog");
    } catch (error) {
        toast(error?.message || "The scheme could not be loaded.", "danger");
    }
}

/* ------------------------------------------------------------------ */
/* Create and edit                                                    */
/* ------------------------------------------------------------------ */

function resetForm() {
    const form = document.getElementById("scheme-form");
    form.reset();
    document.getElementById("scheme-id").value = "";
    document.getElementById("scheme-max-installments").value = "1";
    clearFormErrors(form, "scheme-form-alert");
}

function openCreate() {
    resetForm();
    document.getElementById("scheme-dialog-title").textContent = "New scheme";
    document.getElementById("scheme-dialog-description").textContent =
        "The scheme code is generated automatically and the scheme starts as a draft.";
    document.getElementById("scheme-submit").textContent = "Create scheme";
    openDialog("scheme-dialog");
    document.getElementById("scheme-name").focus();
}

async function openEdit(id) {
    try {
        const scheme = await api.get(`/api/schemes/${id}`);
        resetForm();
        document.getElementById("scheme-id").value = scheme.id;
        setValue("scheme-name", scheme.name);
        setValue("scheme-benefit-type", scheme.benefitType);
        setValue("scheme-amount", scheme.defaultBenefitAmount);
        setValue("scheme-description", scheme.description);
        setValue("scheme-eligibility", scheme.eligibilityCriteria);
        setValue("scheme-benefit-details", scheme.benefitDetails);
        setValue("scheme-open-from", scheme.applicationOpenFrom);
        setValue("scheme-open-to", scheme.applicationOpenTo);
        setValue("scheme-max-installments", scheme.maxInstallments);
        setValue("scheme-allows-installments", String(scheme.allowsInstallments));
        document.getElementById("scheme-dialog-title").textContent = "Edit scheme";
        document.getElementById("scheme-dialog-description").textContent =
            `Update ${scheme.schemeCode}. Status is managed separately.`;
        document.getElementById("scheme-submit").textContent = "Save changes";
        openDialog("scheme-dialog");
        document.getElementById("scheme-name").focus();
    } catch (error) {
        toast(error?.message || "The scheme could not be loaded.", "danger");
    }
}

function setValue(id, value) {
    const element = document.getElementById(id);
    if (element) {
        element.value = value ?? "";
    }
}

document.getElementById("scheme-form")?.addEventListener("submit", async (event) => {
    event.preventDefault();
    const form = event.currentTarget;
    if (!form.reportValidity()) {
        return;
    }
    clearFormErrors(form, "scheme-form-alert");

    const id = document.getElementById("scheme-id").value;
    const allowsInstallments =
        document.getElementById("scheme-allows-installments").value === "true";
    const amount = document.getElementById("scheme-amount").value.trim();
    const payload = {
        name: document.getElementById("scheme-name").value.trim(),
        description: document.getElementById("scheme-description").value.trim(),
        eligibilityCriteria: document.getElementById("scheme-eligibility").value.trim(),
        benefitDetails: document.getElementById("scheme-benefit-details").value.trim(),
        benefitType: document.getElementById("scheme-benefit-type").value,
        defaultBenefitAmount: amount === "" ? null : amount,
        allowsInstallments,
        maxInstallments: Number(document.getElementById("scheme-max-installments").value || 1),
        applicationOpenFrom: document.getElementById("scheme-open-from").value || null,
        applicationOpenTo: document.getElementById("scheme-open-to").value || null
    };

    const submit = document.getElementById("scheme-submit");
    setBusy(submit, true, id ? "Saving…" : "Creating…");
    try {
        if (id) {
            await api.put(`/api/schemes/${id}`, payload);
            toast("Scheme updated.", "success");
        } else {
            const created = await api.post("/api/schemes", payload);
            toast(`Scheme ${created.schemeCode} created as a draft.`, "success");
        }
        closeDialog("scheme-dialog");
        await loadSchemes();
    } catch (error) {
        if (error instanceof ApiError && error.fieldErrors.length > 0) {
            showFieldErrors(form, error.fieldErrors);
        }
        showError("scheme-form-alert", apiErrorMessage(error, "The scheme could not be saved."));
    } finally {
        setBusy(submit, false);
    }
});

/* ------------------------------------------------------------------ */
/* Status                                                             */
/* ------------------------------------------------------------------ */

async function openStatus(id) {
    try {
        const scheme = await api.get(`/api/schemes/${id}`);
        document.getElementById("status-scheme-id").value = scheme.id;
        document.getElementById("status-scheme-name").textContent =
            `${scheme.name} (${scheme.schemeCode})`;
        document.getElementById("status-select").value = scheme.status;
        clearFormErrors(document.getElementById("status-form"), "status-alert");
        openDialog("status-dialog");
    } catch (error) {
        toast(error?.message || "The scheme could not be loaded.", "danger");
    }
}

document.getElementById("status-form")?.addEventListener("submit", async (event) => {
    event.preventDefault();
    const form = event.currentTarget;
    const id = document.getElementById("status-scheme-id").value;
    const status = document.getElementById("status-select").value;
    clearFormErrors(form, "status-alert");

    const submit = document.getElementById("status-submit");
    setBusy(submit, true, "Updating…");
    try {
        await api.patch(`/api/schemes/${id}/status`, { status });
        toast(`Scheme status changed to ${statusLabels[status] ?? status}.`, "success");
        closeDialog("status-dialog");
        await loadSchemes();
    } catch (error) {
        showError("status-alert", apiErrorMessage(error, "The status could not be changed."));
    } finally {
        setBusy(submit, false);
    }
});

/* ------------------------------------------------------------------ */
/* Eligibility rules                                                  */
/* ------------------------------------------------------------------ */

function addRuleRow(rule = {}) {
    const template = document.getElementById("rule-row-template");
    const container = document.getElementById("rules-container");
    if (!template || !container) {
        return;
    }
    const node = template.content.firstElementChild.cloneNode(true);
    node.querySelector("[data-rule-field]").value = rule.fieldCode ?? "AGE";
    node.querySelector("[data-rule-operator]").value = rule.operator ?? "GTE";
    node.querySelector("[data-rule-value1]").value = rule.value1 ?? "";
    node.querySelector("[data-rule-value2]").value = rule.value2 ?? "";
    node.querySelector("[data-rule-order]").value = rule.displayOrder ?? container.children.length + 1;
    node.querySelector("[data-rule-active]").value = String(rule.active ?? true);
    node.querySelector("[data-rule-message]").value = rule.failureMessage ?? "";
    container.appendChild(node);
}

async function openRules(id) {
    try {
        const scheme = await api.get(`/api/schemes/${id}`);
        document.getElementById("rules-scheme-name").textContent =
            `${scheme.name} (${scheme.schemeCode})`;
        const container = document.getElementById("rules-container");
        container.innerHTML = "";
        for (const rule of scheme.eligibilityRules ?? []) {
            addRuleRow(rule);
        }
        document.getElementById("rules-form").dataset.schemeId = String(scheme.id);
        clearFormErrors(document.getElementById("rules-form"), "rules-alert");
        openDialog("rules-dialog");
    } catch (error) {
        toast(error?.message || "The scheme could not be loaded.", "danger");
    }
}

function collectRules() {
    return Array.from(document.querySelectorAll("[data-rule-row]")).map((row, index) => ({
        fieldCode: row.querySelector("[data-rule-field]").value,
        operator: row.querySelector("[data-rule-operator]").value,
        value1: row.querySelector("[data-rule-value1]").value.trim(),
        value2: row.querySelector("[data-rule-value2]").value.trim() || null,
        failureMessage: row.querySelector("[data-rule-message]").value.trim(),
        displayOrder: Number(row.querySelector("[data-rule-order]").value || index + 1),
        active: row.querySelector("[data-rule-active]").value === "true"
    }));
}

document.getElementById("add-rule-button")?.addEventListener("click", () => addRuleRow());

document.getElementById("rules-container")?.addEventListener("click", (event) => {
    const button = event.target.closest("[data-remove-rule]");
    if (button) {
        button.closest("[data-rule-row]").remove();
    }
});

document.getElementById("rules-form")?.addEventListener("submit", async (event) => {
    event.preventDefault();
    const form = event.currentTarget;
    const id = form.dataset.schemeId;
    const rules = collectRules();
    const incomplete = rules.some((rule) => !rule.value1 || !rule.failureMessage);
    if (incomplete) {
        showError("rules-alert", "Every condition needs a value and a failure message.");
        return;
    }

    const submit = document.getElementById("rules-submit");
    setBusy(submit, true, "Saving…");
    try {
        await api.put(`/api/schemes/${id}/eligibility-rules`, { rules });
        toast("Eligibility conditions saved.", "success");
        closeDialog("rules-dialog");
        await loadSchemes();
    } catch (error) {
        showError("rules-alert", apiErrorMessage(error, "The conditions could not be saved."));
    } finally {
        setBusy(submit, false);
    }
});

/* ------------------------------------------------------------------ */
/* Required documents                                                 */
/* ------------------------------------------------------------------ */

function addDocumentRow(document = {}) {
    const template = document.getElementById("document-row-template");
    const container = document.getElementById("documents-container");
    if (!template || !container) {
        return;
    }
    const node = template.content.firstElementChild.cloneNode(true);
    node.querySelector("[data-document-type]").value = document.documentTypeCode ?? "IDENTITY_PROOF";
    node.querySelector("[data-document-label]").value = document.label ?? "";
    node.querySelector("[data-document-mandatory]").value = String(document.mandatory ?? true);
    node.querySelector("[data-document-order]").value =
        document.displayOrder ?? container.children.length + 1;
    container.appendChild(node);
}

async function openDocuments(id) {
    try {
        const scheme = await api.get(`/api/schemes/${id}`);
        document.getElementById("documents-scheme-name").textContent =
            `${scheme.name} (${scheme.schemeCode})`;
        const container = document.getElementById("documents-container");
        container.innerHTML = "";
        for (const document of scheme.requiredDocuments ?? []) {
            addDocumentRow(document);
        }
        document.getElementById("documents-form").dataset.schemeId = String(scheme.id);
        clearFormErrors(document.getElementById("documents-form"), "documents-alert");
        openDialog("documents-dialog");
    } catch (error) {
        toast(error?.message || "The scheme could not be loaded.", "danger");
    }
}

function collectDocuments() {
    return Array.from(document.querySelectorAll("[data-document-row]")).map((row, index) => ({
        documentTypeCode: row.querySelector("[data-document-type]").value,
        label: row.querySelector("[data-document-label]").value.trim(),
        mandatory: row.querySelector("[data-document-mandatory]").value === "true",
        displayOrder: Number(row.querySelector("[data-document-order]").value || index + 1)
    }));
}

document.getElementById("add-document-button")
    ?.addEventListener("click", () => addDocumentRow());

document.getElementById("documents-container")?.addEventListener("click", (event) => {
    const button = event.target.closest("[data-remove-document]");
    if (button) {
        button.closest("[data-document-row]").remove();
    }
});

document.getElementById("documents-form")?.addEventListener("submit", async (event) => {
    event.preventDefault();
    const form = event.currentTarget;
    const id = form.dataset.schemeId;
    const documents = collectDocuments();
    if (documents.some((document) => !document.label)) {
        showError("documents-alert", "Every document needs a label.");
        return;
    }

    const submit = document.getElementById("documents-submit");
    setBusy(submit, true, "Saving…");
    try {
        await api.put(`/api/schemes/${id}/required-documents`, { documents });
        toast("Required documents saved.", "success");
        closeDialog("documents-dialog");
        await loadSchemes();
    } catch (error) {
        showError("documents-alert",
            apiErrorMessage(error, "The document requirements could not be saved."));
    } finally {
        setBusy(submit, false);
    }
});

/* ------------------------------------------------------------------ */
/* Table events and filters                                           */
/* ------------------------------------------------------------------ */

elements.tbody?.addEventListener("click", (event) => {
    const button = event.target.closest("button[data-action]");
    if (!button) {
        return;
    }
    const id = Number(button.dataset.id);
    switch (button.dataset.action) {
        case "view":
            viewScheme(id);
            break;
        case "edit":
            openEdit(id);
            break;
        case "rules":
            openRules(id);
            break;
        case "documents":
            openDocuments(id);
            break;
        case "status":
            openStatus(id);
            break;
        default:
            break;
    }
});

elements.filters?.addEventListener("submit", (event) => {
    event.preventDefault();
    state.search = elements.search?.value.trim() ?? "";
    state.status = state.fullVisibility ? (elements.status?.value ?? "") : "";
    state.page = 0;
    loadSchemes();
});

elements.reset?.addEventListener("click", () => {
    elements.filters.reset();
    state.search = "";
    state.status = "";
    state.page = 0;
    loadSchemes();
});

elements.prev?.addEventListener("click", () => {
    if (state.page > 0) {
        state.page -= 1;
        loadSchemes();
    }
});

elements.next?.addEventListener("click", () => {
    if (state.page + 1 < state.totalPages) {
        state.page += 1;
        loadSchemes();
    }
});

elements.newButton?.addEventListener("click", openCreate);

/* ------------------------------------------------------------------ */
/* Start-up                                                           */
/* ------------------------------------------------------------------ */

async function initialise() {
    state.me = await initShell({
        pageTitle: "Schemes",
        activePath: "/pages/shared/schemes.html"
    });
    if (!state.me) {
        return;
    }

    const roles = state.me.roles ?? [];
    state.canConfigure = roles.includes("ADMINISTRATOR") || roles.includes("SCHEME_OFFICER");
    state.canAdminister = roles.includes("ADMINISTRATOR");
    state.fullVisibility = state.canConfigure || roles.includes("REPORT_OFFICER");

    if (elements.newButton) {
        elements.newButton.hidden = !state.canConfigure;
    }
    if (elements.statusField) {
        elements.statusField.hidden = !state.fullVisibility;
    }

    await loadSchemes();
}

initialise();