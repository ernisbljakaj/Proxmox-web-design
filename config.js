"use strict";

/* ==========================================================================
   KONFIGURATION - hier einstellen, sonst nichts anfassen
   ==========================================================================
   Ziel ist dein Webserver in der VM auf dem Proxmox - nicht die Proxmox-API.
   ========================================================================== */

window.CONFIG = {

    /* --- DAS WICHTIGSTE ------------------------------------------------- */

    // URL des Webservers in der VM, z.B. "http://192.168.1.50:8080"
    apiUrl: "http://DEIN-WEBSERVER:PORT",

    // Login-Endpunkt auf diesem Webserver
    loginPath: "/api/auth/login",

    // Feldnamen, die dein Webserver erwartet
    usernameField: "username",
    passwordField: "password",

    // Wo steht das Token in der Antwort? (Punkt-Pfad)
    // z.B. "token" | "access_token" | "data.ticket"
    tokenPath: "token",

    /* --- OPTIONAL ------------------------------------------------------- */

    method: "POST",        // POST oder GET
    bodyType: "json",      // "json" oder "form" (bei POST)
    extraFields: {},       // z.B. { "grant_type": "password" }

    usernamePath: "",      // z.B. "user.name"; leer = Name aus dem Formular
    csrfPath: "",          // z.B. "data.CSRFPreventionToken"

    successCodes: [200, 201],   // HTTP-Codes, die als Erfolg gelten
    credentials: "omit",        // "include", falls dein Server Cookies setzt

    // Protokoll anzeigen - damit du sehen kannst, was gesendet wird
    debug: true,

    // Optional: nach Login eine URL aufrufen (zum Testen)
    testPath: "",               // z.B. "/api/me"
    testHeaders: { "Authorization": "Bearer {{token}}" }
};

/* ==========================================================================
   Proxmox-API-Beispiel (nur falls du doch die Proxmox-API meinst):

   apiUrl:        "https://192.168.1.10:8006",
   loginPath:     "/api2/json/access/ticket",
   bodyType:      "form",
   tokenPath:     "data.ticket",
   usernamePath:  "data.username",
   csrfPath:      "data.CSRFPreventionToken",
   successCodes:  [200],
   credentials:   "include",
   testPath:      "/api2/json/version",
   testHeaders:   {}

   Achtung: die Proxmox-API schickt keine CORS-Header -> nur ueber Proxy nutzbar.
   ========================================================================== */
