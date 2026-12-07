/* ==========================================================================
   reports.js — Filterable registers, chart aggregates and CSV export.
   All figures come from /api/reports and reflect live database state.
   ========================================================================== */

import { initShell } from "../core/shell.js";
import { api } from "../core/api.js";
import { setBusy, toast } from "../core/ui.js";

const el = {
    loading: document.getElementById("loading"),
    error: document.getElementById("error-alert"),
    filterCard: document.getElementById("filter-card"),
    filterForm: document.getElementById("filter-form"),
    from: document.getElementById("filter-from"),
    to: document.getElementById("filter-to"),
    scheme: document.getElementById("filter-scheme"),
    status: document.getElementById("filter-status"),
    search: document.getElementById("filter-search"),
    reset: document.getElementById("reset-btn"),
    refresh: document.getElementById("refresh-btn"),
    kpiGrid: document.getElementById("kpi-grid"),
    kpiBeneficiaries: document.getElementById("kpi-beneficiaries"),
    kpiBeneficiariesSub: document.getElementById("kpi-beneficiaries-sub"),
    kpiSchemes: document.getElementById("kpi-schemes"),
    kpiSchemesSub: document.getElementById("kpi-schemes-sub"),
    kpiApplications: document.getElementById("kpi-applications"),
    kpiApplicationsSub: document.getElementById("kpi-applications-sub"),
    kpiDisbursedAmt: document.getElementById("kpi-disbursed-amt"),
    aggregates: document.getElementById("aggregate-grid"),
    statusChart: document.getElementById("status-chart-wrapper"),
    disbursementChart: document.getElementById("disbursement-chart-wrapper"),
    registerCard: document.getElementById("register-card"),
    registerTitle: document.getElementById("register-title"),
    registerSubtitle: document.getElementById("register-subtitle"),
    tabBar: document.getElementById("tab-bar"),
    registerLoading: document.getElementById("register-loading"),
    registerError: document.getElementById("register-error"),
    tableWrapper: document.getElementById("table-wrapper"),
    tableHead: document.getElementById("register-head"),
    tableBody: document.getElementById("register-body"),
    empty: document.getElementById("register-empty"),
    pagination: document.getElementById("pagination"),
    prev: document.getElementById("prev-btn"),
    next: document.getElementById("next-btn"),
    pageInfo: document.getElementById("page-info"),
    exportBtn: document.getElementById("export-btn"),
    exportNote: document.getElementById("export-note")
};

const APPLICATION_STATUSES = {
    DRAFT: "Draft", SUBMITTED: "Submitted", UNDER_VERIFICATION: "Under verification",
    NEEDS_CORRECTION: "Needs correction", VERIFIED: "Verified", UNDER_REVIEW: "Under review",
    APPROVED: "Approved", REJECTED: "Rejected", PENDING_DISBURSEMENT: "Pending disbursement",
    PARTIALLY_DISBURSED: "Partially disbursed", DISBURSED: "Disbursed",
    WITHDRAWN: "Withdrawn", CANCELLED: "Cancelled", CLOSED: "Closed"
};
const BENEFICIARY_STATUSES = { ACTIVE: "Active", INACTIVE: "Inactive" };
const SCHEME_STATUSES = { DRAFT: "Draft", ACTIVE: "Active", INACTIVE: "Inactive" };
const PAYMENT_STATUSES = {
    PENDING: "Pending", PARTIAL: "Partial", COMPLETED: "Completed", FAILED: "Failed"
};

const state = {
    roles: [],
    isGlobal: false,
    canDisbursement: false,
    tabs: [],
    active: null,
    page: 0,
    size: 20,
    totalPages: 0,
    schemes: []
};

/* ------------------------------------------------------------------ */
/* Start-up                                                            */
/* ------------------------------------------------------------------ */

async function init() {
    const me = await initShell({
        pageTitle: "Reports & Analytics",
        activePath: "/pages/shared/reports.html"
    });
    if (!me) return;

    state.roles = me.roles ?? [];
    state.isGlobal = state.roles.includes("ADMINISTRATOR") || state.roles.includes("REPORT_OFFICER");
    state.canDisbursement = state.roles.includes("DISBURSEMENT_OFFICER");

    state.tabs = [
        { code: "applications", label: "Applications" },
        ...(state.isGlobal ? [{ code: "beneficiaries", label: "Beneficiaries" }] : []),
        ...(state.isGlobal ? [{ code: "schemes", label: "Schemes" }] : []),
        ...((state.isGlobal || state.canDisbursement)
            ? [{ code: "disbursements", label: "Disbursements" }] : [])
    ];

    if (state.tabs.length === 0) {
        el.loading.hidden = true;
        el.error.textContent = "Your role does not permit report access.";
        el.error.hidden = false;
        return;
    }

    el.filterCard.hidden = false;
    el.registerCard.hidden = false;
    el.exportBtn.hidden = !state.isGlobal;
    el.exportNote.hidden = !state.isGlobal;
    el.loading.hidden = true;

    renderTabs();
    await loadSchemes();
    if (state.isGlobal) {
        await loadAggregates();
    }
    await selectTab(state.tabs[0].code);
}

function renderTabs() {
    el.tabBar.innerHTML = state.tabs.map(tab => `
        <button class="tab-button" type="button" role="tab" data-tab="${tab.code}"
                aria-selected="${tab.code === state.active}">${esc(tab.label)}</button>
    `).join("");

    el.tabBar.querySelectorAll(".tab-button").forEach(button => {
        button.addEventListener("click", () => selectTab(button.getAttribute("data-tab")));
    });
}

async function selectTab(code) {
    state.active = code;
    state.page = 0;
    el.tabBar.querySelectorAll(".tab-button").forEach(button => {
        button.setAttribute("aria-selected", String(button.getAttribute("data-tab") === code));
    });
    updateStatusOptions();
    updateFilterVisibility();
    updateRegisterHeading();
    await loadRegister();
}

/* ------------------------------------------------------------------ */
/* Filters                                                             */
/* ------------------------------------------------------------------ */

function updateStatusOptions() {
    const map = statusesFor(state.active);
    const previous = el.status.value;
    el.status.innerHTML = `<option value="">All statuses</option>`
        + Object.entries(map).map(([value, label]) =>
            `<option value="${value}">${esc(label)}</option>`).join("");
    el.status.value = Object.prototype.hasOwnProperty.call(map, previous) ? previous : "";
}

function statusesFor(tab) {
    if (tab === "beneficiaries") return BENEFICIARY_STATUSES;
    if (tab === "schemes") return SCHEME_STATUSES;
    if (tab === "disbursements") return PAYMENT_STATUSES;
    return APPLICATION_STATUSES;
}

function updateFilterVisibility() {
    const schemeRelevant = state.active === "applications" || state.active === "disbursements";
    el.scheme.closest(".field").hidden = !schemeRelevant;
}

function updateRegisterHeading() {
    const headings = {
        applications: ["Application register", "One row per application, scoped to your role."],
        beneficiaries: ["Beneficiary register", "Citizen records registered in the system."],
        schemes: ["Scheme performance", "Application and disbursement outcomes per scheme."],
        disbursements: ["Disbursement register", "Recorded instalments and their payment status."]
    };
    const [title, subtitle] = headings[state.active] ?? ["Report", ""];
    el.registerTitle.textContent = title;
    el.registerSubtitle.textContent = subtitle;
}

async function loadSchemes() {
    try {
        const data = await api.get("/api/schemes?page=0&size=100");
        state.schemes = data.content ?? [];
        el.scheme.innerHTML = `<option value="">All schemes</option>`
            + state.schemes.map(scheme =>
                `<option value="${scheme.id}">${esc(scheme.schemeCode)} — ${esc(scheme.name)}</option>`
            ).join("");
    } catch {
        /* The register still works without the optional scheme filter. */
    }
}

function filterParams(includePaging) {
    const params = new URLSearchParams();
    if (el.from.value) params.set("from", el.from.value);
    if (el.to.value) params.set("to", el.to.value);
    if (el.search.value.trim()) params.set("search", el.search.value.trim());
    if (el.status.value) params.set("status", el.status.value);
    if ((state.active === "applications" || state.active === "disbursements") && el.scheme.value) {
        params.set("schemeId", el.scheme.value);
    }
    if (includePaging) {
        params.set("page", String(state.page));
        params.set("size", String(state.size));
    }
    return params;
}

function validateDates() {
    if (el.from.value && el.to.value && el.from.value > el.to.value) {
        toast("The start date must not be after the end date.", "danger");
        return false;
    }
    return true;
}

/* ------------------------------------------------------------------ */
/* Register loading and rendering                                      */
/* ------------------------------------------------------------------ */

async function loadRegister() {
    if (!validateDates()) return;

    el.registerLoading.hidden = false;
    el.registerError.hidden = true;
    el.tableWrapper.hidden = true;
    el.empty.hidden = true;
    el.pagination.hidden = true;

    try {
        if (state.active === "schemes") {
            const rows = await api.get(`/api/reports/schemes?${filterParams(false)}`);
            renderSchemeRows(rows ?? []);
        } else {
            const endpoint = {
                applications: "/api/reports/applications",
                beneficiaries: "/api/reports/beneficiaries",
                disbursements: "/api/reports/disbursements"
            }[state.active];
            const data = await api.get(`${endpoint}?${filterParams(true)}`);
            state.totalPages = data.totalPages ?? 0;
            renderPage(data.content ?? []);
            renderPagination(data);
        }
        el.registerLoading.hidden = true;
    } catch (error) {
        el.registerLoading.hidden = true;
        el.registerError.textContent = error.message || "The report could not be loaded.";
        el.registerError.hidden = false;
    }
}

function renderPage(rows) {
    const config = tableConfig();
    el.tableHead.innerHTML = `<tr>${config.columns.map(column =>
        `<th${column.align ? ` style="text-align:${column.align}"` : ""}>${esc(column.label)}</th>`
    ).join("")}</tr>`;

    if (rows.length === 0) {
        el.empty.hidden = false;
        return;
    }

    el.tableBody.innerHTML = rows.map(row => `<tr>${config.columns.map(column =>
        `<td${column.align ? ` style="text-align:${column.align}"` : ""}>${column.render(row)}</td>`
    ).join("")}</tr>`).join("");
    el.tableWrapper.hidden = false;
}

function renderSchemeRows(rows) {
    const config = tableConfig();
    el.tableHead.innerHTML = `<tr>${config.columns.map(column =>
        `<th${column.align ? ` style="text-align:${column.align}"` : ""}>${esc(column.label)}</th>`
    ).join("")}</tr>`;

    if (rows.length === 0) {
        el.empty.hidden = false;
        return;
    }
    el.tableBody.innerHTML = rows.map(row => `<tr>${config.columns.map(column =>
        `<td${column.align ? ` style="text-align:${column.align}"` : ""}>${column.render(row)}</td>`
    ).join("")}</tr>`).join("");
    el.tableWrapper.hidden = false;
}

function renderPagination(data) {
    const total = data.totalElements ?? 0;
    if (state.totalPages <= 1) return;
    el.pagination.hidden = false;
    el.pageInfo.textContent = `Page ${(data.page ?? 0) + 1} of ${state.totalPages} · ${total} rows`;
    el.prev.disabled = data.first !== false;
    el.next.disabled = data.last !== false;
}

function tableConfig() {
    if (state.active === "applications") {
        return {
            columns: [
                { label: "Application", render: row => `<strong>${esc(row.applicationNo)}</strong>` },
                { label: "Beneficiary", render: row => `${esc(row.beneficiaryName)}<br><span class="table-secondary">${esc(row.beneficiaryCode)}</span>` },
                { label: "Scheme", render: row => `${esc(row.schemeName)}<br><span class="table-secondary">${esc(row.schemeCode)}</span>` },
                { label: "Status", render: row => statusBadge(row.status, APPLICATION_STATUSES) },
                { label: "Submitted", render: row => esc(formatDate(row.submittedAt ?? row.createdAt)) }
            ]
        };
    }
    if (state.active === "beneficiaries") {
        return {
            columns: [
                { label: "Code", render: row => `<strong>${esc(row.beneficiaryCode)}</strong>` },
                { label: "Name", render: row => esc(row.fullName) },
                { label: "District", render: row => `${esc(row.district)}<br><span class="table-secondary">${esc(row.state)}</span>` },
                { label: "Category", render: row => esc(row.category) },
                { label: "Status", render: row => statusBadge(row.status, BENEFICIARY_STATUSES) },
                { label: "Registered", render: row => esc(formatDate(row.registeredAt)) }
            ]
        };
    }
    if (state.active === "schemes") {
        return {
            columns: [
                { label: "Scheme", render: row => `<strong>${esc(row.schemeName)}</strong><br><span class="table-secondary">${esc(row.schemeCode)}</span>` },
                { label: "Status", render: row => statusBadge(row.status, SCHEME_STATUSES) },
                { label: "Applications", align: "right", render: row => esc(row.totalApplications) },
                { label: "Approved", align: "right", render: row => esc(row.approvedApplications) },
                { label: "Fully disbursed", align: "right", render: row => esc(row.disbursedApplications) },
                { label: "Disbursed amount", align: "right", render: row => esc(money(row.disbursedAmount)) }
            ]
        };
    }
    return {
        columns: [
            { label: "Application", render: row => `<strong>${esc(row.applicationNo)}</strong>` },
            { label: "Beneficiary", render: row => `${esc(row.beneficiaryName)}<br><span class="table-secondary">${esc(row.beneficiaryCode)}</span>` },
            { label: "Scheme", render: row => esc(row.schemeName) },
            { label: "Instalment", align: "right", render: row => esc(row.installmentNo) },
            { label: "Amount", align: "right", render: row => esc(money(row.amount)) },
            { label: "Date", render: row => esc(row.disbursementDate) },
            { label: "Payment", render: row => statusBadge(row.paymentStatus, PAYMENT_STATUSES) }
        ]
    };
}

function statusBadge(value, map) {
    const tones = {
        APPROVED: "success", DISBURSED: "success", CLOSED: "success", VERIFIED: "success",
        COMPLETED: "success", ACTIVE: "success",
        REJECTED: "danger", CANCELLED: "danger", FAILED: "danger",
        NEEDS_CORRECTION: "warning", PENDING: "warning", DRAFT: "warning",
        INACTIVE: "neutral", WITHDRAWN: "neutral", PARTIAL: "info"
    };
    return `<span class="badge badge--${tones[value] ?? "neutral"}">${esc(map[value] ?? value)}</span>`;
}

/* ------------------------------------------------------------------ */
/* Aggregates (administrator / report officer)                         */
/* ------------------------------------------------------------------ */

async function loadAggregates() {
    try {
        const [dashboard, byStatus, disbursements] = await Promise.all([
            api.get("/api/reports/dashboard"),
            api.get("/api/reports/applications/by-status"),
            api.get("/api/reports/disbursements/summary")
        ]);
        // The dashboard is role-shaped; this page is only shown to global roles.
        renderKpis(dashboard?.system);
        renderStatusChart(byStatus ?? []);
        renderDisbursementChart(disbursements ?? []);
        el.kpiGrid.hidden = false;
        el.aggregates.hidden = false;
    } catch (error) {
        toast(error.message || "Aggregate report data could not be loaded.", "danger");
    }
}

function renderKpis(data) {
    if (!data) return;
    el.kpiBeneficiaries.textContent = data.totalBeneficiaries ?? 0;
    el.kpiBeneficiariesSub.textContent = `${data.activeBeneficiaries ?? 0} active citizens`;
    el.kpiSchemes.textContent = data.activeSchemes ?? 0;
    el.kpiSchemesSub.textContent = `${data.totalSchemes ?? 0} total registered`;
    el.kpiApplications.textContent = data.totalApplications ?? 0;
    el.kpiApplicationsSub.textContent = `${data.pendingApplications ?? 0} awaiting action · `
        + `${data.rejectedApplications ?? 0} rejected`;
    el.kpiDisbursedAmt.textContent = money(data.totalDisbursedAmount);
}

function renderStatusChart(rows) {
    el.statusChart.innerHTML = barChart(rows.map(row => ({
        label: APPLICATION_STATUSES[row.status] ?? row.status,
        value: row.total,
        suffix: ""
    })));
}

function renderDisbursementChart(rows) {
    el.disbursementChart.innerHTML = barChart(rows.map(row => ({
        label: PAYMENT_STATUSES[row.paymentStatus] ?? row.paymentStatus,
        value: row.count,
        suffix: ` (${money(row.totalAmount)})`
    })));
}

function barChart(rows) {
    if (rows.length === 0) {
        return `<p class="muted small">No records on record.</p>`;
    }
    const max = Math.max(...rows.map(row => row.value), 1);
    return `<div class="bar-chart">${rows.map(row => `
        <div class="bar-chart__row">
            <span class="bar-chart__label">${esc(row.label)}</span>
            <div class="bar-chart__track">
                <div class="bar-chart__fill" style="width:${Math.round(row.value / max * 100)}%"></div>
            </div>
            <span class="bar-chart__count">${row.value}${esc(row.suffix)}</span>
        </div>`).join("")}</div>`;
}

/* ------------------------------------------------------------------ */
/* Export                                                              */
/* ------------------------------------------------------------------ */

async function exportCsv() {
    if (!state.isGlobal) return;
    if (!validateDates()) return;

    const endpoint = {
        applications: "/api/reports/applications/export.csv",
        beneficiaries: "/api/reports/beneficiaries/export.csv",
        schemes: "/api/reports/schemes/export.csv",
        disbursements: "/api/reports/disbursements/export.csv"
    }[state.active];

    setBusy(el.exportBtn, true, "Preparing…");
    try {
        const response = await fetch(`${endpoint}?${filterParams(false)}`, {
            credentials: "same-origin",
            headers: { Accept: "text/csv" }
        });
        if (!response.ok) {
            let message = "The export could not be generated.";
            try {
                const body = await response.json();
                message = body.message || message;
            } catch { /* non-JSON error */ }
            throw new Error(message);
        }
        const blob = await response.blob();
        const url = URL.createObjectURL(blob);
        const link = document.createElement("a");
        link.href = url;
        link.download = `gsbms-${state.active}.csv`;
        document.body.appendChild(link);
        link.click();
        link.remove();
        URL.revokeObjectURL(url);
        toast("Export downloaded.", "success");
    } catch (error) {
        toast(error.message || "The export could not be generated.", "danger");
    } finally {
        setBusy(el.exportBtn, false);
    }
}

/* ------------------------------------------------------------------ */
/* Wiring                                                              */
/* ------------------------------------------------------------------ */

el.filterForm?.addEventListener("submit", (event) => {
    event.preventDefault();
    state.page = 0;
    loadRegister();
});

el.reset?.addEventListener("click", async () => {
    el.filterForm.reset();
    state.page = 0;
    await loadRegister();
});

el.refresh?.addEventListener("click", async () => {
    setBusy(el.refresh, true);
    if (state.isGlobal) await loadAggregates();
    await loadRegister();
    setBusy(el.refresh, false);
    toast("Reports refreshed.", "success");
});

el.prev?.addEventListener("click", () => {
    if (state.page > 0) {
        state.page -= 1;
        loadRegister();
    }
});

el.next?.addEventListener("click", () => {
    if (state.page < state.totalPages - 1) {
        state.page += 1;
        loadRegister();
    }
});

el.exportBtn?.addEventListener("click", exportCsv);

/* ------------------------------------------------------------------ */
/* Helpers                                                             */
/* ------------------------------------------------------------------ */

function money(value) {
    const amount = Number(value ?? 0);
    return `₹${amount.toLocaleString("en-IN", { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;
}

function formatDate(value) {
    if (!value) return "—";
    const date = new Date(value);
    if (Number.isNaN(date.getTime())) return String(value);
    return date.toLocaleDateString("en-IN", { day: "2-digit", month: "short", year: "numeric" });
}

function esc(value) {
    return String(value ?? "")
        .replaceAll("&", "&amp;")
        .replaceAll("<", "&lt;")
        .replaceAll(">", "&gt;")
        .replaceAll('"', "&quot;")
        .replaceAll("'", "&#39;");
}

init();
