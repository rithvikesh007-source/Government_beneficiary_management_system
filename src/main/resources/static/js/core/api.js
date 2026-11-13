/* ==========================================================================
   GSBMS API client
   - same-origin session cookie
   - CSRF header on state-changing requests
   - consistent error objects for the UI
   ========================================================================== */

const CSRF_COOKIE_NAME = "XSRF-TOKEN";
const CSRF_HEADER_NAME = "X-XSRF-TOKEN";

export class ApiError extends Error {
    constructor(status, body, fallbackMessage) {
        super(
            (body && typeof body === "object" && body.message) ||
            fallbackMessage ||
            `Request failed with status ${status}`
        );
        this.name = "ApiError";
        this.status = status;
        this.code = (body && typeof body === "object" && body.code) || "REQUEST_FAILED";
        this.data = body;
        this.fieldErrors =
            (body && typeof body === "object" && Array.isArray(body.fieldErrors) && body.fieldErrors) || [];
    }

    get isUnauthenticated() {
        return this.status === 401;
    }

    get isForbidden() {
        return this.status === 403;
    }
}

function readCookie(name) {
    const prefix = `${name}=`;
    const parts = document.cookie ? document.cookie.split("; ") : [];
    for (const part of parts) {
        if (part.startsWith(prefix)) {
            return decodeURIComponent(part.substring(prefix.length));
        }
    }
    return null;
}

async function request(path, { method = "GET", body, headers = {}, signal } = {}) {
    const requestHeaders = { Accept: "application/json", ...headers };
    const options = {
        method,
        credentials: "same-origin",
        headers: requestHeaders,
        signal
    };

    if (body !== undefined && body !== null) {
        if (body instanceof FormData) {
            options.body = body;
        } else {
            requestHeaders["Content-Type"] = "application/json";
            options.body = JSON.stringify(body);
        }
    }

    if (!["GET", "HEAD", "OPTIONS"].includes(method.toUpperCase())) {
        const token = readCookie(CSRF_COOKIE_NAME);
        if (token) {
            requestHeaders[CSRF_HEADER_NAME] = token;
        }
    }

    let response;
    try {
        response = await fetch(path, options);
    } catch (error) {
        throw new ApiError(0, null, "Network request failed. Check your connection and try again.");
    }

    if (response.status === 204) {
        return null;
    }

    const text = await response.text();
    let data = null;
    if (text) {
        try {
            data = JSON.parse(text);
        } catch {
            data = text;
        }
    }

    if (!response.ok) {
        throw new ApiError(response.status, data);
    }
    return data;
}

export const api = {
    get: (path, options) => request(path, { ...options, method: "GET" }),
    post: (path, body, options) => request(path, { ...options, method: "POST", body }),
    put: (path, body, options) => request(path, { ...options, method: "PUT", body }),
    patch: (path, body, options) => request(path, { ...options, method: "PATCH", body }),
    delete: (path, options) => request(path, { ...options, method: "DELETE" })
};

/** Ensures a CSRF cookie exists before the first state-changing request. */
export async function primeCsrfToken() {
    if (readCookie(CSRF_COOKIE_NAME)) {
        return;
    }
    await fetch("/api/auth/csrf", { credentials: "same-origin", headers: { Accept: "application/json" } });
}