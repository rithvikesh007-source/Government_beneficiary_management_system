/* ==========================================================================
   notifications.js — Dedicated notifications management page
   ========================================================================== */

import { initShell } from "../core/shell.js";
import { api } from "../core/api.js";
import { formatDateTime, setBusy, toast } from "../core/ui.js";

const el = {
    unreadOnly: document.getElementById("unread-only"),
    markAllBtn: document.getElementById("mark-all-btn"),
    loading: document.getElementById("list-loading"),
    error: document.getElementById("list-error"),
    container: document.getElementById("list-container"),
    tbody: document.getElementById("notif-tbody"),
    empty: document.getElementById("list-empty"),
    pagination: document.getElementById("pagination"),
    prevBtn: document.getElementById("prev-btn"),
    nextBtn: document.getElementById("next-btn"),
    pageInfo: document.getElementById("page-info")
};

let currentPage = 0;
const pageSize = 15;
let totalPages = 0;

async function loadNotifications(page = 0) {
    currentPage = page;
    el.loading.hidden = false;
    el.error.hidden = true;
    el.container.hidden = true;
    el.empty.hidden = true;
    el.pagination.hidden = true;

    const unreadOnly = el.unreadOnly?.checked ?? false;
    try {
        const data = await api.get(`/api/notifications?unreadOnly=${unreadOnly}&page=${currentPage}&size=${pageSize}`);
        renderTable(data);
    } catch (err) {
        el.loading.hidden = true;
        el.error.textContent = err.message || "Failed to load notifications.";
        el.error.hidden = false;
    }
}

function renderTable(data) {
    el.loading.hidden = true;
    const items = data.content ?? [];
    totalPages = data.totalPages ?? 0;

    if (items.length === 0) {
        el.empty.hidden = false;
        return;
    }

    el.container.hidden = false;
    el.tbody.innerHTML = items.map(n => `
        <tr class="${n.read ? "" : "notif-table-row--unread"}" data-id="${n.id}">
            <td style="text-align:center">
                ${n.read ? "" : '<span class="notif-item__dot" style="display:inline-block" title="Unread"></span>'}
            </td>
            <td><strong>${esc(n.title)}</strong></td>
            <td>${esc(n.message)}</td>
            <td><span class="badge badge--neutral">${esc(formatType(n.type))}</span></td>
            <td style="white-space:nowrap">${formatDateTime(n.createdAt)}</td>
            <td style="text-align:right">
                ${n.read ? "" : `<button class="btn btn--secondary btn--sm read-btn" type="button" data-id="${n.id}">Mark read</button>`}
            </td>
        </tr>
    `).join("");

    el.tbody.querySelectorAll(".read-btn").forEach(btn => {
        btn.addEventListener("click", async () => {
            const id = btn.getAttribute("data-id");
            setBusy(btn, true);
            try {
                await api.patch(`/api/notifications/${id}/read`);
                await loadNotifications(currentPage);
                toast("Notification marked as read.", "success");
            } catch (err) {
                toast(err.message || "Failed to update notification.", "danger");
                setBusy(btn, false);
            }
        });
    });

    if (totalPages > 1) {
        el.pagination.hidden = false;
        el.pageInfo.textContent = `Page ${currentPage + 1} of ${totalPages} (${data.totalElements} total)`;
        el.prevBtn.disabled = currentPage === 0;
        el.nextBtn.disabled = currentPage >= totalPages - 1;
    }
}

function formatType(type) {
    if (!type) return "General";
    return type.toLowerCase().replace(/_/g, " ");
}

function esc(value) {
    return String(value ?? "")
        .replaceAll("&", "&amp;")
        .replaceAll("<", "&lt;")
        .replaceAll(">", "&gt;")
        .replaceAll('"', "&quot;")
        .replaceAll("'", "&#39;");
}

el.unreadOnly?.addEventListener("change", () => loadNotifications(0));

el.markAllBtn?.addEventListener("click", async () => {
    setBusy(el.markAllBtn, true);
    try {
        await api.patch("/api/notifications/read-all");
        toast("All notifications marked as read.", "success");
        await loadNotifications(0);
    } catch (err) {
        toast(err.message || "Could not mark all as read.", "danger");
    } finally {
        setBusy(el.markAllBtn, false);
    }
});

el.prevBtn?.addEventListener("click", () => {
    if (currentPage > 0) loadNotifications(currentPage - 1);
});

el.nextBtn?.addEventListener("click", () => {
    if (currentPage < totalPages - 1) loadNotifications(currentPage + 1);
});

async function init() {
    const me = await initShell({ pageTitle: "Notifications", activePath: "/pages/shared/notifications.html" });
    if (!me) return;
    await loadNotifications(0);
}

init();
