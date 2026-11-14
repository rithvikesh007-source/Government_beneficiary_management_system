import { api, ApiError } from "../core/api.js";
import { fetchMe, register } from "../core/auth.js";
import { setBusy, showFieldErrors } from "../core/ui.js";

const form = document.getElementById("register-form");
const submit = document.getElementById("register-submit");
const alertBox = document.getElementById("register-alert");
const closedBox = document.getElementById("registration-closed");

function showAlert(message) {
    if (!alertBox) {
        return;
    }
    alertBox.textContent = message;
    alertBox.hidden = false;
}

function hideAlert() {
    if (alertBox) {
        alertBox.hidden = true;
        alertBox.textContent = "";
    }
}

function clearFieldErrors() {
    form?.querySelectorAll("[data-error-for]").forEach((node) => node.remove());
    form?.querySelectorAll(".is-invalid").forEach((node) => node.classList.remove("is-invalid"));
}

function closeRegistration(message) {
    if (closedBox) {
        closedBox.textContent = message || closedBox.textContent;
        closedBox.hidden = false;
    }
    if (form) {
        form.hidden = true;
    }
}

async function initialise() {
    const me = await fetchMe().catch(() => null);
    if (me) {
        window.location.replace("/app.html");
        return;
    }

    const dateOfBirth = document.getElementById("dateOfBirth");
    if (dateOfBirth) {
        dateOfBirth.max = new Date().toISOString().slice(0, 10);
    }

    try {
        const status = await api.get("/api/auth/registration-status");
        if (status && !status.enabled) {
            closeRegistration();
        }
    } catch {
        // If availability cannot be checked, the submit request remains authoritative.
    }
}

form?.addEventListener("submit", async (event) => {
    event.preventDefault();
    hideAlert();
    clearFieldErrors();
    if (!form.reportValidity()) {
        return;
    }

    const password = document.getElementById("password").value;
    const confirmPassword = document.getElementById("confirmPassword").value;
    if (password !== confirmPassword) {
        showAlert("The two password fields do not match.");
        document.getElementById("confirmPassword").focus();
        return;
    }

    const payload = {
        username: document.getElementById("username").value.trim(),
        email: document.getElementById("email").value.trim(),
        password,
        confirmPassword,
        fullName: document.getElementById("fullName").value.trim(),
        dateOfBirth: document.getElementById("dateOfBirth").value,
        gender: document.getElementById("gender").value,
        phone: document.getElementById("phone").value.trim(),
        addressLine: document.getElementById("addressLine").value.trim(),
        district: document.getElementById("district").value.trim(),
        state: document.getElementById("state").value.trim(),
        pincode: document.getElementById("pincode").value.trim(),
        annualIncome: document.getElementById("annualIncome").value,
        category: document.getElementById("category").value,
        occupation: document.getElementById("occupation").value.trim() || null
    };

    setBusy(submit, true, "Creating account…");
    try {
        await register(payload);
        window.location.assign("/app.html?welcome=registered");
    } catch (error) {
        if (error instanceof ApiError && error.fieldErrors.length > 0) {
            showFieldErrors(form, error.fieldErrors);
            showAlert("Some details need attention. Review the highlighted fields.");
        } else if (error instanceof ApiError && error.code === "REGISTRATION_DISABLED") {
            closeRegistration(error.message);
            hideAlert();
        } else {
            showAlert(error?.message || "Registration failed. Please try again.");
        }
    } finally {
        setBusy(submit, false);
    }
});

initialise();