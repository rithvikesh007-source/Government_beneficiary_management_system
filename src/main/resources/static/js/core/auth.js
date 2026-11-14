/* ==========================================================================
   Session helpers shared by every page.
   ========================================================================== */

import { api, primeCsrfToken } from "./api.js";

export const ROLE_LABELS = Object.freeze({
    BENEFICIARY: "Beneficiary",
    DATA_ENTRY_OPERATOR: "Data Entry Operator",
    VERIFIER: "Verifier",
    SCHEME_OFFICER: "Scheme Officer",
    DISBURSEMENT_OFFICER: "Disbursement Officer",
    REPORT_OFFICER: "Report Officer",
    ADMINISTRATOR: "Administrator"
});

export const ROLE_DESCRIPTIONS = Object.freeze({
    BENEFICIARY: "Apply for schemes, upload documents and track your applications.",
    DATA_ENTRY_OPERATOR: "Register and maintain beneficiary records and applications.",
    VERIFIER: "Check uploaded documents and complete the verification stage.",
    SCHEME_OFFICER: "Review verified applications and record scheme decisions.",
    DISBURSEMENT_OFFICER: "Record benefit instalments and update payment status.",
    REPORT_OFFICER: "Explore operational dashboards and export reports.",
    ADMINISTRATOR: "Manage users, roles, schemes, settings and the audit log."
});

export function roleLabel(code) {
    return ROLE_LABELS[code] ?? code;
}

export function roleLabels(me) {
    return (me?.roles ?? []).map(roleLabel);
}

export function primaryRole(me) {
    return me?.roles?.[0] ?? null;
}

/** Returns the current session profile, or null for an anonymous visitor. */
export async function fetchMe() {
    try {
        return await api.get("/api/auth/me");
    } catch (error) {
        if (error.status === 401) {
            return null;
        }
        throw error;
    }
}

/** Redirects anonymous visitors to sign-in and returns null. */
export async function requireSession() {
    const me = await fetchMe();
    if (!me) {
        window.location.replace("/index.html?session=expired");
        return null;
    }
    return me;
}

export async function login(username, password) {
    return withCsrfRetry(() => api.post("/api/auth/login", { username, password }));
}

export async function register(payload) {
    return withCsrfRetry(() => api.post("/api/auth/register", payload));
}

export async function changePassword(payload) {
    return withCsrfRetry(() => api.post("/api/auth/change-password", payload));
}

export async function logout() {
    try {
        await withCsrfRetry(() => api.post("/api/auth/logout"));
    } catch (error) {
        if (error.status !== 401) {
            // The local session is discarded even if the server call failed.
            console.warn("Logout request failed", error);
        }
    }
    window.location.assign("/index.html");
}

/**
 * Retries once after refreshing the CSRF cookie. This covers the case where a
 * stale cookie survived a server restart or a session expiry.
 */
async function withCsrfRetry(operation) {
    await primeCsrfToken();
    try {
        return await operation();
    } catch (error) {
        if (error.code !== "CSRF_TOKEN_INVALID") {
            throw error;
        }
        await fetch("/api/auth/csrf", {
            credentials: "same-origin",
            headers: { Accept: "application/json" }
        });
        return operation();
    }
}