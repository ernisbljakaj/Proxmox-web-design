"use strict";

/* ==========================================================================
   Einstellungen stehen in config.js - hier nichts anpassen
   ========================================================================== */

const CONFIG = window.CONFIG || {};

const STORAGE_TOKEN = "loginToken";
const STORAGE_USER = "loginUser";
const STORAGE_CSRF = "loginCsrf";

const form = document.getElementById("loginForm");
const elUser = document.getElementById("username");
const elPass = document.getElementById("password");
const elMsg = document.getElementById("message");
const btnLogin = document.getElementById("loginBtn");
const btnTest = document.getElementById("testBtn");
const btnLogout = document.getElementById("logoutBtn");

function getPath(obj, dotPath) {
    if (!dotPath) return undefined;
    return String(dotPath).split(".").reduce(
        (acc, key) => (acc == null ? acc : acc[key]),
        obj
    );
}

function render(value, vars) {
    if (typeof value !== "string") return value;
    return value.replace(/\{\{\s*(\w+)\s*\}\}/g, (match, key) => (
        Object.prototype.hasOwnProperty.call(vars, key) ? String(vars[key]) : match
    ));
}

function renderDeep(value, vars) {
    if (typeof value === "string") return render(value, vars);
    if (Array.isArray(value)) return value.map((v) => renderDeep(v, vars));
    if (value && typeof value === "object") {
        const out = {};
        for (const [k, v] of Object.entries(value)) out[k] = renderDeep(v, vars);
        return out;
    }
    return value;
}

function fullUrl(p) {
    return String(CONFIG.apiUrl).replace(/\/+$/, "") + "/" + String(p || "").replace(/^\/+/, "");
}

function setMessage(text, ok) {
    elMsg.textContent = text;
    elMsg.className = ok ? "ok" : "error";
}

function log(label, value) {
    if (!CONFIG.debug) return;
    const box = document.getElementById("log");
    if (!box) return;
    const text = typeof value === "string" ? value : JSON.stringify(value, null, 2);
    box.textContent += "[" + new Date().toLocaleTimeString() + "] " + label + ": " + text + "\n";
    box.scrollTop = box.scrollHeight;
}

function safeFields(fields) {
    const copy = Object.assign({}, fields);
    const key = CONFIG.passwordField || "password";
    if (Object.prototype.hasOwnProperty.call(copy, key)) copy[key] = "***";
    return copy;
}

function loginFields(username, password) {
    const fields = Object.assign({}, CONFIG.extraFields || {});
    fields[CONFIG.usernameField || "username"] = username;
    fields[CONFIG.passwordField || "password"] = password;
    return fields;
}

function parseBody(text) {
    try { return JSON.parse(text); } catch (e) { return text; }
}

async function doLogin(event) {
    if (event) event.preventDefault();

    const username = elUser.value.trim();
    const password = elPass.value;

    if (!username || !password) {
        setMessage("Bitte Benutzername und Passwort eingeben.", false);
        return;
    }

    setMessage("Anmelden ...", true);
    btnLogin.disabled = true;

    try {
        const fields = loginFields(username, password);
        const method = String(CONFIG.method || "POST").toUpperCase();
        const isForm = String(CONFIG.bodyType || "json").toLowerCase() === "form";

        let url = fullUrl(CONFIG.loginPath);
        const options = {
            method,
            credentials: CONFIG.credentials || "omit",
            headers: {}
        };

        if (method === "GET" || method === "HEAD") {
            url += (url.includes("?") ? "&" : "?") + new URLSearchParams(fields).toString();
        } else {
            options.headers["Content-Type"] = isForm
                ? "application/x-www-form-urlencoded"
                : "application/json";
            options.body = isForm
                ? new URLSearchParams(fields).toString()
                : JSON.stringify(fields);
        }

        log("SENDEN", {
            url: (method === "GET" || method === "HEAD") ? url.split("?")[0] : url,
            method,
            felder: safeFields(fields),
            headers: options.headers
        });

        const response = await fetch(url, options);
        const data = parseBody(await response.text());
        log("ANTWORT", { status: response.status, body: data });

        const okCodes = (CONFIG.successCodes || [200, 201]).map(Number);

        if (!okCodes.includes(response.status)) {
            const detail = typeof data === "string" ? data : JSON.stringify(data);
            setMessage("Login fehlgeschlagen (HTTP " + response.status + "): " + detail, false);
            return;
        }

        const token = getPath(data, CONFIG.tokenPath);
        if (CONFIG.tokenPath && !token && token !== 0) {
            setMessage("Token fehlt in der Antwort (Pfad: " + CONFIG.tokenPath + ")", false);
            return;
        }

        const user = getPath(data, CONFIG.usernamePath) || username;
        const csrf = getPath(data, CONFIG.csrfPath) || "";
        localStorage.setItem(STORAGE_TOKEN, String(token ?? ""));
        localStorage.setItem(STORAGE_USER, String(user));
        localStorage.setItem(STORAGE_CSRF, String(csrf));

        let text = "Angemeldet als " + user;
        if (token) text += " - Token gespeichert";
        setMessage(text, true);

        if (CONFIG.testPath) await doTest();

    } catch (error) {
        log("FEHLER", error.message);
        setMessage("Fehler: " + error.message + " - pruefe apiUrl und CORS.", false);
    } finally {
        btnLogin.disabled = false;
    }
}

async function doTest() {
    if (!CONFIG.testPath) {
        setMessage("Keine Test-URL eingestellt (CONFIG.testPath).", false);
        return;
    }

    const token = localStorage.getItem(STORAGE_TOKEN) || "";
    const username = localStorage.getItem(STORAGE_USER) || "";
    const csrf = localStorage.getItem(STORAGE_CSRF) || "";
    const headers = renderDeep(CONFIG.testHeaders || {}, { token, username, csrf });

    const url = fullUrl(CONFIG.testPath);
    log("SENDEN", { zweck: "Test", url, method: "GET", headers });

    try {
        const response = await fetch(url, {
            method: "GET",
            headers,
            credentials: CONFIG.credentials || "omit"
        });
        const data = parseBody(await response.text());
        log("ANTWORT", { zweck: "Test", status: response.status, body: data });
        const detail = typeof data === "string" ? data : JSON.stringify(data);
        setMessage("Test HTTP " + response.status + ": " + detail, response.ok);
    } catch (error) {
        log("FEHLER", "Test: " + error.message);
        setMessage("Test-Fehler: " + error.message, false);
    }
}

function doLogout() {
    localStorage.removeItem(STORAGE_TOKEN);
    localStorage.removeItem(STORAGE_USER);
    localStorage.removeItem(STORAGE_CSRF);
    const box = document.getElementById("log");
    if (box) box.textContent = "";
    elPass.value = "";
    setMessage("Abgemeldet.", true);
}

form.addEventListener("submit", doLogin);
btnTest.addEventListener("click", doTest);
btnLogout.addEventListener("click", doLogout);

const savedUser = localStorage.getItem(STORAGE_USER);
if (String(CONFIG.apiUrl).includes("DEIN-")) {
    setMessage("Bitte zuerst config.js ausfuellen (apiUrl).", false);
} else if (savedUser) {
    const hasToken = localStorage.getItem(STORAGE_TOKEN) ? "vorhanden" : "fehlt";
    setMessage("Gespeicherte Anmeldung: " + savedUser + " (Token: " + hasToken + ")", true);
}
