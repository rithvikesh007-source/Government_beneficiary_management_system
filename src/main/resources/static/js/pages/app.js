/* ==========================================================================
   app.js — Overview page: profile, password change, system dashboard, notifications
   ========================================================================== */

import { changePassword, ROLE_DESCRIPTIONS, roleLabel } from "../core/auth.js";
import { initShell } from "../core/shell.js";
import { api } from "../core/api.js";
import { formatDateTime, setBusy, showFieldErrors, toast } from "../core/ui.js";

/* ------------------------------------------------------------------ */
/* Cached elements                                                      */
/* ------------------------------------------------------------------ */

const el = {
    alert: document.getElementById("app-alert"),
    mustChange: document.getElementById("must-change-banner"),
    welcome: document.getElementById("welcome-name"),
    statStatus: document.getElementById("stat-status"),
    statRole: document.getElementById("stat-role"),
    statLastLogin: document.getElementById("stat-last-login"),
    statBeneficiary: document.getElementById("stat-beneficiary"),
    profileUsername: document.getElementById("profile-username"),
    profileName: document.getElementById("profile-name"),
    profileEmail: document.getElementById("profile-email"),
    profilePhone: document.getElementById("profile-phone"),
    profileRoles: document.getElementById("profile-roles"),
    roleDescriptions: document.getElementById("role-descriptions"),
    adminTools: document.getElementById("admin-tools"),
    passwordForm: document.getElementById("change-password-form"),
    passwordAlert: document.getElementById("password-alert"),
    passwordSubmit: document.getElementById("password-submit"),
    // Role-shaped dashboard
    roleDashboard: document.getElementById("role-dashboard"),
    dashboardLoading: document.getElementById("dashboard-loading"),
    dashboardError: document.getElementById("dashboard-error"),
    dashboardDate: document.getElementById("dashboard-date"),
    personalCards: document.getElementById("personal-cards"),
    queueSection: document.getElementById("queue-section"),
    queueGrid: document.getElementById("queue-grid"),
    systemSection: document.getElementById("system-section"),
    dashboardCards: document.getElementById("dashboard-cards"),
    // Notification bell & panel
    notifBell: document.getElementById("notif-bell"),
    notifBadge: document.getElementById("notif-badge"),
    notifPanel: document.getElementById("notif-panel"),
    notifBackdrop: document.getElementById("notif-backdrop"),
    notifList: document.getElementById("notif-list"),
    notifMarkAll: document.getElementById("notif-mark-all"),
    notifClose: document.getElementById("notif-close")
};

/* ------------------------------------------------------------------ */
/* Profile                                                             */
/* ------------------------------------------------------------------ */

function statusBadge(status) {
    const tones = { ACTIVE: "success", INACTIVE: "neutral", LOCKED: "danger" };
    const labels = { ACTIVE: "Active", INACTIVE: "Inactive", LOCKED: "Locked" };
    if (!el.statStatus) return;
    el.statStatus.className =
        `stat-card__value stat-card__value--small badge badge--${tones[status] ?? "neutral"}`;
    el.statStatus.textContent = labels[status] ?? status ?? "Unknown";
}

function applyProfile(me) {
    if (el.welcome) el.welcome.textContent = `Welcome, ${me.fullName}`;
    statusBadge(me.status);
    if (el.statRole) el.statRole.textContent = roleLabel(me.roles?.[0]);
    if (el.statLastLogin) el.statLastLogin.textContent = formatDateTime(me.lastLoginAt);
    if (el.statBeneficiary) el.statBeneficiary.textContent = me.beneficiaryCode ?? "Not linked";
    setText(el.profileUsername, me.username);
    setText(el.profileName, me.fullName);
    setText(el.profileEmail, me.email);
    setText(el.profilePhone, me.phone || "—");
    setText(el.profileRoles, (me.roles ?? []).map(roleLabel).join(", ") || "—");

    if (el.roleDescriptions) {
        el.roleDescriptions.innerHTML = (me.roles ?? []).map((role) => {
            const label = roleLabel(role);
            const description = ROLE_DESCRIPTIONS[role] ?? "No description available.";
            return `<li><span class="strong">${esc(label)}</span> — ${esc(description)}</li>`;
        }).join("");
    }
    if (el.adminTools) {
        el.adminTools.hidden = !(me.roles ?? []).includes("ADMINISTRATOR");
    }
    if (el.mustChange) {
        el.mustChange.hidden = !me.mustChangePassword;
    }
}

/* ------------------------------------------------------------------ */
/* Role-shaped dashboard                                               */
/* ------------------------------------------------------------------ */

async function loadDashboard() {
    if (!el.roleDashboard) return;
    el.roleDashboard.hidden = false;
    setHidden(el.dashboardLoading, false);
    setHidden(el.dashboardError, true);
    setHidden(el.personalCards, true);
    setHidden(el.queueSection, true);
    setHidden(el.systemSection, true);
    setHidden(el.dashboardCards, true);

    try {
        const data = await api.get("/api/reports/dashboard");
        await renderDashboard(data);
    } catch (err) {
        setHidden(el.dashboardLoading, true);
        if (el.dashboardError) {
            el.dashboardError.textContent = err.message || "Dashboard data could not be loaded.";
            el.dashboardError.hidden = false;
        }
    }
}

function renderDashboard(data) {
    setHidden(el.dashboardLoading, true);
    if (el.dashboardDate && data.reportDate) {
        el.dashboardDate.textContent = `As of ${data.reportDate}`;
    }

    if (data.scope === "BENEFICIARY" && data.personal) {
        renderPersonal(data.personal);
        return;
    }

    renderQueues(data.queues ?? []);

    if (data.system) {
        renderSystem(data.system);
        setHidden(el.systemSection, false);
        // The summary is already usable; a chart failure must not hide it.
        loadAppStatusChart().catch(() => {});
        loadDisbursementChart().catch(() => {});
    }
}

function renderPersonal(d) {
    setStatCard("pd-total-applications", d.totalApplications);
    setStatMeta("pd-drafts", `${d.draftApplications} draft${d.draftApplications === 1 ? "" : "s"}`);
    setStatCard("pd-pending", d.pendingApplications);
    setStatCard("pd-approved", d.approvedApplications);
    setStatMeta("pd-rejected", `${d.rejectedApplications} rejected`);
    setStatCard("pd-received", money(d.receivedAmount));
    setHidden(el.personalCards, false);
}

function renderQueues(queues) {
    if (!el.queueGrid) return;
    if (queues.length === 0) {
        el.queueGrid.innerHTML = `<p class="muted small">No work queues are defined for this role.</p>`;
    } else {
        el.queueGrid.innerHTML = queues.map(queue => {
            const href = safeLink(queue.link);
            const tag = href ? "a" : "div";
            const linkPart = href ? ` href="${esc(href)}"` : "";
            return `<${tag} class="queue-card"${linkPart}>
                <span class="queue-card__label">${esc(queue.label)}</span>
                <span class="queue-card__value">${esc(queue.count)}</span>
                <span class="queue-card__link">${href ? "Open queue →" : "No workspace link"}</span>
            </${tag}>`;
        }).join("");
    }
    setHidden(el.queueSection, false);
}

function renderSystem(d) {
    setStatCard("ds-total-beneficiaries", d.totalBeneficiaries);
    setStatMeta("ds-active-beneficiaries", `${d.activeBeneficiaries} active`);
    setStatCard("ds-active-schemes", d.activeSchemes);
    setStatMeta("ds-total-schemes", `${d.totalSchemes} total`);
    setStatCard("ds-total-applications", d.totalApplications);
    setStatMeta("ds-pending-applications", `${d.pendingApplications} pending`);
    setStatCard("ds-approved-applications", d.approvedApplications);
    setStatMeta("ds-rejected-applications", `${d.rejectedApplications} rejected`);
    setStatCard("ds-pending-disbursements", d.pendingDisbursements);
    setStatCard("ds-completed-disbursements", d.completedDisbursements);
    setStatCard("ds-total-disbursed", money(d.totalDisbursedAmount));
    setStatCard("ds-unread-notifs", d.unreadNotifications);
    setHidden(el.dashboardCards, false);
}

async function loadAppStatusChart() {
    const section = document.getElementById("app-status-section");
    const wrapper = document.getElementById("app-status-table-wrapper");
    if (!section || !wrapper) return;

    const rows = await api.get("/api/reports/applications/by-status");
    if (!rows || rows.length === 0) return;

    const max = Math.max(...rows.map(r => r.total), 1);
    const STATUS_LABELS = {
        DRAFT: "Draft", SUBMITTED: "Submitted", UNDER_VERIFICATION: "Under Verification",
        NEEDS_CORRECTION: "Needs Correction", VERIFIED: "Verified",
        UNDER_REVIEW: "Under Review", APPROVED: "Approved", REJECTED: "Rejected",
        PENDING_DISBURSEMENT: "Pending Disbursement", PARTIALLY_DISBURSED: "Partially Disbursed",
        DISBURSED: "Disbursed", WITHDRAWN: "Withdrawn", CANCELLED: "Cancelled", CLOSED: "Closed"
    };
    const html = `<div class="bar-chart">${rows.map(r =>
        `<div class="bar-chart__row">
            <span class="bar-chart__label">${esc(STATUS_LABELS[r.status] ?? r.status)}</span>
            <div class="bar-chart__track">
                <div class="bar-chart__fill" style="width:${Math.round(r.total / max * 100)}%"></div>
            </div>
            <span class="bar-chart__count">${r.total}</span>
         </div>`
    ).join("")}</div>`;
    wrapper.innerHTML = html;
    section.hidden = false;
}

async function loadDisbursementChart() {
    const section = document.getElementById("disbursement-section");
    const wrapper = document.getElementById("disbursement-table-wrapper");
    if (!section || !wrapper) return;

    const rows = await api.get("/api/reports/disbursements/summary");
    if (!rows || rows.length === 0) return;

    const max = Math.max(...rows.map(r => r.count), 1);
    const STATUS_LABELS = { PENDING: "Pending", COMPLETED: "Completed", PARTIAL: "Partial", FAILED: "Failed" };
    const html = `<div class="bar-chart">${rows.map(r =>
        `<div class="bar-chart__row">
            <span class="bar-chart__label">${esc(STATUS_LABELS[r.paymentStatus] ?? r.paymentStatus)}</span>
            <div class="bar-chart__track">
                <div class="bar-chart__fill" style="width:${Math.round(r.count / max * 100)}%"></div>
            </div>
            <span class="bar-chart__count">${r.count} (₹${Number(r.totalAmount || 0).toLocaleString("en-IN", { minimumFractionDigits: 2 })})</span>
         </div>`
    ).join("")}</div>`;
    wrapper.innerHTML = html;
    section.hidden = false;
}

/* ------------------------------------------------------------------ */
/* Notification panel                                                  */
/* ------------------------------------------------------------------ */

let notifPollTimer = null;
let notifPanelOpen = false;

function openNotifPanel() {
    notifPanelOpen = true;
    if (el.notifPanel) { el.notifPanel.hidden = false; }
    if (el.notifBackdrop) { el.notifBackdrop.hidden = false; }
    loadNotifPanel();
}

function closeNotifPanel() {
    notifPanelOpen = false;
    if (el.notifPanel) { el.notifPanel.hidden = true; }
    if (el.notifBackdrop) { el.notifBackdrop.hidden = true; }
}

async function loadNotifPanel() {
    if (!el.notifList) return;
    el.notifList.innerHTML = `<p class="muted small" style="padding:16px">Loading…</p>`;
    try {
        const data = await api.get("/api/notifications?size=30");
        renderNotifList(data.content ?? []);
    } catch {
        el.notifList.innerHTML = `<p class="muted small" style="padding:16px">Could not load notifications.</p>`;
    }
}

function renderNotifList(items) {
    if (!el.notifList) return;
    if (!items || items.length === 0) {
        el.notifList.innerHTML = `<p class="muted small" style="padding:16px">No notifications.</p>`;
        return;
    }
    el.notifList.innerHTML = items.map(n => `
        <div class="notif-item ${n.read ? "" : "notif-item--unread"}" data-id="${n.id}">
            ${n.read ? "" : `<span class="notif-item__dot" aria-hidden="true"></span>`}
            <div class="notif-item__body" style="${n.read ? "padding-left:18px" : ""}">
                <div class="notif-item__title">${esc(n.title)}</div>
                <div class="notif-item__message">${esc(n.message)}</div>
                <div class="notif-item__time">${formatDateTime(n.createdAt)}</div>
            </div>
        </div>
    `).join("");

    // Click on unread item marks it read
    el.notifList.querySelectorAll(".notif-item--unread").forEach(item => {
        item.addEventListener("click", () => markNotifRead(item));
    });
}

async function markNotifRead(item) {
    const id = item.getAttribute("data-id");
    try {
        await api.patch(`/api/notifications/${id}/read`);
        item.classList.remove("notif-item--unread");
        item.querySelector(".notif-item__dot")?.remove();
        await refreshBadge();
    } catch { /* ignore */ }
}

async function refreshBadge() {
    try {
        const data = await api.get("/api/notifications/unread-count");
        const count = data.count ?? 0;
        if (el.notifBadge) {
            el.notifBadge.textContent = count > 99 ? "99+" : String(count);
            el.notifBadge.hidden = count === 0;
        }
        // Schedule next poll
        if (notifPollTimer) clearTimeout(notifPollTimer);
        const interval = (data.pollSeconds ?? 30) * 1000;
        notifPollTimer = setTimeout(refreshBadge, interval);
    } catch { /* ignore */ }
}

/* ------------------------------------------------------------------ */
/* Password change form                                                */
/* ------------------------------------------------------------------ */

function clearPasswordAlert() {
    if (el.passwordAlert) {
        el.passwordAlert.hidden = true;
        el.passwordAlert.textContent = "";
    }
}

el.passwordForm?.addEventListener("submit", async (event) => {
    event.preventDefault();
    clearPasswordAlert();
    showFieldErrors(el.passwordForm, []);
    if (!el.passwordForm.reportValidity()) return;

    const currentPassword = document.getElementById("currentPassword").value;
    const newPassword = document.getElementById("newPassword").value;
    const confirmNewPassword = document.getElementById("confirmNewPassword").value;
    if (newPassword !== confirmNewPassword) {
        if (el.passwordAlert) {
            el.passwordAlert.textContent = "The two new password fields do not match.";
            el.passwordAlert.hidden = false;
        }
        document.getElementById("confirmNewPassword").focus();
        return;
    }

    setBusy(el.passwordSubmit, true, "Updating…");
    try {
        await changePassword({ currentPassword, newPassword, confirmNewPassword });
        el.passwordForm.reset();
        if (el.mustChange) el.mustChange.hidden = true;
        toast("Password updated. Use the new password at your next sign-in.", "success");
    } catch (error) {
        if (error.status === 401) {
            window.location.replace("/index.html?session=expired");
            return;
        }
        if (el.passwordAlert) {
            el.passwordAlert.textContent = error?.message || "The password could not be updated.";
            el.passwordAlert.hidden = false;
        }
        showFieldErrors(el.passwordForm, error.fieldErrors ?? []);
    } finally {
        setBusy(el.passwordSubmit, false);
    }
});

/* ------------------------------------------------------------------ */
/* Notification bell wiring                                            */
/* ------------------------------------------------------------------ */

el.notifBell?.addEventListener("click", () => {
    if (notifPanelOpen) {
        closeNotifPanel();
    } else {
        openNotifPanel();
    }
});

el.notifClose?.addEventListener("click", closeNotifPanel);
el.notifBackdrop?.addEventListener("click", closeNotifPanel);

el.notifMarkAll?.addEventListener("click", async () => {
    try {
        await api.patch("/api/notifications/read-all");
        await loadNotifPanel();
        await refreshBadge();
        toast("All notifications marked as read.", "success");
    } catch (err) {
        toast(err.message || "Could not mark all as read.", "danger");
    }
});

/* ------------------------------------------------------------------ */
/* Helpers                                                             */
/* ------------------------------------------------------------------ */

function setText(element, value) {
    if (element) element.textContent = value ?? "—";
}

function setStatCard(id, value) {
    const el = document.getElementById(id);
    if (el) el.textContent = value ?? "—";
}

function setStatMeta(id, value) {
    const el = document.getElementById(id);
    if (el) el.textContent = value ?? "";
}

function setHidden(element, hidden) {
    if (element) element.hidden = hidden;
}

/** Only same-origin relative paths returned by the server may become links. */
function safeLink(value) {
    const link = String(value ?? "");
    return link.startsWith("/") && !link.startsWith("//") ? link : null;
}

function money(value) {
    if (value == null) return "—";
    return `₹${Number(value).toLocaleString("en-IN", {
        minimumFractionDigits: 2,
        maximumFractionDigits: 2
    })}`;
}

function esc(value) {
    return String(value ?? "")
        .replaceAll("&", "&amp;")
        .replaceAll("<", "&lt;")
        .replaceAll(">", "&gt;")
        .replaceAll('"', "&quot;")
        .replaceAll("'", "&#39;");
}

/* ------------------------------------------------------------------ */
/* Initialise                                                          */
/* ------------------------------------------------------------------ */

async function initialise() {
    const me = await initShell({ pageTitle: "Overview", activePath: "/app.html" });
    if (!me) return;

    applyProfile(me);

    // The endpoint shapes the payload for this account; a beneficiary never
    // receives organisation-wide totals.
    await loadDashboard();

    // Start notification badge polling
    await refreshBadge();

    const params = new URLSearchParams(window.location.search);
    if (params.get("welcome") === "registered") {
        toast("Your beneficiary account is ready. Welcome to GSBMS.", "success");
    }

    if (me.mustChangePassword && window.location.hash === "#security") {
        document.getElementById("security")?.scrollIntoView({ block: "start" });
    }
}

initialise();