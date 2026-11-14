import { api } from "../core/api.js";
import { fetchMe, login } from "../core/auth.js";
import { setBusy } from "../core/ui.js";

const alertBox = document.getElementById("login-alert");
const form = document.getElementById("login-form");
const submit = document.getElementById("login-submit");
const registrationLink = document.getElementById("registration-link");
const passwordInput = document.getElementById("password");
const showPassword = document.getElementById("show-password");

function showAlert(message, tone = "warning") {
    if (!alertBox) {
        return;
    }
    alertBox.className = `alert alert--${tone} mt-4`;
    alertBox.textContent = message;
    alertBox.hidden = false;
}

async function initialise() {
    const params = new URLSearchParams(window.location.search);
    if (params.get("session") === "expired") {
        showAlert("Your session has ended. Sign in again to continue.", "warning");
    }

    try {
        const me = await fetchMe();
        if (me) {
            window.location.replace("/app.html");
            return;
        }
    } catch {
        // A network error is surfaced when the sign-in request itself fails.
    }

    try {
        const status = await api.get("/api/auth/registration-status");
        if (registrationLink && status && status.enabled) {
            registrationLink.hidden = false;
        }
    } catch {
        // Registration availability is optional on the sign-in page.
    }
}

showPassword?.addEventListener("change", () => {
    passwordInput.type = showPassword.checked ? "text" : "password";
});

form?.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (!form.reportValidity()) {
        return;
    }
    if (alertBox) {
        alertBox.hidden = true;
    }

    const username = document.getElementById("username").value.trim();
    const password = passwordInput.value;
    setBusy(submit, true, "Signing in…");
    try {
        const me = await login(username, password);
        window.location.assign(me?.mustChangePassword ? "/app.html#security" : "/app.html");
    } catch (error) {
        showAlert(
            error?.message || "Sign-in failed. Check your username and password and try again.",
            "danger"
        );
        passwordInput.select();
    } finally {
        setBusy(submit, false);
    }
});

initialise();