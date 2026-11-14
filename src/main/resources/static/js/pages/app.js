import { changePassword, ROLE_DESCRIPTIONS, roleLabel } from "../core/auth.js";
import { initShell } from "../core/shell.js";
import { formatDateTime, setBusy, showFieldErrors, toast } from "../core/ui.js";

const elements = {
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
    passwordSubmit: document.getElementById("password-submit")
};

function statusBadge(status) {
    const tones = { ACTIVE: "success", INACTIVE: "neutral", LOCKED: "danger" };
    const labels = { ACTIVE: "Active", INACTIVE: "Inactive", LOCKED: "Locked" };
    if (!elements.statStatus) {
        return;
    }
    elements.statStatus.className = `stat-card__value stat-card__value--small badge badge--${tones[status] ?? "neutral"}`;
    elements.statStatus.textContent = labels[status] ?? status ?? "Unknown";
}

function applyProfile(me) {
    if (elements.welcome) {
        elements.welcome.textContent = `Welcome, ${me.fullName}`;
    }
    statusBadge(me.status);
    if (elements.statRole) {
        elements.statRole.textContent = roleLabel(me.roles?.[0]);
    }
    if (elements.statLastLogin) {
        elements.statLastLogin.textContent = formatDateTime(me.lastLoginAt);
    }
    if (elements.statBeneficiary) {
        elements.statBeneficiary.textContent = me.beneficiaryCode ?? "Not linked";
    }
    setText(elements.profileUsername, me.username);
    setText(elements.profileName, me.fullName);
    setText(elements.profileEmail, me.email);
    setText(elements.profilePhone, me.phone || "—");
    setText(elements.profileRoles, (me.roles ?? []).map(roleLabel).join(", ") || "—");

    if (elements.roleDescriptions) {
        elements.roleDescriptions.innerHTML = (me.roles ?? []).map((role) => {
            const label = roleLabel(role);
            const description = ROLE_DESCRIPTIONS[role] ?? "No description available.";
            return `<li><span class="strong">${escapeText(label)}</span> — ${escapeText(description)}</li>`;
        }).join("");
    }

    if (elements.adminTools) {
        elements.adminTools.hidden = !(me.roles ?? []).includes("ADMINISTRATOR");
    }
    if (elements.mustChange) {
        elements.mustChange.hidden = !me.mustChangePassword;
    }
}

function setText(element, value) {
    if (element) {
        element.textContent = value ?? "—";
    }
}

function escapeText(value) {
    return String(value ?? "")
        .replaceAll("&", "&amp;")
        .replaceAll("<", "&lt;")
        .replaceAll(">", "&gt;")
        .replaceAll('"', "&quot;")
        .replaceAll("'", "&#39;");
}

function clearPasswordAlert() {
    if (elements.passwordAlert) {
        elements.passwordAlert.hidden = true;
        elements.passwordAlert.textContent = "";
    }
}

elements.passwordForm?.addEventListener("submit", async (event) => {
    event.preventDefault();
    clearPasswordAlert();
    showFieldErrors(elements.passwordForm, []);
    if (!elements.passwordForm.reportValidity()) {
        return;
    }

    const currentPassword = document.getElementById("currentPassword").value;
    const newPassword = document.getElementById("newPassword").value;
    const confirmNewPassword = document.getElementById("confirmNewPassword").value;
    if (newPassword !== confirmNewPassword) {
        if (elements.passwordAlert) {
            elements.passwordAlert.textContent = "The two new password fields do not match.";
            elements.passwordAlert.hidden = false;
        }
        document.getElementById("confirmNewPassword").focus();
        return;
    }

    setBusy(elements.passwordSubmit, true, "Updating…");
    try {
        await changePassword({ currentPassword, newPassword, confirmNewPassword });
        elements.passwordForm.reset();
        if (elements.mustChange) {
            elements.mustChange.hidden = true;
        }
        toast("Password updated. Use the new password at your next sign-in.", "success");
    } catch (error) {
        if (error.status === 401) {
            window.location.replace("/index.html?session=expired");
            return;
        }
        if (elements.passwordAlert) {
            elements.passwordAlert.textContent = error?.message || "The password could not be updated.";
            elements.passwordAlert.hidden = false;
        }
        showFieldErrors(elements.passwordForm, error.fieldErrors ?? []);
    } finally {
        setBusy(elements.passwordSubmit, false);
    }
});

async function initialise() {
    const me = await initShell({ pageTitle: "Overview", activePath: "/app.html" });
    if (!me) {
        return;
    }
    applyProfile(me);

    const params = new URLSearchParams(window.location.search);
    if (params.get("welcome") === "registered") {
        toast("Your beneficiary account is ready. Welcome to GSBMS.", "success");
    }

    if (me.mustChangePassword && window.location.hash === "#security") {
        document.getElementById("security")?.scrollIntoView({ block: "start" });
    }
}

initialise();