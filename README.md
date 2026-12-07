# VirtuDesk

Eine responsive React-Oberfläche für den Zugriff auf zugewiesene Proxmox-VMs. Der Standard ist ein klar markierter, vollständig lokaler Demo-Modus — es werden keine echten Zugangsdaten gespeichert oder an einen Server gesendet.

## Lokal starten

```bash
npm install
cp .env.example .env
npm run dev
```

Danach die von Vite ausgegebene URL öffnen. Im Demo-Modus funktioniert jede nicht-leere Benutzer-ID mit jedem nicht-leeren Passwort. Die Demo-Anmeldung ist ausschließlich im Vite-Entwicklungsmodus mit `VITE_API_MODE=mock` verfügbar; Produktions-Builds leiten das Login immer an die API weiter.

## Befehle

```bash
npm run dev      # Entwicklungsserver
npm run build    # TypeScript-Prüfung und Produktions-Build
npm run lint     # ESLint
npm run preview  # lokalen Produktions-Build anzeigen
```

## Konfiguration und API-Vertrag

`VITE_API_MODE=mock` aktiviert die Mock-API in `src/api/client.ts`. Mit `VITE_API_MODE=backend` werden alle Anfragen an `VITE_API_BASE_URL` gestellt. Erwartete Schnittstellen:

| Methode | Endpunkt | Zweck |
| --- | --- | --- |
| POST | `/auth/login` | `{ username, password, realm }` → `{ user, accessToken }` |
| POST | `/auth/logout` | Sitzung beenden |
| GET | `/auth/me` | aktuellen Benutzer laden |
| GET | `/vms` | verfügbare VMs laden |
| POST | `/vms/:id/console` | signierte noVNC-Verbindungsdaten erzeugen |

Die tatsächliche noVNC-Einbettung und sichere Token-/Cookie-Strategie gehören zum Backend-Vertrag. Das UI stellt dafür bereits den Remote-Konsolencontainer und Zustände für Aufbau, Erfolg, Abbruch, Fehler und Sitzungsauslauf bereit.

## Struktur

- `src/App.tsx` – Seiten, Navigation und UI-Interaktionen
- `src/api/client.ts` – zentraler Mock-/Backend-Adapter
- `src/types.ts` – geteilte Domänentypen
- `src/styles.css` – Tailwind-Integration sowie Designsystem mit Dark/Light Mode und responsiven Layouts
