import { api, ApiError } from "../core/api.js";
import { roleLabel } from "../core/auth.js";
import { initShell } from "../core/shell.js";
import { escapeHtml, formatDateTime, setBusy, showFieldErrors, toast } from "../core/ui.js";

const state = {
    me: null,
    canManage: false,
    canAdminister: false,
    items: [],
    page: 0,
    size: 20,
    search: "",
    district: "",
    status: "",
    totalPages: 0,
    totalElements: 0
};

const elements = {
    alert: document.getElementById("beneficiaries-alert"),
    filters: document.getElementById("beneficiary-filters"),
    search: document.getElementById("beneficiary-search"),
    district: document.getElementById("beneficiary-district"),
    status: document.getElementById("beneficiary-status"),
    reset: document.getElementById("reset-filters"),
    count: document.getElementById("beneficiaries-count"),
    loading: document.getElementById("beneficiaries-loading"),
    empty: document.getElementById("beneficiaries-empty"),
    tableWrap: document.getElementById("beneficiaries-table-wrap"),
    tbody: document.getElementById("beneficiaries-tbody"),
    prev: document.getElementById("prev-page"),
    next: document.getElementById("next-page"),
    pageInfo: document.getElementById("page-info"),
    newButton: document.getElementById("new-beneficiary-button")
};

const statusTones = { ACTIVE: "success", INACTIVE: "neutral" };
const statusLabels = { ACTIVE: "Active", INACTIVE: "Inactive" };
const categoryLabels = {
    GENERAL: "General",
    OBC: "OBC",
    SC: "SC",
    ST: "ST",
    EWS: "EWS"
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
    form.querySelectorAll("[data-error-for]").forEach((node) => node.remove());
    form.querySelectorAll(".is-invalid").forEach((node) => node.classList.remove("is-invalid"));
}

/* ------------------------------------------------------------------ */
/* Directory                                                          */
/* ------------------------------------------------------------------ */

async function loadDistricts() {
    try {
        const districts = await api.get("/api/beneficiaries/districts");
        if (!elements.district) {
            return;
        }
        for (const district of districts ?? []) {
            const option = document.createElement("option");
            option.value = district;
            option.textContent = district;
            elements.district.appendChild(option);
        }
    } catch {
        // The district filter is optional; record loading surfaces real errors.
    }
}

async function loadBeneficiaries() {
    hideError("beneficiaries-alert");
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
    if (state.district) {
        params.set("district", state.district);
    }
    if (state.status) {
        params.set("status", state.status);
    }

    try {
        const page = await api.get(`/api/beneficiaries?${params.toString()}`);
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
        showError("beneficiaries-alert",
            error?.message || "The beneficiary directory could not be loaded.");
        if (elements.count) {
            elements.count.textContent = "Records could not be loaded.";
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
        const total = state.totalElements;
        elements.count.textContent = total === 0
            ? "No beneficiary records found."
            : `${total} record${total === 1 ? "" : "s"} found.`;
    }
    if (!hasItems || !elements.tbody) {
        if (elements.tbody) {
            elements.tbody.innerHTML = "";
        }
        return;
    }

    elements.tbody.innerHTML = state.items.map((item) => {
        const login = item.username
            ? `<span class="badge badge--info">@${escapeHtml(item.username)}</span>`
            : '<span class="muted small">No login</span>';
        const actions = [
            `<button class="btn btn--secondary btn--sm" type="button" data-action="view" data-id="${item.id}">View</button>`
        ];
        if (state.canManage) {
            actions.push(`<button class="btn btn--secondary btn--sm" type="button" data-action="edit" data-id="${item.id}">Edit</button>`);
        }
        if (state.canAdminister) {
            actions.push(`<button class="btn btn--secondary btn--sm" type="button" data-action="status" data-id="${item.id}">Status</button>`);
            if (!item.username) {
                actions.push(`<button class="btn btn--secondary btn--sm" type="button" data-action="link" data-id="${item.id}">Link login</button>`);
            }
        }

        return `
            <tr>
                <td>
                    <div class="table-primary">${escapeHtml(item.fullName)}</div>
                    <div class="table-secondary">${escapeHtml(item.beneficiaryCode)} · ${item.age} years</div>
                </td>
                <td>
                    <div>${escapeHtml(item.phone)}</div>
                    <div class="table-secondary">${escapeHtml(item.district)}, ${escapeHtml(item.state)}</div>
                </td>
                <td>${escapeHtml(item.district)}</td>
                <td>
                    <div>${escapeHtml(categoryLabels[item.category] ?? item.category)}</div>
                    <div class="table-secondary">₹${formatAmount(item.annualIncome)}</div>
                </td>
                <td>
                    <span class="badge badge--${statusTones[item.status] ?? "neutral"}">
                        ${escapeHtml(statusLabels[item.status] ?? item.status)}
                    </span>
                </td>
                <td>${login}</td>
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

/* ------------------------------------------------------------------ */
/* Detail                                                             */
/* ------------------------------------------------------------------ */

async function viewBeneficiary(id) {
    try {
        const record = await api.get(`/api/beneficiaries/${id}`);
        const rows = [
            ["Beneficiary code", record.beneficiaryCode],
            ["Full name", record.fullName],
            ["Date of birth", `${record.dateOfBirth} (${record.age} years)`],
            ["Gender", titleCase(record.gender)],
            ["Phone", record.phone],
            ["Email", record.email || "—"],
            ["Address", `${record.addressLine}, ${record.district}, ${record.state} ${record.pincode}`],
            ["Social category", categoryLabels[record.category] ?? record.category],
            ["Annual income", `₹${formatAmount(record.annualIncome)}`],
            ["Occupation", record.occupation || "—"],
            ["Record status", statusLabels[record.status] ?? record.status],
            ["Registered", formatDateTime(record.registeredAt)],
            ["Login account", record.username ? `@${record.username} (${record.accountStatus})` : "Not linked"],
            ["Created by", record.createdByName || "System / self-registration"],
            ["Last updated", formatDateTime(record.updatedAt)]
        ];
        document.getElementById("detail-dialog-title").textContent = record.fullName;
        document.getElementById("detail-dialog-subtitle").textContent =
            `${record.beneficiaryCode} · ${record.status}`;
        document.getElementById("detail-dialog-body").innerHTML = `
            <dl class="detail-list">
                ${rows.map(([label, value]) => `
                    <div class="detail-row">
                        <dt>${escapeHtml(label)}</dt>
                        <dd>${escapeHtml(value)}</dd>
                    </div>`).join("")}
            </dl>`;
        openDialog("detail-dialog");
    } catch (error) {
        toast(error?.message || "The beneficiary record could not be loaded.", "danger");
    }
}

function titleCase(value) {
    if (!value) {
        return "—";
    }
    return value.charAt(0) + value.slice(1).toLowerCase();
}

/* ------------------------------------------------------------------ */
/* Create and edit                                                    */
/* ------------------------------------------------------------------ */

function resetForm() {
    const form = document.getElementById("beneficiary-form");
    form.reset();
    document.getElementById("beneficiary-id").value = "";
    clearFormErrors(form, "beneficiary-form-alert");
    document.getElementById("beneficiary-dob").max = new Date().toISOString().slice(0, 10);
}

function openCreate() {
    resetForm();
    document.getElementById("beneficiary-dialog-title").textContent = "Register beneficiary";
    document.getElementById("beneficiary-dialog-description").textContent =
        "The beneficiary code is generated automatically and status starts as active.";
    document.getElementById("beneficiary-submit").textContent = "Register beneficiary";
    openDialog("beneficiary-dialog");
    document.getElementById("beneficiary-full-name").focus();
}

async function openEdit(id) {
    try {
        const record = await api.get(`/api/beneficiaries/${id}`);
        resetForm();
        document.getElementById("beneficiary-id").value = record.id;
        setValue("beneficiary-full-name", record.fullName);
        setValue("beneficiary-dob", record.dateOfBirth);
        setValue("beneficiary-gender", record.gender);
        setValue("beneficiary-category", record.category);
        setValue("beneficiary-occupation", record.occupation);
        setValue("beneficiary-phone", record.phone);
        setValue("beneficiary-email", record.email);
        setValue("beneficiary-address", record.addressLine);
        setValue("beneficiary-form-district", record.district);
        setValue("beneficiary-state", record.state);
        setValue("beneficiary-pincode", record.pincode);
        setValue("beneficiary-income", record.annualIncome);
        document.getElementById("beneficiary-dialog-title").textContent = "Edit beneficiary";
        document.getElementById("beneficiary-dialog-description").textContent =
            `Update ${record.beneficiaryCode}. Record status is managed separately.`;
        document.getElementById("beneficiary-submit").textContent = "Save changes";
        openDialog("beneficiary-dialog");
        document.getElementById("beneficiary-full-name").focus();
    } catch (error) {
        toast(error?.message || "The beneficiary record could not be loaded.", "danger");
    }
}

function setValue(id, value) {
    const element = document.getElementById(id);
    if (element) {
        element.value = value ?? "";
    }
}

document.getElementById("beneficiary-form")?.addEventListener("submit", async (event) => {
    event.preventDefault();
    const form = event.currentTarget;
    if (!form.reportValidity()) {
        return;
    }
    clearFormErrors(form, "beneficiary-form-alert");

    const id = document.getElementById("beneficiary-id").value;
    const payload = {
        fullName: document.getElementById("beneficiary-full-name").value.trim(),
        dateOfBirth: document.getElementById("beneficiary-dob").value,
        gender: document.getElementById("beneficiary-gender").value,
        category: document.getElementById("beneficiary-category").value,
        occupation: document.getElementById("beneficiary-occupation").value.trim() || null,
        phone: document.getElementById("beneficiary-phone").value.trim(),
        email: document.getElementById("beneficiary-email").value.trim() || null,
        addressLine: document.getElementById("beneficiary-address").value.trim(),
        district: document.getElementById("beneficiary-form-district").value.trim(),
        state: document.getElementById("beneficiary-state").value.trim(),
        pincode: document.getElementById("beneficiary-pincode").value.trim(),
        annualIncome: document.getElementById("beneficiary-income").value
    };

    const submit = document.getElementById("beneficiary-submit");
    setBusy(submit, true, id ? "Saving…" : "Registering…");
    try {
        if (id) {
            await api.put(`/api/beneficiaries/${id}`, payload);
            toast("Beneficiary record updated.", "success");
        } else {
            const created = await api.post("/api/beneficiaries", payload);
            toast(`Beneficiary ${created.beneficiaryCode} registered.`, "success");
        }
        closeDialog("beneficiary-dialog");
        await loadDistrictsOnce();
        await loadBeneficiaries();
    } catch (error) {
        if (error instanceof ApiError && error.fieldErrors.length > 0) {
            showFieldErrors(form, error.fieldErrors);
        }
        showError("beneficiary-form-alert",
            error?.message || "The beneficiary record could not be saved.");
    } finally {
        setBusy(submit, false);
    }
});

let districtsLoaded = false;
async function loadDistrictsOnce() {
    if (!districtsLoaded) {
        districtsLoaded = true;
        await loadDistricts();
    }
}

/* ------------------------------------------------------------------ */
/* Status and account linking                                         */
/* ------------------------------------------------------------------ */

async function openStatus(id) {
    try {
        const record = await api.get(`/api/beneficiaries/${id}`);
        document.getElementById("status-beneficiary-id").value = record.id;
        document.getElementById("status-beneficiary-name").textContent =
            `${record.fullName} (${record.beneficiaryCode})`;
        document.getElementById("status-select").value = record.status;
        clearFormErrors(document.getElementById("status-form"), "status-alert");
        openDialog("status-dialog");
    } catch (error) {
        toast(error?.message || "The beneficiary record could not be loaded.", "danger");
    }
}

document.getElementById("status-form")?.addEventListener("submit", async (event) => {
    event.preventDefault();
    const form = event.currentTarget;
    const id = document.getElementById("status-beneficiary-id").value;
    const status = document.getElementById("status-select").value;
    clearFormErrors(form, "status-alert");

    const submit = document.getElementById("status-submit");
    setBusy(submit, true, "Updating…");
    try {
        await api.patch(`/api/beneficiaries/${id}/status`, { status });
        toast(`Record status changed to ${statusLabels[status] ?? status}.`, "success");
        closeDialog("status-dialog");
        await loadBeneficiaries();
    } catch (error) {
        showError("status-alert", error?.message || "The status could not be changed.");
    } finally {
        setBusy(submit, false);
    }
});

async function openLink(id) {
    try {
        const record = await api.get(`/api/beneficiaries/${id}`);
        document.getElementById("link-beneficiary-id").value = record.id;
        document.getElementById("link-beneficiary-name").textContent =
            `${record.fullName} (${record.beneficiaryCode})`;
        document.getElementById("link-username").value = "";
        clearFormErrors(document.getElementById("link-form"), "link-alert");
        openDialog("link-dialog");
        document.getElementById("link-username").focus();
    } catch (error) {
        toast(error?.message || "The beneficiary record could not be loaded.", "danger");
    }
}

document.getElementById("link-form")?.addEventListener("submit", async (event) => {
    event.preventDefault();
    const form = event.currentTarget;
    if (!form.reportValidity()) {
        return;
    }
    clearFormErrors(form, "link-alert");
    const id = document.getElementById("link-beneficiary-id").value;
    const username = document.getElementById("link-username").value.trim();

    const submit = document.getElementById("link-submit");
    setBusy(submit, true, "Linking…");
    try {
        await api.post(`/api/beneficiaries/${id}/link-account`, { username });
        toast(`Login @${username} linked to the beneficiary record.`, "success");
        closeDialog("link-dialog");
        await loadBeneficiaries();
    } catch (error) {
        showError("link-alert", error?.message || "The account could not be linked.");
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
            viewBeneficiary(id);
            break;
        case "edit":
            openEdit(id);
            break;
        case "status":
            openStatus(id);
            break;
        case "link":
            openLink(id);
            break;
        default:
            break;
    }
});

elements.filters?.addEventListener("submit", (event) => {
    event.preventDefault();
    state.search = elements.search?.value.trim() ?? "";
    state.district = elements.district?.value ?? "";
    state.status = elements.status?.value ?? "";
    state.page = 0;
    loadBeneficiaries();
});

elements.reset?.addEventListener("click", () => {
    elements.filters.reset();
    state.search = "";
    state.district = "";
    state.status = "";
    state.page = 0;
    loadBeneficiaries();
});

elements.prev?.addEventListener("click", () => {
    if (state.page > 0) {
        state.page -= 1;
        loadBeneficiaries();
    }
});

elements.next?.addEventListener("click", () => {
    if (state.page + 1 < state.totalPages) {
        state.page += 1;
        loadBeneficiaries();
    }
});

elements.newButton?.addEventListener("click", openCreate);

/* ------------------------------------------------------------------ */
/* Start-up                                                           */
/* ------------------------------------------------------------------ */

async function initialise() {
    state.me = await initShell({
        pageTitle: "Beneficiaries",
        activePath: "/pages/shared/beneficiaries.html"
    });
    if (!state.me) {
        return;
    }

    const roles = state.me.roles ?? [];
    state.canManage = roles.includes("ADMINISTRATOR") || roles.includes("DATA_ENTRY_OPERATOR");
    state.canAdminister = roles.includes("ADMINISTRATOR");
    if (elements.newButton) {
        elements.newButton.hidden = !state.canManage;
    }
    if (!roles.some((role) => ["ADMINISTRATOR", "DATA_ENTRY_OPERATOR", "REPORT_OFFICER"]
        .includes(role))) {
        showError("beneficiaries-alert",
            `The directory is not available to the ${roleLabel(roles[0])} role.`);
        if (elements.loading) {
            elements.loading.hidden = true;
        }
        return;
    }

    await loadDistrictsOnce();
    await loadBeneficiaries();
}

initialise();