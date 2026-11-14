import { api, ApiError } from "../core/api.js";
import { roleLabel } from "../core/auth.js";
import { initShell } from "../core/shell.js";
import { escapeHtml, formatDateTime, setBusy, showFieldErrors, toast } from "../core/ui.js";

const state = {
    me: null,
    roles: [],
    users: [],
    page: 0,
    size: 20,
    search: "",
    role: "",
    status: "",
    totalPages: 0,
    totalElements: 0
};

const elements = {
    alert: document.getElementById("users-alert"),
    filters: document.getElementById("user-filters"),
    search: document.getElementById("user-search"),
    roleFilter: document.getElementById("user-role-filter"),
    statusFilter: document.getElementById("user-status-filter"),
    resetFilters: document.getElementById("reset-filters"),
    count: document.getElementById("users-count"),
    loading: document.getElementById("users-loading"),
    empty: document.getElementById("users-empty"),
    tableWrap: document.getElementById("users-table-wrap"),
    tbody: document.getElementById("users-tbody"),
    prev: document.getElementById("prev-page"),
    next: document.getElementById("next-page"),
    pageInfo: document.getElementById("page-info"),
    newUser: document.getElementById("new-user-button")
};

const statusTones = { ACTIVE: "success", INACTIVE: "neutral", LOCKED: "danger" };
const statusLabels = { ACTIVE: "Active", INACTIVE: "Inactive", LOCKED: "Locked" };

/* ------------------------------------------------------------------ */
/* Shared dialog helpers                                               */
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

async function loadUsers() {
    if (elements.alert) {
        elements.alert.hidden = true;
    }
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
    if (state.role) {
        params.set("role", state.role);
    }
    if (state.status) {
        params.set("status", state.status);
    }

    try {
        const page = await api.get(`/api/users?${params.toString()}`);
        state.users = page.content ?? [];
        state.page = page.page ?? 0;
        state.totalPages = page.totalPages ?? 0;
        state.totalElements = page.totalElements ?? 0;

        renderUsers();
        renderPagination(page);
    } catch (error) {
        if (error.status === 401) {
            window.location.replace("/index.html?session=expired");
            return;
        }
        showError("users-alert", error?.message || "The account directory could not be loaded.");
        if (elements.count) {
            elements.count.textContent = "Accounts could not be loaded.";
        }
    } finally {
        if (elements.loading) {
            elements.loading.hidden = true;
        }
    }
}

function renderUsers() {
    const hasUsers = state.users.length > 0;
    if (elements.empty) {
        elements.empty.hidden = hasUsers;
    }
    if (elements.tableWrap) {
        elements.tableWrap.hidden = !hasUsers;
    }
    if (elements.count) {
        const total = state.totalElements;
        elements.count.textContent = total === 0
            ? "No accounts found."
            : `${total} account${total === 1 ? "" : "s"} found.`;
    }
    if (!hasUsers || !elements.tbody) {
        elements.tbody.innerHTML = "";
        return;
    }

    elements.tbody.innerHTML = state.users.map((user) => {
        const self = user.id === state.me?.id;
        const roles = (user.roles ?? []).map((role) =>
            `<span class="badge badge--info">${escapeHtml(roleLabel(role))}</span>`).join(" ");
        const mustChange = user.mustChangePassword
            ? '<span class="badge badge--warning">Temporary password</span>'
            : "";
        const disabled = self ? " disabled" : "";
        const selfNote = self ? '<span class="pill pill--info">Your account</span>' : "";

        return `
            <tr>
                <td>
                    <div class="table-primary">${escapeHtml(user.fullName)} ${selfNote}</div>
                    <div class="table-secondary">@${escapeHtml(user.username)} · ${escapeHtml(user.email)}</div>
                </td>
                <td><div class="badge-row">${roles || '<span class="muted small">No roles</span>'}</div></td>
                <td>
                    <div class="badge-row">
                        <span class="badge badge--${statusTones[user.status] ?? "neutral"}">
                            ${escapeHtml(statusLabels[user.status] ?? user.status)}
                        </span>
                        ${mustChange}
                    </div>
                </td>
                <td class="small">${escapeHtml(formatDateTime(user.lastLoginAt))}</td>
                <td>
                    <div class="table-actions">
                        <button class="btn btn--secondary btn--sm" type="button"
                                data-action="edit" data-id="${user.id}"
                                aria-label="Edit profile for ${escapeHtml(user.username)}">Edit</button>
                        <button class="btn btn--secondary btn--sm" type="button"
                                data-action="roles" data-id="${user.id}"${disabled}
                                aria-label="Manage roles for ${escapeHtml(user.username)}">Roles</button>
                        <button class="btn btn--secondary btn--sm" type="button"
                                data-action="status" data-id="${user.id}"${disabled}
                                aria-label="Change status for ${escapeHtml(user.username)}">Status</button>
                        <button class="btn btn--secondary btn--sm" type="button"
                                data-action="reset" data-id="${user.id}"${disabled}
                                aria-label="Reset password for ${escapeHtml(user.username)}">Reset</button>
                    </div>
                </td>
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

function findUser(id) {
    return state.users.find((user) => user.id === id) ?? null;
}

/* ------------------------------------------------------------------ */
/* Role options                                                       */
/* ------------------------------------------------------------------ */

function renderRoleOptions(container, { selected = [], excludeBeneficiary = false,
                                          lockBeneficiary = false } = {}) {
    if (!container) {
        return;
    }
    const roles = state.roles.filter((role) => !(excludeBeneficiary && role.code === "BENEFICIARY"));
    container.innerHTML = roles.map((role) => {
        const checked = selected.includes(role.code) ? " checked" : "";
        const disabled = role.code === "BENEFICIARY" && lockBeneficiary ? " disabled" : "";
        return `
            <label class="role-option">
                <input type="checkbox" name="roles" value="${role.code}"${checked}${disabled}>
                <span>
                    <span class="role-option__title">${escapeHtml(role.name)}</span>
                    <span class="role-option__description">${escapeHtml(role.description)}</span>
                </span>
            </label>`;
    }).join("");
}

function selectedRoles(container) {
    return Array.from(container?.querySelectorAll('input[name="roles"]:checked') ?? [])
        .map((input) => input.value);
}

function applyRoleFilterOptions() {
    if (!elements.roleFilter) {
        return;
    }
    for (const role of state.roles) {
        const option = document.createElement("option");
        option.value = role.code;
        option.textContent = role.name;
        elements.roleFilter.appendChild(option);
    }
}

/* ------------------------------------------------------------------ */
/* Create and edit                                                    */
/* ------------------------------------------------------------------ */

function resetUserForm() {
    const form = document.getElementById("user-form");
    form.reset();
    document.getElementById("user-id").value = "";
    clearFormErrors(form, "user-form-alert");
    document.getElementById("user-username").readOnly = false;
}

function openCreate() {
    resetUserForm();
    document.getElementById("user-dialog-title").textContent = "New staff account";
    document.getElementById("user-dialog-description").textContent =
        "A temporary password is generated unless you provide one.";
    document.getElementById("user-roles-fieldset").hidden = false;
    document.getElementById("user-password-wrap").hidden = false;
    document.getElementById("user-submit").textContent = "Create account";
    renderRoleOptions(document.getElementById("user-role-options"), { excludeBeneficiary: true });
    openDialog("user-dialog");
    document.getElementById("user-username").focus();
}

async function openEdit(id) {
    try {
        const user = await api.get(`/api/users/${id}`);
        resetUserForm();
        document.getElementById("user-id").value = user.id;
        document.getElementById("user-username").value = user.username;
        document.getElementById("user-username").readOnly = true;
        document.getElementById("user-full-name").value = user.fullName;
        document.getElementById("user-email").value = user.email;
        document.getElementById("user-phone").value = user.phone ?? "";
        document.getElementById("user-dialog-title").textContent = "Edit account profile";
        document.getElementById("user-dialog-description").textContent =
            "Usernames are immutable. Roles and status are managed separately.";
        document.getElementById("user-roles-fieldset").hidden = true;
        document.getElementById("user-password-wrap").hidden = true;
        document.getElementById("user-submit").textContent = "Save changes";
        openDialog("user-dialog");
        document.getElementById("user-full-name").focus();
    } catch (error) {
        toast(error?.message || "The account could not be loaded.", "danger");
    }
}

document.getElementById("user-form")?.addEventListener("submit", async (event) => {
    event.preventDefault();
    const form = event.currentTarget;
    if (!form.reportValidity()) {
        return;
    }
    clearFormErrors(form, "user-form-alert");

    const id = document.getElementById("user-id").value;
    const submit = document.getElementById("user-submit");
    const fullName = document.getElementById("user-full-name").value.trim();
    const email = document.getElementById("user-email").value.trim();
    const phone = document.getElementById("user-phone").value.trim() || null;

    setBusy(submit, true, id ? "Saving…" : "Creating…");
    try {
        if (id) {
            const updated = await api.put(`/api/users/${id}`, { fullName, email, phone });
            closeDialog("user-dialog");
            toast(`Profile updated for ${updated.username}.`, "success");
            if (updated.id === state.me?.id) {
                window.location.reload();
                return;
            }
        } else {
            const roles = selectedRoles(document.getElementById("user-role-options"));
            if (roles.length === 0) {
                showError("user-form-alert", "Select at least one staff role.");
                return;
            }
            const password = document.getElementById("user-password").value;
            const created = await api.post("/api/users", {
                username: document.getElementById("user-username").value.trim(),
                email,
                fullName,
                phone,
                roles,
                password: password || null
            });
            closeDialog("user-dialog");
            toast(`Account created for ${created.user.username}.`, "success");
            if (created.temporaryPassword) {
                showTemporaryPassword(created.user.username, created.temporaryPassword);
            }
        }
        await loadUsers();
    } catch (error) {
        if (error instanceof ApiError && error.fieldErrors.length > 0) {
            showFieldErrors(form, error.fieldErrors);
        }
        showError("user-form-alert", error?.message || "The account could not be saved.");
    } finally {
        setBusy(submit, false);
    }
});

document.getElementById("new-user-button")?.addEventListener("click", openCreate);

/* ------------------------------------------------------------------ */
/* Roles                                                              */
/* ------------------------------------------------------------------ */

async function openRoles(id) {
    try {
        const user = await api.get(`/api/users/${id}`);
        document.getElementById("roles-user-id").value = user.id;
        document.getElementById("roles-user-name").textContent =
            `${user.fullName} (@${user.username})`;
        clearFormErrors(document.getElementById("roles-form"), "roles-alert");

        const linked = Boolean(user.beneficiaryId);
        renderRoleOptions(document.getElementById("roles-options"), {
            selected: user.roles ?? [],
            lockBeneficiary: linked
        });
        document.getElementById("roles-hint").textContent = linked
            ? `This account is linked to beneficiary record ${user.beneficiaryCode} and must keep the beneficiary role. Additional staff roles may be added.`
            : "The beneficiary role is reserved for accounts linked to a citizen record. Assign staff roles only.";
        openDialog("roles-dialog");
        document.getElementById("roles-submit").focus();
    } catch (error) {
        toast(error?.message || "Roles could not be loaded.", "danger");
    }
}

document.getElementById("roles-form")?.addEventListener("submit", async (event) => {
    event.preventDefault();
    const form = event.currentTarget;
    const id = document.getElementById("roles-user-id").value;
    const roles = selectedRoles(document.getElementById("roles-options"));
    clearFormErrors(form, "roles-alert");
    if (roles.length === 0) {
        showError("roles-alert", "Select at least one role.");
        return;
    }

    const submit = document.getElementById("roles-submit");
    setBusy(submit, true, "Saving…");
    try {
        const updated = await api.put(`/api/users/${id}/roles`, { roles });
        closeDialog("roles-dialog");
        toast(`Roles updated for ${updated.username}.`, "success");
        await loadUsers();
    } catch (error) {
        showError("roles-alert", error?.message || "Roles could not be updated.");
    } finally {
        setBusy(submit, false);
    }
});

/* ------------------------------------------------------------------ */
/* Status                                                             */
/* ------------------------------------------------------------------ */

async function openStatus(id) {
    try {
        const user = await api.get(`/api/users/${id}`);
        document.getElementById("status-user-id").value = user.id;
        document.getElementById("status-user-name").textContent =
            `${user.fullName} (@${user.username}) · current status ${statusLabels[user.status] ?? user.status}`;
        document.getElementById("status-select").value = user.status;
        clearFormErrors(document.getElementById("status-form"), "status-alert");
        openDialog("status-dialog");
    } catch (error) {
        toast(error?.message || "The account could not be loaded.", "danger");
    }
}

document.getElementById("status-form")?.addEventListener("submit", async (event) => {
    event.preventDefault();
    const form = event.currentTarget;
    const id = document.getElementById("status-user-id").value;
    const status = document.getElementById("status-select").value;
    clearFormErrors(form, "status-alert");

    const submit = document.getElementById("status-submit");
    setBusy(submit, true, "Updating…");
    try {
        const updated = await api.patch(`/api/users/${id}/status`, { status });
        closeDialog("status-dialog");
        toast(`Status changed to ${statusLabels[updated.status] ?? updated.status}.`, "success");
        await loadUsers();
    } catch (error) {
        showError("status-alert", error?.message || "The status could not be changed.");
    } finally {
        setBusy(submit, false);
    }
});

/* ------------------------------------------------------------------ */
/* Password reset                                                     */
/* ------------------------------------------------------------------ */

async function resetPassword(id) {
    const user = findUser(id);
    const label = user ? `${user.fullName} (@${user.username})` : "this account";
    if (!window.confirm(`Issue a new temporary password for ${label}? The previous password stops working immediately.`)) {
        return;
    }
    try {
        const result = await api.post(`/api/users/${id}/reset-password`);
        showTemporaryPassword(user?.username ?? "account", result.temporaryPassword);
        toast("Temporary password issued.", "success");
        await loadUsers();
    } catch (error) {
        toast(error?.message || "The password could not be reset.", "danger");
    }
}

function showTemporaryPassword(username, password) {
    document.getElementById("password-user-name").textContent = `Issued for @${username}`;
    document.getElementById("temporary-password").textContent = password;
    openDialog("password-dialog");
}

document.getElementById("copy-password")?.addEventListener("click", async () => {
    const value = document.getElementById("temporary-password").textContent;
    try {
        await navigator.clipboard.writeText(value);
        toast("Temporary password copied.", "success");
    } catch {
        const range = document.createRange();
        range.selectNodeContents(document.getElementById("temporary-password"));
        const selection = window.getSelection();
        selection.removeAllRanges();
        selection.addRange(range);
        toast("Press Ctrl+C to copy the selected password.", "warning");
    }
});

/* ------------------------------------------------------------------ */
/* Table actions, filters and paging                                  */
/* ------------------------------------------------------------------ */

elements.tbody?.addEventListener("click", (event) => {
    const button = event.target.closest("button[data-action]");
    if (!button || button.disabled) {
        return;
    }
    const id = Number(button.dataset.id);
    switch (button.dataset.action) {
        case "edit":
            openEdit(id);
            break;
        case "roles":
            openRoles(id);
            break;
        case "status":
            openStatus(id);
            break;
        case "reset":
            resetPassword(id);
            break;
        default:
            break;
    }
});

elements.filters?.addEventListener("submit", (event) => {
    event.preventDefault();
    state.search = elements.search?.value.trim() ?? "";
    state.role = elements.roleFilter?.value ?? "";
    state.status = elements.statusFilter?.value ?? "";
    state.page = 0;
    loadUsers();
});

elements.resetFilters?.addEventListener("click", () => {
    elements.filters.reset();
    state.search = "";
    state.role = "";
    state.status = "";
    state.page = 0;
    loadUsers();
});

elements.prev?.addEventListener("click", () => {
    if (state.page > 0) {
        state.page -= 1;
        loadUsers();
    }
});

elements.next?.addEventListener("click", () => {
    if (state.page + 1 < state.totalPages) {
        state.page += 1;
        loadUsers();
    }
});

/* ------------------------------------------------------------------ */
/* Start-up                                                           */
/* ------------------------------------------------------------------ */

async function initialise() {
    state.me = await initShell({
        pageTitle: "User management",
        activePath: "/pages/admin/users.html"
    });
    if (!state.me) {
        return;
    }

    try {
        state.roles = await api.get("/api/roles");
        applyRoleFilterOptions();
    } catch (error) {
        showError("users-alert", error?.message || "Role lookup failed. Reload the page.");
    }

    await loadUsers();
}

initialise();