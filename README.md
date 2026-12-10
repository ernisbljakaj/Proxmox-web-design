# VirtuDesk – Login, VM-Übersicht und Konsole

Das Frontend verwendet die Cookie-Session des Java-Backends. Ohne Backend zeigt es keine VMs an. Ein Demo-Modus ist ausdrücklich aktivierbar und klar markiert; Backend-Fehler schalten ihn nicht ein.

Für die Bereitstellung unter Apache auf HTTP-Port 80 in der geschützten Testumgebung gibt es eine [separate Anleitung](deployment/DEPLOYMENT.md) und eine [VirtualHost-Vorlage](deployment/apache/virtudesk.conf.template). Auf dem Zielserver werden nur der gebaute `dist/`-Ordner und Apache benötigt; Node.js und npm werden dort nicht gebraucht. Der Produktions-Build deaktiviert den Demo-Modus stets.

## Lokal starten

1. `npm install`
2. Mit Backend: `npm run dev`. Der Vite-Proxy leitet HTTP und WebSocket unter `/api` an `http://localhost:8080` weiter.
3. Ohne Backend: `VITE_DEMO_MODE=true npm run dev`. Beliebige nichtleere Anmeldedaten reichen nur im Demo-Modus; es werden keine Zugangsdaten gespeichert.

Die Proxy-Adresse kann über `VIRTUDESK_BACKEND_URL` gesetzt werden, zum Beispiel in einer lokalen `.env.local`. Keine echten Passwörter oder Tokens in `VITE_`-Variablen eintragen: Diese sind im Browser sichtbar.

## Anmeldung

Die ursprüngliche Login-Oberfläche hatte eine „Proxmox-Benutzer-ID“ und ein Realm-Feld (`pve`/`pam`). Das tatsächliche Backend authentifiziert stattdessen einen **lokalen VirtuDesk-Benutzer** aus MariaDB und prüft dessen gespeicherten Passwort-Hash. Es verwendet danach serverseitig den diesem Benutzer zugeordneten Proxmox-API-Token. Der Browser erhält nur ein HttpOnly-Session-Cookie. Deshalb hat die integrierte Oberfläche kein Realm-Feld und fordert den VirtuDesk-Benutzernamen an.

## Funktionen und Grenzen

- `GET /api/auth/me` stellt die Session beim Laden wieder her; `POST /api/auth/login` und `/api/auth/logout` melden an beziehungsweise ab.
- `GET /api/proxmox/vms` lädt die sichtbaren VMs. Die Liste aktualisiert sich im sichtbaren Tab alle 15 Sekunden.
- Je nach Status zeigt die Oberfläche Starten, Herunterfahren und Neustarten. Vor dem Aufruf ist eine Bestätigung nötig. Das Frontend verfolgt die Task-ID, meldet Fehler und lädt danach die VM-Liste neu. Im Demo-Modus werden die Aktionen nur lokal simuliert.
- Bei laufenden VMs holt `POST /api/proxmox/vms/{vmid}/console` ein kurzlebiges VNC-Ticket; noVNC öffnet den WebSocket sofort über dieselbe Origin. Ticket und VNC-Passwort werden nicht dauerhaft gespeichert.
- Die tatsächliche Schreibberechtigung erzwingt Proxmox anhand des benutzerspezifischen Tokens. Das Backend hat keine zusätzliche Rollenprüfung für VM-Aktionen; die Oberfläche kann Schreibrechte nicht vorab ermitteln. Weitere Backend-Verwaltungsrouten sind nicht Teil dieser Oberfläche.
- Der kopierte Backend-Stand verwendet JNA/`libcrypt` zur Passwortprüfung. Sein HTTP-Client akzeptiert derzeit jedes Proxmox-TLS-Zertifikat. Das muss der Backend-Eigentümer vor Produktiveinsatz beurteilen; die Kopie hier wurde nicht eigenständig verändert.

Prüfungen: `npm run lint`, `npx tsc --noEmit`, `npm run build`.
