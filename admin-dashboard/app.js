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

document.addEventListener("DOMContentLoaded", () => {
    showConfigWarning();

    if (!window.db || !window.auth) {
        setBanner("configWarning", "Firebase did not initialize. Check admin-dashboard/firebase-config.js and reload this page.");
        return;
    }

    window.auth.onAuthStateChanged(user => {
        currentAdmin = user;
        renderAdminProfile(user);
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

function renderAdminProfile(user) {
    const name = user ? (user.displayName || user.email || "Administrator") : "DRRMO Verifier";
    document.getElementById("adminName").textContent = name;
    document.getElementById("adminAvatar").textContent = name.trim().charAt(0).toUpperCase() || "AD";
    renderAdminRole(user);
}

async function renderAdminRole(user) {
    const roleElement = document.getElementById("adminRole");
    if (!user) {
        roleElement.textContent = "Signed out";
        return;
    }
    try {
        const snapshot = await window.db.collection("admins").doc(user.uid).get();
        const data = snapshot.exists ? snapshot.data() : null;
        roleElement.textContent = data && data.active ? (data.role || "Administrator") : "Not an active administrator";
    } catch (err) {
        roleElement.textContent = "Administrator";
    }
}

function switchTab(tabEl, tabName) {
    document.querySelectorAll("section[id^='tab-']").forEach(section => { section.style.display = "none"; });
    const section = document.getElementById(`tab-${tabName}`);
    if (section) section.style.display = "block";

    document.querySelectorAll(".nav-item").forEach(item => item.classList.remove("active"));
    if (tabEl) tabEl.classList.add("active");
}

/* ---------- loading from Firestore ---------- */

async function refreshAll() {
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
            return (b.publishedAt || "").localeCompare(a.publishedAt || "");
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
    try {
        const snapshot = await window.db.collection(AUDIT_LOGS_COLLECTION)
            .orderBy("timestamp", "desc")
            .limit(50)
            .get();
        auditLogs = snapshot.docs.map(doc => Object.assign({ id: doc.id }, doc.data()));
        renderAuditLogsTable();
        renderOverviewActivity();
    } catch (err) {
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
        appendStrongCell(tr, center.centerName);
        appendCell(tr, `${center.barangay || ""} (${center.district || ""})`);
        appendBadgeCell(tr, center.status || "Status unknown", statusBadgeClass(center.status));
        appendBadgeCell(tr, center.verificationStatus || "Awaiting Verification", verificationBadgeClass(center.verificationStatus));
        appendCell(tr, `${center.currentOccupancy ?? 0} / ${center.capacity ?? 0}`);
        appendCell(tr, center.verifiedAt || "-");
        tr.appendChild(centerStatusCell(center));
        tbody.appendChild(tr);
    });
}

function centerStatusCell(center) {
    const cell = document.createElement("td");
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
        appendStrongCell(tr, announcement.title);
        appendCell(tr, announcement.severity);
        appendCell(tr, announcement.issuingAgency);
        appendCell(tr, announcement.affectedAreas);
        appendBadgeCell(tr, String(announcement.status || "draft").toUpperCase(), announcement.status === "published" ? "badge-open" : "badge-full");
        tr.appendChild(announcementActionCell(announcement));
        tbody.appendChild(tr);
    });
}

function announcementActionCell(announcement) {
    const cell = document.createElement("td");
    if (announcement.status === "draft") {
        const button = document.createElement("button");
        button.type = "button";
        button.className = "btn-primary";
        button.style.padding = "4px 10px";
        button.style.fontSize = "12px";
        button.textContent = "Publish Advisory";
        button.addEventListener("click", () => publishAnnouncement(announcement.id));
        cell.appendChild(button);
    } else {
        const label = document.createElement("span");
        label.style.fontSize = "12px";
        label.style.color = "var(--status-open)";
        label.style.fontWeight = "bold";
        label.textContent = "Published";
        cell.appendChild(label);
    }
    return cell;
}

function renderAuditLogsTable() {
    const tbody = document.getElementById("auditLogsBody");
    tbody.replaceChildren();

    auditLogs.forEach(log => {
        const tr = document.createElement("tr");
        appendCell(tr, log.timestamp || "-");
        appendCodeCell(tr, log.admin || "-");
        appendCell(tr, log.collection || "-");
        appendStrongCell(tr, log.action || "-");
        appendCell(tr, log.details || "-");
        tbody.appendChild(tr);
    });
}

function renderOverviewActivity() {
    const tbody = document.getElementById("overviewActivityBody");
    tbody.replaceChildren();

    auditLogs.slice(0, 5).forEach(log => {
        const tr = document.createElement("tr");
        appendCell(tr, log.timestamp || "-");
        appendCell(tr, log.adminName || log.admin || "-");
        appendCell(tr, log.action || "-");
        appendCell(tr, log.details || "-");
        tbody.appendChild(tr);
    });
}

function appendCell(row, text) {
    const cell = document.createElement("td");
    cell.textContent = text === null || text === undefined ? "" : String(text);
    row.appendChild(cell);
    return cell;
}

function appendStrongCell(row, text) {
    const cell = document.createElement("td");
    const strong = document.createElement("strong");
    strong.textContent = text === null || text === undefined ? "" : String(text);
    cell.appendChild(strong);
    row.appendChild(cell);
    return cell;
}

function appendCodeCell(row, text) {
    const cell = document.createElement("td");
    const code = document.createElement("code");
    code.textContent = text === null || text === undefined ? "" : String(text);
    cell.appendChild(code);
    row.appendChild(cell);
    return cell;
}

function appendBadgeCell(row, text, badgeClass) {
    const cell = document.createElement("td");
    const badge = document.createElement("span");
    badge.className = `badge ${badgeClass}`;
    badge.textContent = text === null || text === undefined ? "" : String(text);
    cell.appendChild(badge);
    row.appendChild(cell);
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

/* ---------- writing to Firestore ---------- */

function openCenterModal() {
    document.getElementById("centerModal").style.display = "flex";
}

function closeCenterModal() {
    document.getElementById("centerModal").style.display = "none";
}

function openAnnouncementModal() {
    document.getElementById("announcementModal").style.display = "flex";
}

function closeAnnouncementModal() {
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
        verifiedBy: adminLabel(),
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
    const title = document.getElementById("announcementTitle").value.trim();
    const severity = document.getElementById("announcementSeverity").value;
    const issuingAgency = document.getElementById("announcementAgency").value.trim();
    const affectedAreas = document.getElementById("announcementAreas").value.trim();
    const body = document.getElementById("announcementBody").value.trim();

    if (!title || !body || !issuingAgency || !affectedAreas) {
        alert("Fill in the title, agency, affected areas and body.");
        return;
    }

    const payload = {
        title: title,
        body: body,
        severity: severity,
        issuingAgency: issuingAgency,
        affectedAreas: affectedAreas,
        status: "draft"
    };

    try {
        await window.db.collection(ANNOUNCEMENTS_COLLECTION).add(payload);
    } catch (err) {
        alert(`Could not save the announcement: ${errorMessage(err)}`);
        return;
    }

    const logged = await writeAuditLog(ANNOUNCEMENTS_COLLECTION, "CREATE_ANNOUNCEMENT", `Created advisory draft: ${title}`);
    document.getElementById("announcementForm").reset();
    closeAnnouncementModal();
    await refreshAnnouncements();
    await refreshAuditLogs();
    alert(logged
        ? `Advisory draft "${title}" saved.`
        : `Advisory draft "${title}" saved, but the audit log entry failed.`);
}

async function updateCenterStatus(centerId, newStatus) {
    const center = centers.find(c => c.id === centerId);
    const label = center ? center.centerName : centerId;

    try {
        await window.db.collection(CENTERS_COLLECTION).doc(centerId).update({
            status: newStatus,
            verificationStatus: center && center.verificationStatus ? center.verificationStatus : "Verified",
            verifiedAt: nowStamp(),
            verifiedBy: adminLabel()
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
    const announcement = announcements.find(a => a.id === announcementId);
    const label = announcement ? announcement.title : announcementId;

    try {
        await window.db.collection(ANNOUNCEMENTS_COLLECTION).doc(announcementId).update({
            status: "published",
            publishedAt: nowStamp()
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

function nowStamp() {
    return new Date().toISOString();
}

function errorMessage(err) {
    return err && err.message ? err.message : String(err);
}
