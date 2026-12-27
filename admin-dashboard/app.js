// Andam Davao admin dashboard.
// Records are read from and written to Firestore through window.db and window.auth,
// both created in firebase-config.js. There are no mock records in this file.

const CENTERS_COLLECTION = "evacuation_centers";
const ANNOUNCEMENTS_COLLECTION = "announcements";
const AUDIT_LOGS_COLLECTION = "activity_logs";
const CENTER_STATUSES = ["Open", "Full", "Closed", "Status unknown"];

let centers = [];
let announcements = [];
let auditLogs = [];
let currentAdmin = null;
let isSuperAdmin = false;
let adminRoleCheck = Promise.resolve(false);
let authGeneration = 0;
let editingAnnouncementId = null;
let announcementSaveInFlight = false;
let announcementRowActionInFlight = false;

document.addEventListener("DOMContentLoaded", () => {
    showConfigWarning();
    checkAnnouncementHelpers();
    checkDisplayHelpers();

    if (!window.db || !window.auth) {
        setBanner("configWarning", "Firebase did not initialize. Check admin-dashboard/firebase-config.js and reload this page.");
        return;
    }

    window.auth.onAuthStateChanged(user => {
        currentAdmin = user;
        const generation = ++authGeneration;
        isSuperAdmin = false;
        applyAuditLogVisibility();
        adminRoleCheck = renderAdminProfile(user, generation);
        if (user) {
            setSignedInState(true);
            refreshAll();
        } else {
            setSignedInState(false);
            centers = [];
            announcements = [];
            auditLogs = [];
            renderAll();
        }
    });
});

/* ---------- page chrome ---------- */

function showConfigWarning() {
    const config = window.firebaseConfig;
    if (!config) return;
    const placeholders = [config.apiKey, config.appId, config.messagingSenderId];
    if (placeholders.some(value => typeof value === "string" && value.includes("YOUR_"))) {
        document.getElementById("configWarning").style.display = "block";
    }
}

function setBanner(id, message) {
    const banner = document.getElementById(id);
    if (!banner) return;
    banner.textContent = message;
    banner.style.display = "block";
}

function setSignedInState(signedIn) {
    document.getElementById("signInPanel").style.display = signedIn ? "none" : "block";
    document.getElementById("contentArea").style.display = signedIn ? "block" : "none";
    document.getElementById("authWarning").style.display = signedIn ? "none" : "block";
    document.getElementById("signOutButton").style.display = signedIn ? "inline-block" : "none";
}

function renderAdminProfile(user, generation) {
    const name = user ? (user.displayName || user.email || "Administrator") : "DRRMO Verifier";
    document.getElementById("adminName").textContent = name;
    document.getElementById("adminAvatar").textContent = name.trim().charAt(0).toUpperCase() || "AD";
    return renderAdminRole(user, generation);
}

async function renderAdminRole(user, generation) {
    const roleElement = document.getElementById("adminRole");
    if (!user) {
        roleElement.textContent = "Signed out";
        return false;
    }
    try {
        const snapshot = await window.db.collection("admins").doc(user.uid).get();
        if (generation !== authGeneration || currentAdmin !== user) return false;
        const data = snapshot.exists ? snapshot.data() : null;
        const active = Boolean(data && data.active);
        isSuperAdmin = active && data.role === "superadmin";
        roleElement.textContent = active ? (data.role || "Administrator") : "Not an active administrator";
    } catch (err) {
        if (generation !== authGeneration || currentAdmin !== user) return false;
        isSuperAdmin = false;
        roleElement.textContent = "Administrator";
    }
    applyAuditLogVisibility();
    return isSuperAdmin;
}

function applyAuditLogVisibility() {
    const navItem = document.getElementById("navAuditLogs");
    const activityPanel = document.getElementById("overviewActivityPanel");
    if (navItem) navItem.style.display = isSuperAdmin ? "" : "none";
    if (activityPanel) activityPanel.style.display = isSuperAdmin ? "" : "none";
    if (isSuperAdmin) return;
    const logsTab = document.getElementById("tab-logs");
    if (logsTab && logsTab.style.display !== "none") {
        logsTab.style.display = "none";
        switchTab(document.querySelector(".nav-list .nav-item"), "overview");
    }
}

function switchTab(tabEl, tabName) {
    if (tabName === "logs" && !isSuperAdmin) return;
    document.querySelectorAll("section[id^='tab-']").forEach(section => { section.style.display = "none"; });
    const section = document.getElementById(`tab-${tabName}`);
    if (section) section.style.display = "block";

    document.querySelectorAll(".nav-item").forEach(item => item.classList.remove("active"));
    if (tabEl) tabEl.classList.add("active");
}

/* ---------- loading from Firestore ---------- */

async function refreshAll() {
    const generation = authGeneration;
    await adminRoleCheck;
    if (generation !== authGeneration) return;
    await Promise.all([refreshCenters(), refreshAnnouncements(), refreshAuditLogs()]);
}

async function refreshCenters() {
    const tbody = document.getElementById("centersTableBody");
    try {
        const snapshot = await window.db.collection(CENTERS_COLLECTION).get();
        centers = snapshot.docs.map(doc => Object.assign({ id: doc.id }, doc.data()));
        centers.sort((a, b) => (a.centerName || "").localeCompare(b.centerName || ""));
        renderCentersTable();
        renderMetrics();
    } catch (err) {
        centers = [];
        renderCentersTable();
        renderMetrics();
        renderErrorRow(tbody, 7, `Could not load centers: ${errorMessage(err)}`);
    }
}

async function refreshAnnouncements() {
    const tbody = document.getElementById("announcementsTableBody");
    try {
        const snapshot = await window.db.collection(ANNOUNCEMENTS_COLLECTION).get();
        announcements = snapshot.docs.map(doc => Object.assign({ id: doc.id }, doc.data()));
        announcements.sort((a, b) => {
            const aPublished = a.status === "published";
            const bPublished = b.status === "published";
            if (aPublished !== bPublished) return aPublished ? -1 : 1;
            return publishedAtMillis(b.publishedAt) - publishedAtMillis(a.publishedAt);
        });
        renderAnnouncementsTable();
        renderMetrics();
    } catch (err) {
        announcements = [];
        renderAnnouncementsTable();
        renderMetrics();
        renderErrorRow(tbody, 6, `Could not load announcements: ${errorMessage(err)}`);
    }
}

async function refreshAuditLogs() {
    const tbody = document.getElementById("auditLogsBody");
    if (!isSuperAdmin) {
        auditLogs = [];
        renderAuditLogsTable();
        renderOverviewActivity();
        return;
    }
    const generation = authGeneration;
    try {
        const snapshot = await window.db.collection(AUDIT_LOGS_COLLECTION)
            .orderBy("timestamp", "desc")
            .limit(50)
            .get();
        if (generation !== authGeneration || !isSuperAdmin) return;
        auditLogs = snapshot.docs.map(doc => Object.assign({ id: doc.id }, doc.data()));
        renderAuditLogsTable();
        renderOverviewActivity();
    } catch (err) {
        if (generation !== authGeneration || !isSuperAdmin) return;
        auditLogs = [];
        renderAuditLogsTable();
        renderOverviewActivity();
        renderErrorRow(tbody, 5, `Could not load audit logs: ${errorMessage(err)}`);
    }
}

/* ---------- rendering, all text goes through textContent ---------- */

function renderAll() {
    renderMetrics();
    renderCentersTable();
    renderAnnouncementsTable();
    renderAuditLogsTable();
    renderOverviewActivity();
}

function renderMetrics() {
    const verified = centers.filter(c => c.verificationStatus === "Verified" || c.verificationStatus === "Approved");
    const openCapacity = centers
        .filter(c => c.status === "Open")
        .reduce((sum, c) => sum + (Number(c.capacity) || 0), 0);
    const published = announcements.filter(a => a.status === "published").length;

    document.getElementById("metricTotalCenters").textContent = String(centers.length);
    document.getElementById("metricVerifiedCenters").textContent = String(verified.length);
    document.getElementById("metricOpenCapacity").textContent = openCapacity.toLocaleString();
    document.getElementById("metricAlertsCount").textContent = String(published);
}

function renderCentersTable() {
    const tbody = document.getElementById("centersTableBody");
    tbody.replaceChildren();

    centers.forEach(center => {
        const tr = document.createElement("tr");
        appendStrongCell(tr, center.centerName, "Center Name");
        appendCell(tr, `${center.barangay || ""} (${center.district || ""})`, "Barangay / District");
        appendBadgeCell(tr, center.status || "Status unknown", statusBadgeClass(center.status), "Status");
        appendBadgeCell(tr, center.verificationStatus || "Awaiting Verification", verificationBadgeClass(center.verificationStatus), "Verification");
        appendCell(tr, `${center.currentOccupancy ?? 0} / ${center.capacity ?? 0}`, "Occupancy");
        appendCell(tr, formatDate(center.verifiedAt, "-"), "Last Verified");
        tr.appendChild(centerStatusCell(center));
        tbody.appendChild(tr);
    });
}

function centerStatusCell(center) {
    const cell = document.createElement("td");
    cell.dataset.label = "Actions";
    const select = document.createElement("select");
    select.className = "form-control";
    select.style.width = "auto";
    select.style.padding = "4px";
    select.style.display = "inline-block";

    const placeholder = document.createElement("option");
    placeholder.value = "";
    placeholder.textContent = "Change Status";
    placeholder.disabled = true;
    placeholder.selected = true;
    select.appendChild(placeholder);

    CENTER_STATUSES.forEach(status => {
        const option = document.createElement("option");
        option.value = status;
        option.textContent = `Set ${status}`;
        select.appendChild(option);
    });

    select.addEventListener("change", () => updateCenterStatus(center.id, select.value));
    cell.appendChild(select);
    return cell;
}

function renderAnnouncementsTable() {
    const tbody = document.getElementById("announcementsTableBody");
    tbody.replaceChildren();

    announcements.forEach(announcement => {
        const tr = document.createElement("tr");
        appendStrongCell(tr, announcement.title, "Title");
        appendBadgeCell(tr, announcement.severity || "-", severityBadgeClass(announcement.severity), "Severity");
        appendCell(tr, announcement.issuingAgency, "Issuing Agency");
        appendCell(tr, areasText(announcement.affectedAreas), "Affected Areas");
        appendBadgeCell(tr, String(announcement.status || "draft").toUpperCase(), announcement.status === "published" ? "badge-open" : "badge-full", "Status");
        tr.appendChild(announcementActionCell(announcement));
        tbody.appendChild(tr);
    });
}

function announcementActionCell(announcement) {
    const cell = document.createElement("td");
    cell.dataset.label = "Actions";
    if (announcement.status === "draft") {
        cell.appendChild(smallButton("Publish Advisory", "btn-primary", () => publishAnnouncement(announcement.id)));
    } else {
        cell.appendChild(smallButton("Unpublish", "btn-danger", () => unpublishAnnouncement(announcement.id)));
    }
    cell.appendChild(smallButton("Edit", "btn-primary", () => openAnnouncementModal(announcement)));
    return cell;
}

function smallButton(label, className, onClick) {
    const button = document.createElement("button");
    button.type = "button";
    button.className = className;
    button.style.padding = "4px 10px";
    button.style.fontSize = "12px";
    button.style.marginRight = "6px";
    button.textContent = label;
    button.addEventListener("click", onClick);
    return button;
}

function renderAuditLogsTable() {
    const tbody = document.getElementById("auditLogsBody");
    tbody.replaceChildren();
    const names = adminNameMap();

    auditLogs.forEach(log => {
        const tr = document.createElement("tr");
        appendCell(tr, formatDate(log.timestamp, "-"), "Timestamp");
        const adminName = log.adminName || names.get(log.admin);
        if (adminName) {
            appendCell(tr, adminName, "Admin");
        } else {
            appendCodeCell(tr, log.admin || "-", "Admin");
        }
        appendCell(tr, log.collection || "-", "Collection");
        appendStrongCell(tr, log.action || "-", "Action");
        appendCell(tr, log.details || "-", "Details");
        tbody.appendChild(tr);
    });
}

function renderOverviewActivity() {
    const tbody = document.getElementById("overviewActivityBody");
    tbody.replaceChildren();
    const names = adminNameMap();

    auditLogs.slice(0, 5).forEach(log => {
        const tr = document.createElement("tr");
        appendCell(tr, formatDate(log.timestamp, "-"), "Timestamp");
        appendCell(tr, log.adminName || names.get(log.admin) || log.admin || "-", "Admin User");
        appendCell(tr, log.action || "-", "Action Performed");
        appendCell(tr, log.details || "-", "Record Reference");
        tbody.appendChild(tr);
    });
}

function labeledCell(row, text, label) {
    const cell = document.createElement("td");
    if (label) cell.dataset.label = label;
    cell.textContent = text === null || text === undefined ? "" : String(text);
    row.appendChild(cell);
    return cell;
}

function appendCell(row, text, label) {
    return labeledCell(row, text, label);
}

function appendStrongCell(row, text, label) {
    const cell = labeledCell(row, "", label);
    const strong = document.createElement("strong");
    strong.textContent = text === null || text === undefined ? "" : String(text);
    cell.replaceChildren(strong);
    return cell;
}

function appendCodeCell(row, text, label) {
    const cell = labeledCell(row, "", label);
    const code = document.createElement("code");
    code.textContent = text === null || text === undefined ? "" : String(text);
    cell.replaceChildren(code);
    return cell;
}

function appendBadgeCell(row, text, badgeClass, label) {
    const cell = labeledCell(row, "", label);
    const badge = document.createElement("span");
    badge.className = `badge ${badgeClass}`;
    badge.textContent = text === null || text === undefined ? "" : String(text);
    cell.replaceChildren(badge);
    return cell;
}

function renderErrorRow(tbody, columns, message) {
    const tr = document.createElement("tr");
    const cell = document.createElement("td");
    cell.colSpan = columns;
    cell.style.color = "#D92535";
    cell.textContent = message;
    tr.appendChild(cell);
    tbody.appendChild(tr);
}

function statusBadgeClass(status) {
    if (status === "Open") return "badge-open";
    if (status === "Full") return "badge-full";
    if (status === "Closed") return "badge-closed";
    return "badge-unknown";
}

function verificationBadgeClass(verificationStatus) {
    return verificationStatus === "Verified" || verificationStatus === "Approved" ? "badge-verified" : "badge-unknown";
}

function severityBadgeClass(severity) {
    if (severity === "Emergency") return "badge-emergency";
    if (severity === "Urgent") return "badge-urgent";
    return "badge-advisory";
}

/* ---------- writing to Firestore ---------- */

function openCenterModal() {
    document.getElementById("centerModal").style.display = "flex";
}

function closeCenterModal() {
    document.getElementById("centerModal").style.display = "none";
}

function setAnnouncementError(message) {
    const error = document.getElementById("announcementFormError");
    if (!error) return;
    error.textContent = message;
    error.style.display = message ? "block" : "none";
}

function openAnnouncementModal(announcement) {
    const form = document.getElementById("announcementForm");
    form.reset();
    setAnnouncementError("");
    editingAnnouncementId = announcement ? announcement.id : null;
    document.getElementById("announcementModalTitle").textContent = announcement ? "Edit Advisory" : "Publish Advisory";
    document.getElementById("announcementAgency").value = announcement ? (announcement.issuingAgency || "PAGASA") : "PAGASA";
    document.getElementById("announcementExpiresAt").value = announcement ? dateTimeLocalValue(announcement.expiresAt) : "";
    if (announcement) {
        document.getElementById("announcementTitle").value = announcement.title || "";
        document.getElementById("announcementBody").value = announcement.body || "";
        document.getElementById("announcementAreas").value = areasText(announcement.affectedAreas);
        document.getElementById("announcementSourceUrl").value = announcement.sourceUrl || "";
        const severity = String(announcement.severity || "");
        document.getElementById("announcementSeverity").value =
            ["Advisory", "Urgent", "Emergency"].includes(severity) ? severity : "Advisory";
    }
    document.getElementById("announcementModal").style.display = "flex";
}

function closeAnnouncementModal() {
    editingAnnouncementId = null;
    document.getElementById("announcementModal").style.display = "none";
}

async function handleSaveCenter(e) {
    e.preventDefault();
    const centerName = document.getElementById("centerName").value.trim();
    const address = document.getElementById("centerAddress").value.trim();
    const barangay = document.getElementById("centerBarangay").value.trim();
    const district = document.getElementById("centerDistrict").value.trim();
    const capacity = parseInt(document.getElementById("centerCapacity").value, 10);
    const status = document.getElementById("centerStatus").value;
    const verificationStatus = document.getElementById("centerVerification").value;
    const latitude = parseFloat(document.getElementById("centerLatitude").value);
    const longitude = parseFloat(document.getElementById("centerLongitude").value);
    const contactNumber = document.getElementById("centerContact").value.trim();

    if (!centerName || !address) {
        alert("Enter the center name and address.");
        return;
    }
    if (!Number.isFinite(latitude) || !Number.isFinite(longitude) || (latitude === 0 && longitude === 0)) {
        alert("Enter the latitude and longitude. The app hides centers without a location.");
        return;
    }
    if (!Number.isFinite(capacity) || capacity <= 0) {
        alert("Enter a valid total capacity.");
        return;
    }

    const payload = {
        centerName: centerName,
        address: address,
        barangay: barangay,
        district: district,
        latitude: latitude,
        longitude: longitude,
        facilities: [],
        // Increment stores whole numbers as int64, which the Android getLong() reads.
        capacity: firebase.firestore.FieldValue.increment(capacity),
        currentOccupancy: firebase.firestore.FieldValue.increment(0),
        status: status,
        verificationStatus: verificationStatus,
        verifiedAt: nowStamp(),
        verifiedBy: verifiedByLabel(),
        contactNumber: contactNumber
    };

    try {
        await window.db.collection(CENTERS_COLLECTION).add(payload);
    } catch (err) {
        alert(`Could not save the center: ${errorMessage(err)}`);
        return;
    }

    const logged = await writeAuditLog(CENTERS_COLLECTION, "CREATE_RECORD", `Created new center record: ${centerName}`);
    document.getElementById("centerForm").reset();
    closeCenterModal();
    await refreshCenters();
    await refreshAuditLogs();
    alert(logged
        ? `Evacuation Center "${centerName}" created successfully.`
        : `Evacuation Center "${centerName}" created, but the audit log entry failed.`);
}

async function handleSaveAnnouncement(e) {
    e.preventDefault();
    if (announcementSaveInFlight) return;
    announcementSaveInFlight = true;

    const form = document.getElementById("announcementForm");
    const formButtons = form.querySelectorAll("button");
    const pressedButton = e.submitter;
    const pressedLabel = pressedButton ? pressedButton.textContent : "";
    formButtons.forEach(button => { button.disabled = true; });
    if (pressedButton) pressedButton.textContent = "Saving...";
    setAnnouncementError("");

    try {
        if (!navigator.onLine) {
            setAnnouncementError("You are offline. Reconnect and try again.");
            return;
        }

        const status = e.submitter && e.submitter.value === "published" ? "published" : "draft";
        const editingId = editingAnnouncementId;
        const existing = editingId ? announcements.find(a => a.id === editingId) : null;
        const wasPublished = Boolean(existing && existing.status === "published");
        const title = document.getElementById("announcementTitle").value.trim();
        const body = document.getElementById("announcementBody").value.trim();
        const issuingAgency = document.getElementById("announcementAgency").value.trim();
        const severity = document.getElementById("announcementSeverity").value;
        const expiresInput = document.getElementById("announcementExpiresAt").value;
        const sourceUrl = document.getElementById("announcementSourceUrl").value.trim();

        if (!title || !body || !issuingAgency || !severity) {
            alert("Fill in the title, body, issuing agency and severity.");
            return;
        }
        const affectedAreas = areasText(document.getElementById("announcementAreas").value);
        if (!affectedAreas) {
            alert("Enter at least one affected area.");
            return;
        }
        if (sourceUrl && !/^https?:\/\//i.test(sourceUrl)) {
            alert("The source URL must start with http:// or https://.");
            return;
        }
        if (status === "published") {
            if (!expiresInput) {
                alert("Set an expiry date and time before publishing.");
                return;
            }
            if (!isFutureManila(expiresInput)) {
                alert("The expiry date and time must be in the future.");
                return;
            }
        }

        const payload = {
            title: title,
            body: body,
            severity: severity,
            issuingAgency: issuingAgency,
            affectedAreas: affectedAreas,
            // The app only shows an advisory whose expiresAt parses as Manila wall time.
            expiresAt: expiresInput ? toManilaStamp(expiresInput) : "",
            sourceUrl: sourceUrl,
            status: status
        };
        // Editing a published advisory keeps its original publish time.
        if (status === "published" && !wasPublished) {
            payload.publishedAt = firebase.firestore.FieldValue.serverTimestamp();
        }

        const announcementsRef = window.db.collection(ANNOUNCEMENTS_COLLECTION);
        try {
            if (editingId) {
                await announcementsRef.doc(editingId).update(payload);
            } else {
                await announcementsRef.add(payload);
            }
        } catch (err) {
            alert(`Could not save the advisory: ${errorMessage(err)}`);
            return;
        }

        const action = status === "published"
            ? "PUBLISH_ANNOUNCEMENT"
            : (editingId ? "UPDATE_ANNOUNCEMENT" : "CREATE_ANNOUNCEMENT");
        const details = `${status === "published" ? "Published advisory" : "Saved advisory draft"}: ${title}`;
        const logged = await writeAuditLog(ANNOUNCEMENTS_COLLECTION, action, details);

        document.getElementById("announcementForm").reset();
        closeAnnouncementModal();
        await refreshAnnouncements();
        await refreshAuditLogs();
        alert(logged
            ? `Advisory "${title}" saved.`
            : `Advisory "${title}" saved, but the audit log entry failed.`);
    } finally {
        announcementSaveInFlight = false;
        formButtons.forEach(button => { button.disabled = false; });
        if (pressedButton) pressedButton.textContent = pressedLabel;
    }
}

async function updateCenterStatus(centerId, newStatus) {
    const center = centers.find(c => c.id === centerId);
    const label = center ? center.centerName : centerId;

    try {
        await window.db.collection(CENTERS_COLLECTION).doc(centerId).update({
            status: newStatus,
            verificationStatus: center && center.verificationStatus ? center.verificationStatus : "Verified",
            verifiedAt: nowStamp(),
            verifiedBy: verifiedByLabel()
        });
    } catch (err) {
        alert(`Could not update "${label}": ${errorMessage(err)}`);
        await refreshCenters();
        return;
    }

    const logged = await writeAuditLog(CENTERS_COLLECTION, "UPDATE_STATUS", `${label} set to ${newStatus}`);
    await refreshCenters();
    await refreshAuditLogs();
    alert(logged
        ? `Status for "${label}" updated to ${newStatus}.`
        : `Status for "${label}" updated to ${newStatus}, but the audit log entry failed.`);
}

async function publishAnnouncement(announcementId) {
    if (announcementRowActionInFlight) return;
    if (!navigator.onLine) {
        alert("You are offline. Reconnect and try again.");
        return;
    }
    announcementRowActionInFlight = true;

    try {
        const announcement = announcements.find(a => a.id === announcementId);
        const label = announcement ? announcement.title : announcementId;

        if (!announcement || !isFutureManila(dateTimeLocalValue(announcement.expiresAt))) {
            alert(`Set a future expiry date and time for "${label}" with Edit before publishing.`);
            return;
        }

        try {
            await window.db.collection(ANNOUNCEMENTS_COLLECTION).doc(announcementId).update({
                status: "published",
                publishedAt: firebase.firestore.FieldValue.serverTimestamp()
            });
        } catch (err) {
            alert(`Could not publish "${label}": ${errorMessage(err)}`);
            return;
        }

        const logged = await writeAuditLog(ANNOUNCEMENTS_COLLECTION, "PUBLISH_ANNOUNCEMENT", `Published advisory: ${label}`);
        await refreshAnnouncements();
        await refreshAuditLogs();
        alert(logged
            ? `Advisory "${label}" is now published and available to public users.`
            : `Advisory "${label}" is now published, but the audit log entry failed.`);
    } finally {
        announcementRowActionInFlight = false;
    }
}

async function unpublishAnnouncement(announcementId) {
    if (announcementRowActionInFlight) return;
    if (!navigator.onLine) {
        alert("You are offline. Reconnect and try again.");
        return;
    }
    announcementRowActionInFlight = true;

    try {
        const announcement = announcements.find(a => a.id === announcementId);
        const label = announcement ? announcement.title : announcementId;
        if (!confirm(`Unpublish "${label}"? It will no longer appear in the app.`)) return;

        try {
            await window.db.collection(ANNOUNCEMENTS_COLLECTION).doc(announcementId).update({
                status: "draft"
            });
        } catch (err) {
            alert(`Could not unpublish "${label}": ${errorMessage(err)}`);
            return;
        }

        const logged = await writeAuditLog(ANNOUNCEMENTS_COLLECTION, "UNPUBLISH_ANNOUNCEMENT", `Unpublished advisory: ${label}`);
        await refreshAnnouncements();
        await refreshAuditLogs();
        alert(logged
            ? `Advisory "${label}" moved back to draft.`
            : `Advisory "${label}" moved back to draft, but the audit log entry failed.`);
    } finally {
        announcementRowActionInFlight = false;
    }
}

async function writeAuditLog(collectionName, action, details) {
    try {
        await window.db.collection(AUDIT_LOGS_COLLECTION).add({
            timestamp: nowStamp(),
            admin: currentAdmin ? currentAdmin.uid : "unknown",
            adminName: adminLabel(),
            collection: collectionName,
            action: action,
            details: details
        });
        return true;
    } catch (err) {
        console.warn("Audit log write failed", err);
        return false;
    }
}

/* ---------- authentication ---------- */

async function handleSignIn(e) {
    e.preventDefault();
    const email = document.getElementById("signInEmail").value.trim();
    const password = document.getElementById("signInPassword").value;

    try {
        await window.auth.signInWithEmailAndPassword(email, password);
        document.getElementById("signInPassword").value = "";
    } catch (err) {
        alert(`Sign in failed: ${errorMessage(err)}`);
    }
}

async function handleSignOut() {
    if (!confirm("Are you sure you want to sign out of the Admin Dashboard?")) return;
    try {
        await window.auth.signOut();
    } catch (err) {
        alert(`Could not sign out: ${errorMessage(err)}`);
    }
}

/* ---------- helpers ---------- */

function adminLabel() {
    if (!currentAdmin) return "Administrator";
    return currentAdmin.displayName || currentAdmin.email || currentAdmin.uid;
}

function verifiedByLabel() {
    return currentAdmin && currentAdmin.displayName ? currentAdmin.displayName : "Administrator";
}

function nowStamp() {
    return new Date().toISOString();
}

/* ---------- announcement date helpers ---------- */

/** Comma-separated text in, normalized comma-separated string out. */
function areasText(value) {
    if (Array.isArray(value)) return value.join(", ");
    return String(value === null || value === undefined ? "" : value)
        .split(",")
        .map(area => area.trim())
        .filter(Boolean)
        .join(", ");
}

/** datetime-local holds Manila wall time, the stored format is yyyy-MM-dd hh:mm a. */
function toManilaStamp(localValue) {
    const match = /^(\d{4}-\d{2}-\d{2})T(\d{2}):(\d{2})$/.exec(localValue || "");
    if (!match) return "";
    const hour = Number(match[2]);
    const hour12 = hour % 12 === 0 ? 12 : hour % 12;
    return `${match[1]} ${String(hour12).padStart(2, "0")}:${match[3]} ${hour < 12 ? "AM" : "PM"}`;
}

/** Reverse of toManilaStamp, for filling an edit form. */
function dateTimeLocalValue(stamp) {
    const match = /^(\d{4}-\d{2}-\d{2}) (\d{2}):(\d{2}) (AM|PM)$/.exec(String(stamp || "").trim());
    if (!match) return "";
    let hour = Number(match[2]) % 12;
    if (match[4] === "PM") hour += 12;
    return `${match[1]}T${String(hour).padStart(2, "0")}:${match[3]}`;
}

/** Current Manila wall time as yyyy-MM-ddThh:mm, comparable with a datetime-local value. */
function nowManilaLocal() {
    const parts = new Intl.DateTimeFormat("en-CA", {
        timeZone: "Asia/Manila",
        year: "numeric",
        month: "2-digit",
        day: "2-digit",
        hour: "2-digit",
        minute: "2-digit",
        hourCycle: "h23"
    }).formatToParts(new Date());
    const part = type => parts.find(entry => entry.type === type).value;
    return `${part("year")}-${part("month")}-${part("day")}T${part("hour")}:${part("minute")}`;
}

function isFutureManila(localValue) {
    return Boolean(localValue) && localValue > nowManilaLocal();
}

/** Firestore Timestamp, ISO string or Manila display string to epoch millis. */
function publishedAtMillis(value) {
    if (!value) return 0;
    if (typeof value.toMillis === "function") return value.toMillis();
    if (typeof value.seconds === "number") return value.seconds * 1000;
    const parsed = Date.parse(value);
    return Number.isNaN(parsed) ? 0 : parsed;
}

/** Assert based self-check for the conversion helpers, visible in the console only. */
function checkAnnouncementHelpers() {
    console.assert(toManilaStamp("2026-12-31T23:59") === "2026-12-31 11:59 PM", "Manila expiry format");
    console.assert(toManilaStamp("2026-01-01T00:05") === "2026-01-01 12:05 AM", "Manila midnight format");
    console.assert(dateTimeLocalValue("2026-12-31 11:59 PM") === "2026-12-31T23:59", "Manila expiry round trip");
    console.assert(isFutureManila("2999-01-01T00:00") === true, "future expiry check");
    console.assert(isFutureManila("2000-01-01T00:00") === false, "past expiry check");
}

function errorMessage(err) {
    return err && err.message ? err.message : String(err);
}

/* ---------- display helpers ---------- */

const DATE_FORMATTER = new Intl.DateTimeFormat("en-US", {
    timeZone: "Asia/Manila",
    year: "numeric",
    month: "short",
    day: "numeric",
    hour: "numeric",
    minute: "2-digit"
});

/** Loaded admin UID to display name pairs, from audit log entries. */
function adminNameMap() {
    const names = new Map();
    auditLogs.forEach(log => {
        if (log.admin && log.adminName) names.set(log.admin, log.adminName);
    });
    return names;
}

function formatDate(value, fallback) {
    const millis = publishedAtMillis(value);
    if (!millis) return value ? String(value) : fallback;
    return DATE_FORMATTER.format(new Date(millis));
}

/** Assert based self-check for the display helpers, visible in the console only. */
function checkDisplayHelpers() {
    const formatted = formatDate("2026-12-23T06:05:00.000Z", "-");
    console.assert(formatted.includes("2026") && !formatted.includes("T"), "readable date format");
    console.assert(formatDate("", "-") === "-", "date fallback");
    console.assert(formatDate("not a date", "-") === "not a date", "date keeps raw fallback");
}
