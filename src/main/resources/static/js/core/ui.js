/* ==========================================================================
   Shared UI helpers: escaping, toasts, formatting, busy states
   ========================================================================== */

const TOAST_TONES = new Set(["info", "success", "warning", "danger"]);

export function escapeHtml(value) {
    return String(value ?? "")
        .replaceAll("&", "&amp;")
        .replaceAll("<", "&lt;")
        .replaceAll(">", "&gt;")
        .replaceAll('"', "&quot;")
        .replaceAll("'", "&#39;");
}

export function toast(message, tone = "info", timeoutMs = 4500) {
    const container = document.getElementById("toast-container") ?? createContainer();
    const element = document.createElement("div");
    element.className = `toast toast--${TOAST_TONES.has(tone) ? tone : "info"}`;
    element.setAttribute("role", tone === "danger" ? "alert" : "status");
    element.textContent = message;
    container.appendChild(element);

    window.setTimeout(() => {
        element.remove();
    }, timeoutMs);
}

function createContainer() {
    const container = document.createElement("div");
    container.id = "toast-container";
    container.className = "toast-container";
    container.setAttribute("aria-live", "polite");
    container.setAttribute("aria-atomic", "true");
    document.body.appendChild(container);
    return container;
}

export function formatDateTime(value) {
    if (!value) {
        return "—";
    }
    const date = value instanceof Date ? value : new Date(value);
    if (Number.isNaN(date.getTime())) {
        return "—";
    }
    return new Intl.DateTimeFormat(undefined, {
        dateStyle: "medium",
        timeStyle: "short"
    }).format(date);
}

export function setBusy(button, busy, busyLabel = "Working…") {
    if (!button) {
        return;
    }
    if (busy) {
        if (!button.dataset.originalLabel) {
            button.dataset.originalLabel = button.textContent.trim();
        }
        button.disabled = true;
        button.textContent = busyLabel;
        return;
    }
    button.disabled = false;
    if (button.dataset.originalLabel) {
        button.textContent = button.dataset.originalLabel;
        delete button.dataset.originalLabel;
    }
}

export function showFieldErrors(form, fieldErrors) {
    if (!form) {
        return;
    }
    form.querySelectorAll("[data-error-for]").forEach((node) => node.remove());
    form.querySelectorAll(".is-invalid").forEach((node) => node.classList.remove("is-invalid"));

    for (const error of fieldErrors ?? []) {
        const field = form.querySelector(`[name="${CSS.escape(error.field)}"]`);
        if (!field) {
            continue;
        }
        field.classList.add("is-invalid");
        field.setAttribute("aria-invalid", "true");
        const message = document.createElement("p");
        message.className = "field-error";
        message.dataset.errorFor = error.field;
        message.textContent = error.message;
        field.insertAdjacentElement("afterend", message);
    }
}