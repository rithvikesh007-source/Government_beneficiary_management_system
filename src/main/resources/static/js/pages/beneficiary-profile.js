import { api, ApiError } from "../core/api.js";
import { initShell } from "../core/shell.js";
import { formatDateTime, setBusy, showFieldErrors, toast } from "../core/ui.js";

const elements = {
    alert: document.getElementById("profile-alert"),
    loading: document.getElementById("profile-loading"),
    content: document.getElementById("profile-content"),
    heading: document.getElementById("profile-heading-name"),
    status: document.getElementById("profile-status"),
    code: document.getElementById("profile-code"),
    name: document.getElementById("profile-name"),
    dob: document.getElementById("profile-dob"),
    gender: document.getElementById("profile-gender"),
    category: document.getElementById("profile-category"),
    income: document.getElementById("profile-income"),
    registered: document.getElementById("profile-registered"),
    username: document.getElementById("profile-username"),
    lastLogin: document.getElementById("profile-last-login"),
    form: document.getElementById("profile-form"),
    submit: document.getElementById("profile-submit")
};

const categoryLabels = {
    GENERAL: "General",
    OBC: "OBC",
    SC: "SC",
    ST: "ST",
    EWS: "EWS"
};

function setText(element, value) {
    if (element) {
        element.textContent = value ?? "—";
    }
}

function applyProfile(record) {
    setText(elements.heading, record.fullName);
    if (elements.status) {
        elements.status.className = `badge badge--${record.status === "ACTIVE" ? "success" : "neutral"}`;
        elements.status.textContent = record.status === "ACTIVE" ? "Active record" : "Inactive record";
    }
    setText(elements.code, record.beneficiaryCode);
    setText(elements.name, record.fullName);
    setText(elements.dob, `${record.dateOfBirth} (${record.age} years)`);
    setText(elements.gender, record.gender ? record.gender.charAt(0) + record.gender.slice(1).toLowerCase() : "—");
    setText(elements.category, categoryLabels[record.category] ?? record.category);
    setText(elements.income, record.annualIncome === null || record.annualIncome === undefined
        ? "—"
        : `₹${Number(record.annualIncome).toLocaleString(undefined, { maximumFractionDigits: 2 })}`);
    setText(elements.registered, formatDateTime(record.registeredAt));
    setText(elements.username, record.username ? `@${record.username}` : "Not linked");

    setValue("profile-phone", record.phone);
    setValue("profile-email", record.email);
    setValue("profile-address", record.addressLine);
    setValue("profile-district", record.district);
    setValue("profile-state", record.state);
    setValue("profile-pincode", record.pincode);
    setValue("profile-occupation", record.occupation);
}

function setValue(id, value) {
    const element = document.getElementById(id);
    if (element) {
        element.value = value ?? "";
    }
}

function showError(message) {
    if (!elements.alert) {
        return;
    }
    elements.alert.textContent = message;
    elements.alert.hidden = false;
}

function clearErrors() {
    if (elements.alert) {
        elements.alert.hidden = true;
        elements.alert.textContent = "";
    }
    elements.form?.querySelectorAll("[data-error-for]").forEach((node) => node.remove());
    elements.form?.querySelectorAll(".is-invalid").forEach((node) => node.classList.remove("is-invalid"));
}

async function loadProfile() {
    try {
        const record = await api.get("/api/beneficiaries/me");
        applyProfile(record);
        if (elements.loading) {
            elements.loading.hidden = true;
        }
        if (elements.content) {
            elements.content.hidden = false;
        }
    } catch (error) {
        if (error.status === 401) {
            window.location.replace("/index.html?session=expired");
            return;
        }
        if (elements.loading) {
            elements.loading.hidden = true;
        }
        showError(error.status === 404
            ? "No beneficiary record is linked to this account yet. Contact an administrator."
            : (error?.message || "Your profile could not be loaded."));
    }
}

elements.form?.addEventListener("submit", async (event) => {
    event.preventDefault();
    clearErrors();
    if (!elements.form.reportValidity()) {
        return;
    }

    const payload = {
        phone: document.getElementById("profile-phone").value.trim(),
        email: document.getElementById("profile-email").value.trim() || null,
        addressLine: document.getElementById("profile-address").value.trim(),
        district: document.getElementById("profile-district").value.trim(),
        state: document.getElementById("profile-state").value.trim(),
        pincode: document.getElementById("profile-pincode").value.trim(),
        occupation: document.getElementById("profile-occupation").value.trim() || null
    };

    setBusy(elements.submit, true, "Saving…");
    try {
        const updated = await api.put("/api/beneficiaries/me", payload);
        applyProfile(updated);
        toast("Contact details updated.", "success");
    } catch (error) {
        if (error instanceof ApiError && error.fieldErrors.length > 0) {
            showFieldErrors(elements.form, error.fieldErrors);
        }
        showError(error?.message || "Your contact details could not be saved.");
    } finally {
        setBusy(elements.submit, false);
    }
});

async function initialise() {
    const me = await initShell({
        pageTitle: "My profile",
        activePath: "/pages/beneficiary/profile.html"
    });
    if (!me) {
        return;
    }
    setText(elements.lastLogin, formatDateTime(me.lastLoginAt));
    await loadProfile();
}

initialise();