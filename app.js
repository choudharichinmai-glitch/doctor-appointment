const storageKeys = {
    patient: "careplus-patient",
    appointments: "careplus-appointments",
    session: "careplus-session",
    demoStartedAt: "careplus-demo-started-at"
};

const demoDurationMs = 12 * 24 * 60 * 60 * 1000;

function setupDemoPeriod() {
    const now = Date.now();
    let startedAt = Number(localStorage.getItem(storageKeys.demoStartedAt));

    if (!Number.isFinite(startedAt) || startedAt <= 0) {
        startedAt = now;
        localStorage.setItem(storageKeys.demoStartedAt, String(startedAt));
    }

    const remainingMs = demoDurationMs - (now - startedAt);
    const remainingDays = Math.max(0, Math.ceil(remainingMs / (24 * 60 * 60 * 1000)));
    const main = document.querySelector("main");
    const banner = document.createElement("p");
    banner.className = "demo-banner";

    if (remainingMs <= 0) {
        banner.textContent = "This 12-day demo period has ended.";
        document.querySelectorAll("form button, form input, form select").forEach((element) => {
            element.disabled = true;
        });
    } else {
        banner.textContent = `Demo period: ${remainingDays} day${remainingDays === 1 ? "" : "s"} remaining.`;
    }

    main.prepend(banner);
}

function showMessage(element, message, type = "error") {
    element.textContent = message;
    element.className = `notice ${type}`;
}

function readStorage(key) {
    try {
        return JSON.parse(localStorage.getItem(key));
    } catch {
        return null;
    }
}

function writeStorage(key, value) {
    try {
        localStorage.setItem(key, JSON.stringify(value));
        return true;
    } catch {
        return false;
    }
}

function setupLogin() {
    const form = document.querySelector("#login-form");
    if (!form) return;

    const message = document.querySelector("#login-message");
    form.addEventListener("submit", (event) => {
        event.preventDefault();
        const username = document.querySelector("#username").value.trim();
        const password = document.querySelector("#password").value;

        if (username !== "admin" || password !== "admin123") {
            showMessage(message, "The username or password is incorrect.");
            return;
        }

        if (!writeStorage(storageKeys.session, { username: "admin" })) {
            showMessage(message, "Your browser blocked local storage. Please enable it and try again.");
            return;
        }

        window.location.href = "patient.html";
    });
}

function setupPatient() {
    const form = document.querySelector("#patient-form");
    if (!form) return;

    const message = document.querySelector("#patient-message");
    form.addEventListener("submit", (event) => {
        event.preventDefault();
        const data = new FormData(form);
        const patient = {
            name: data.get("name").trim(),
            place: data.get("place").trim(),
            mobile: data.get("mobile").trim()
        };

        if (!patient.name || !patient.place || !/^\d{10}$/.test(patient.mobile)) {
            showMessage(message, "Please enter a valid name, place, and 10-digit mobile number.");
            return;
        }

        if (!writeStorage(storageKeys.patient, patient)) {
            showMessage(message, "Your browser blocked local storage. Please enable it and try again.");
            return;
        }

        window.location.href = "doctor.html";
    });
}

function setupAppointment() {
    const form = document.querySelector("#appointment-form");
    if (!form) return;

    const dateInput = document.querySelector("#date");
    const today = new Date();
    const localToday = new Date(today.getTime() - today.getTimezoneOffset() * 60000)
        .toISOString()
        .slice(0, 10);
    dateInput.min = localToday;

    const message = document.querySelector("#appointment-message");
    form.addEventListener("submit", (event) => {
        event.preventDefault();
        const data = new FormData(form);
        const patient = readStorage(storageKeys.patient);

        if (!patient) {
            showMessage(message, "Please enter your patient details before booking.");
            window.setTimeout(() => {
                window.location.href = "patient.html";
            }, 1200);
            return;
        }

        const appointment = {
            id: Date.now(),
            patient,
            doctor: data.get("doctor"),
            date: data.get("date"),
            time: data.get("time")
        };

        const appointments = readStorage(storageKeys.appointments) || [];
        appointments.push(appointment);

        if (!writeStorage(storageKeys.appointments, appointments)) {
            showMessage(message, "Your browser blocked local storage. Please enable it and try again.");
            return;
        }

        showMessage(message, "Appointment confirmed. Opening your records…", "success");
        window.setTimeout(() => {
            window.location.href = "database.html";
        }, 900);
    });
}

function formatDate(dateString) {
    const date = new Date(`${dateString}T00:00:00`);
    return date.toLocaleDateString(undefined, {
        year: "numeric",
        month: "long",
        day: "numeric"
    });
}

function setupRecords() {
    const recordsContainer = document.querySelector("#records");
    if (!recordsContainer) return;

    const appointments = readStorage(storageKeys.appointments) || [];
    const count = document.querySelector("#record-count");
    const empty = document.querySelector("#empty-records");

    count.textContent = `${appointments.length} appointment${appointments.length === 1 ? "" : "s"}`;
    empty.classList.toggle("hidden", appointments.length > 0);

    appointments.forEach((appointment) => {
        const card = document.createElement("article");
        card.className = "record-card";

        const title = document.createElement("h2");
        title.textContent = appointment.patient.name;
        card.append(title);

        [
            ["Doctor", appointment.doctor],
            ["Date", formatDate(appointment.date)],
            ["Time", appointment.time],
            ["Place", appointment.patient.place],
            ["Mobile", appointment.patient.mobile]
        ].forEach(([label, value]) => {
            const paragraph = document.createElement("p");
            const strong = document.createElement("strong");
            strong.textContent = `${label}:`;
            paragraph.append(strong, ` ${value}`);
            card.append(paragraph);
        });

        recordsContainer.append(card);
    });

    document.querySelector("#clear-records").addEventListener("click", () => {
        if (!window.confirm("Clear every saved appointment?")) return;
        localStorage.removeItem(storageKeys.appointments);
        window.location.reload();
    });
}

setupLogin();
setupPatient();
setupAppointment();
setupRecords();
setupDemoPeriod();
