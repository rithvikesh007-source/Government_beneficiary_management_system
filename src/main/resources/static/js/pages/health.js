import { api, ApiError } from "../core/api.js";

const elements = {
    refresh: document.getElementById("refresh-btn"),
    spinner: document.getElementById("refresh-spinner"),
    apiState: document.getElementById("api-state"),
    dbState: document.getElementById("db-state"),
    versionState: document.getElementById("version-state"),
    lastChecked: document.getElementById("last-checked"),
    error: document.getElementById("status-error")
};

function badge(element, tone, text) {
    if (!element) {
        return;
    }
    element.className = `badge badge--${tone}`;
    element.textContent = text;
}

function applyHealth(data) {
    const healthy = data && data.status === "UP";
    badge(elements.apiState, healthy ? "success" : "warning", healthy ? "Operational" : "Degraded");
    badge(elements.dbState, data && data.database === "UP" ? "success" : "danger",
        data && data.database === "UP" ? "Connected" : "Unavailable");
    badge(elements.versionState, "info", data && data.version ? `v${data.version}` : "Unknown");
}

function timestamp() {
    return new Intl.DateTimeFormat(undefined, {
        dateStyle: "medium",
        timeStyle: "medium"
    }).format(new Date());
}

async function refresh() {
    if (elements.refresh) {
        elements.refresh.disabled = true;
    }
    if (elements.spinner) {
        elements.spinner.hidden = false;
    }
    if (elements.error) {
        elements.error.hidden = true;
        elements.error.textContent = "";
    }
    badge(elements.apiState, "neutral", "Checking…");
    badge(elements.dbState, "neutral", "Checking…");

    try {
        const data = await api.get("/api/health");
        applyHealth(data);
    } catch (error) {
        if (error instanceof ApiError && error.data && typeof error.data === "object") {
            applyHealth(error.data);
            if (elements.error) {
                elements.error.hidden = false;
                elements.error.textContent =
                    `The backend reported a problem (HTTP ${error.status}): ${error.message}`;
            }
        } else {
            badge(elements.apiState, "danger", "Unreachable");
            badge(elements.dbState, "danger", "Unknown");
            badge(elements.versionState, "neutral", "Unknown");
            if (elements.error) {
                elements.error.hidden = false;
                elements.error.textContent =
                    "Could not reach the backend. Confirm the application is running and reload this page.";
            }
        }
    } finally {
        if (elements.refresh) {
            elements.refresh.disabled = false;
        }
        if (elements.spinner) {
            elements.spinner.hidden = true;
        }
        if (elements.lastChecked) {
            elements.lastChecked.textContent = timestamp();
        }
    }
}

elements.refresh?.addEventListener("click", refresh);
refresh();