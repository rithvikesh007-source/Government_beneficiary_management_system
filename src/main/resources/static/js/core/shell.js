/* ==========================================================================
   Application shell: role-aware navigation, top bar and sign-out.
   ========================================================================== */

import { logout, primaryRole, requireSession, roleLabel } from "./auth.js";

export async function initShell({ pageTitle, activePath }) {
    const me = await requireSession();
    if (!me) {
        return null;
    }

    document.title = `${pageTitle} · GSBMS`;
    setText("page-title", pageTitle);
    setText("user-name", me.fullName);
    setText("user-role", roleLabel(primaryRole(me)));

    const nav = document.getElementById("sidebar-nav");
    if (nav) {
        nav.innerHTML = navItems(me).map((item) => {
            const current = item.href === activePath
                || (item.href === "/app.html" && activePath === "/app.html");
            return `<a class="sidebar__link" href="${item.href}"`
                + `${current ? ' aria-current="page"' : ""}>${item.label}</a>`;
        }).join("");
    }

    const logoutButton = document.getElementById("logout-button");
    logoutButton?.addEventListener("click", () => logout());

    const menuButton = document.getElementById("mobile-menu-button");
    const sidebar = document.getElementById("sidebar");
    menuButton?.addEventListener("click", () => {
        const open = sidebar?.classList.toggle("is-open") ?? false;
        menuButton.setAttribute("aria-expanded", String(open));
    });
    nav?.addEventListener("click", (event) => {
        if (event.target.closest("a") && sidebar?.classList.contains("is-open")) {
            sidebar.classList.remove("is-open");
            menuButton?.setAttribute("aria-expanded", "false");
        }
    });

    return me;
}

function navItems(me) {
    const items = [
        { href: "/app.html", label: "Overview" },
        { href: "/pages/shared/applications.html", label: "Applications" },
        { href: "/pages/shared/schemes.html", label: "Schemes" }
    ];
    const roles = me.roles ?? [];
    if (roles.includes("BENEFICIARY")) {
        items.push({ href: "/pages/beneficiary/profile.html", label: "My profile" });
    }
    if (roles.includes("ADMINISTRATOR")
            || roles.includes("DATA_ENTRY_OPERATOR")
            || roles.includes("REPORT_OFFICER")) {
        items.push({ href: "/pages/shared/beneficiaries.html", label: "Beneficiaries" });
    }
    if (roles.includes("ADMINISTRATOR")) {
        items.push({ href: "/pages/admin/users.html", label: "User management" });
    }
    if (roles.some(r => ["ADMINISTRATOR", "REPORT_OFFICER", "SCHEME_OFFICER", "DISBURSEMENT_OFFICER", "VERIFIER", "DATA_ENTRY_OPERATOR"].includes(r))) {
        items.push({ href: "/pages/shared/reports.html", label: "Reports" });
    }
    items.push({ href: "/pages/shared/notifications.html", label: "Notifications" });
    items.push({ href: "/app.html#security", label: "Security" });
    items.push({ href: "/status.html", label: "System status" });
    return items;
}

function setText(id, value) {
    const element = document.getElementById(id);
    if (element) {
        element.textContent = value ?? "";
    }
}