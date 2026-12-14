# API-Vertrag – Backend `origin/Backend-Proxmox-Website` (`04fd41519d6f3b607e093c97a84a2567ca71cb63`)

Die Angaben basieren auf den tatsächlich registrierten Routen in `backend/src/main/java/com/proxmox/manager/Main.java` und den Controllern. Das Frontend verwendet aktuell Auth, VM-Liste, Lifecycle, Task-Status und Konsole.

## Conventions

- **Base:** same origin, all paths under `/api`
- **Auth:** `PM_SESSION` HttpOnly cookie (browser sends automatically with `credentials: 'include'`)
- **Envelope (always):**
  ```json
  { "success": true,  "data": … }
  { "success": false, "error": { "code": "…", "message": "…" } }
  ```
- **Asynchrone Aktionen** liefern `202` und `upid`; VM-Erstellung liefert `201` und `upid`. Polling bis zum Task-Ende.
- **401** = session gone → show login. **403** = not allowed. **404** = doesn't exist or not yours. **422** = validation. **502/504** = backend can't reach infra.

## Berechtigungen und Grenzen

Alle VM-Routen prüfen die Session und benutzen den zum angemeldeten Benutzer hinterlegten Proxmox-Token. VM-ID-Routen lösen den Node über die mit diesem Token sichtbare Cluster-Liste auf; unsichtbare VMs ergeben 404. Die VM-Aktionsrouten haben **keine zusätzliche Rollenprüfung** im Backend. Proxmox muss jede Aktion anhand der Rechte dieses Tokens serverseitig erlauben oder mit 403 ablehnen. Die Oberfläche kann verfügbare Aktionen nur nach VM-Status anzeigen, nicht nach Tokenrechten. Ein durchgängig abgesicherter Schreibrechte-Nachweis braucht einen passenden Proxmox-Testtoken und eine Prüfung gegen eine Testumgebung.

Der neue Backend-Stand verwendet JNA/`libcrypt` zur Passwortprüfung (README nennt yescrypt). Die TLS-Änderung in `Main.java` akzeptiert derzeit sämtliche Zertifikate der Proxmox-REST- und WebSocket-Verbindungen; das ist vor einem produktiven Einsatz mit dem Backend-Eigentümer zu klären. `backend/` ist eine unveränderte Kopie seines Quellstands.

---

## Auth

| Method | Path | Body | Response `data` | Notes |
|--------|------|------|-----------------|-------|
| POST | `/api/auth/login` | `{ username, password }` | `{ id, username, role, expiresAt }` | Sets cookie. 401 bad creds, 403 disabled, 500 no token configured for user |
| POST | `/api/auth/logout` | — | `{ loggedOut: true }` | Clears cookie |
| GET | `/api/auth/me` | — | `{ id, username, role, expiresAt: null }` | Call on boot; 401 → login screen |

---

## Users

| Method | Path | Response `data` | Notes |
|--------|------|-----------------|-------|
| GET | `/api/users/me` | `{ id, username, role, active, createdAt }` | Any authenticated user |
| GET | `/api/users` | `[{ id, username, role, active, createdAt }, …]` | **Admin only** (403 otherwise). Never exposes hashes/tokens |

---

## Nodes

| Method | Path | Response `data` |
|--------|------|-----------------|
| GET | `/api/proxmox/nodes` | Array of `{ node, status, cpu, maxcpu, mem, maxmem, disk, maxdisk, uptime, … }` |
| GET | `/api/proxmox/nodes/{node}` | Single node object (same shape + detail) |

---

## VMs — listing & info

| Method | Path | Response `data` | Notes |
|--------|------|-----------------|-------|
| GET | `/api/proxmox/vms` | Array of `{ vmid, node, name, status, maxmem, maxdisk, mem, cpu, uptime, tags, template, … }` | **Main fleet table source.** Already filtered to what this user can see. `cpu` is 0–1 fraction; sizes in bytes |
| GET | `/api/proxmox/nodes/{node}/vms` | Same shape, scoped to one node | |
| GET | `/api/proxmox/vms/{vmid}` | Config object (see below) | Identisch zu `/config`; Node auto-resolved |
| GET | `/api/proxmox/vms/{vmid}/status` | `{ status, cpu, mem, maxmem, disk, maxdisk, uptime, name, … }` | Runtime state |
| GET | `/api/proxmox/vms/{vmid}/config` | Flat key/value map: `{ name, memory, cores, sockets, ostype, scsihw, scsi0, net0, boot, description, tags, … }` | Values are strings/numbers as-is |

> All `{vmid}` routes → **404 if not visible to this user**. **422** if vmid invalid.

---

## VM lifecycle (all async → 202)

`POST /api/proxmox/vms/{vmid}/{action}`  
Actions: `start` · `shutdown` · `stop` · `reboot` · `reset` · `suspend` · `resume`  
No body. → `{ vmid, action, upid }`. Poll the upid (Tasks section).

---

## VM mutations

### Create — `POST /api/proxmox/nodes/{node}/vms` → 201
```json
{
  "vmid": 120,           // required, 100–999999999
  "name": "test-vm",     // required, DNS-like
  "memory": 4096,        // required, MiB, 16–1048576
  "cores": 2,            // required, 1–256
  "sockets": 1,          // optional, 1–8
  "ostype": "l26",       // optional
  "scsihw": "virtio-scsi-pci", // optional
  "scsi0": "local-lvm:32",     // required, "storage:size[,opts]"
  "net0": "virtio,bridge=vmbr0", // optional
  "boot": "order=scsi0", // optional
  "ide2": "…", "cpu": "…", "agent": "…", "onboot": true,
  "description": "…", "tags": "…"
}
// → { vmid, upid }
```

### Delete — `DELETE /api/proxmox/vms/{vmid}` → 202
→ `{ vmid, upid }`

### Clone — `POST /api/proxmox/vms/{vmid}/clone` → 202
```json
{ "newid": 121, "name": "…", "target": "pve2", "full": true,
  "storage": "local-lvm", "description": "…", "snapname": "…" }
// → { newid, upid }
```

### Update config — `PUT /api/proxmox/vms/{vmid}/config` → 200 (sync)
Body = flat key/value map. Only allowlisted keys accepted (unknown → 422). Allowed: `name, memory, cores, sockets, boot, onboot, description, tags, agent, balloon, cpu, vga, scsihw, ostype, tablet, kvm, acpi, numa, localtime, protection, machine, hotplug, cpuunits, cpulimit, vcpus, shares, watchdog, smbios1, hugepages, freeze` + patterned `net\d+, ipconfig\d+, scsi\d+, sata\d+, ide\d+, virtio\d+, efidisk\d+, tpmstate\d+, rng\d+, audio\d+, usb\d+, serial\d+, parallel\d+`. Scalar values only.  
→ Upstream-Daten oder bei leerem Ergebnis `{ updated: true }`

### Resize — `PUT /api/proxmox/vms/{vmid}/resize` → 200 (sync)
```json
{ "disk": "scsi0", "size": "+10G" }   // grow-only: +<n>[K|M|G|T]
// → { resized: true }
```

### Migrate — `POST /api/proxmox/vms/{vmid}/migrate` → 202
```json
{ "target": "pve2", "online": true, "withLocalDisks": true,
  "bwlimit": 100000, "targetstorage": "local-lvm" }
// → { upid }
```

---

## Tasks

Every async op returns a `upid`. The **node is the 2nd colon-separated segment** of the upid string.

| Method | Path | Response `data` |
|--------|------|-----------------|
| GET | `/api/proxmox/nodes/{node}/tasks/{upid}/status` | `{ status: "running"\|"stopped", exitstatus: "OK"\|"ERROR: …", upid, node, type, id, user, starttime, … }` |
| GET | `/api/proxmox/nodes/{node}/tasks/{upid}/log?start=0&limit=50` | `[{ n, t }, …]` (line number + text). Paginate with `start` |

Poll status every ~1.5 s until `status === "stopped"`, then check `exitstatus === "OK"`. Das Frontend beendet sein Polling nach 60 Statusabfragen mit je 1,5 s Wartezeit zuzüglich Antwortzeiten mit einem Hinweis und lädt die VM-Liste neu; diese wird zusätzlich alle 15 s aktualisiert, solange der Tab sichtbar ist.

---

## Console (VNC / noVNC) — two-step

### Step 1 — `POST /api/proxmox/vms/{vmid}/console?node={node}`
`node` optional (auto-resolved). VM must be running (else 409).
```json
{
  "node": "pve1",
  "vmid": 100,
  "port": 5901,
  "ticket": "abcdefgh:PVEVNC:…",
  "password": "abcdefgh",
  "wsUrl": "/api/proxmox/vms/100/console/ws?node=pve1&port=5901&ticket=…"
}
```

### Step 2 — open WebSocket at `wsUrl`
Build absolute: `(protocol==='https:'?'wss':'ws') + '://' + host + data.wsUrl`. Der Browser sendet das Host-Cookie `PM_SESSION` (Path=/, HttpOnly, SameSite=Lax, über HTTP ohne Secure). Java prüft es im `wsBeforeUpgrade`. Die gelieferte URL ist bereits für den Browser kodiert. Javalin liest den dekodierten Query-Wert. Java kodiert ihn für den zweiten Hop als `vncticket` neu und setzt `Authorization: PVEAPIToken=…`.

**Sofort verbinden.** Der Proxmox-QEMU-Worker wartet versionsabhängig etwa zehn Sekunden auf eine Verbindung. Im JSON fehlt eine Ablaufzeit. Dieses Verbindungsfenster unterscheidet sich von der Signaturgültigkeit des Tickets und der Laufzeit der VirtuDesk-Session. Pro Öffnen wird ein frisches Ticket angefordert. Port 5900 ist gültig und Teil der Query. Der Browser verbindet sich zum HTTP-Port der Oberfläche. [Proxmox QEMU-Implementierung](https://github.com/proxmox/qemu-server/blob/master/src/PVE/API2/Qemu.pm)

The socket carries raw binary RFB. Feed to noVNC:
```js
const { default: RFB } = await import('@novnc/novnc');
const rfb = new RFB(container, wsAbsoluteUrl, {
  credentials: { password: data.password }
});
rfb.scaleViewport = true;
```
- Unauthenticated → HTTP 401 before upgrade
- Nach einem erfolgreichen Upgrade schliesst ein fehlender Principal mit 1008. Fehler bei Parametern oder beim Upstream-Aufbau schliessen mit 1011. Spätere Upstream-Close-Codes können weitergereicht werden.
- Sanity check: first bytes = `RFB 003.008\n`
- `password` is the VNC auth credential. `ticket` is opaque. Neither is an API token.

---

## Nicht in der Oberfläche verwendete Routen

Die Backend-Routen für Nodes, Benutzerverwaltung (Adminrolle), VM-Erstellung, Löschen, Klonen, Konfigurationsänderung, Resize, Migration und Task-Log sind vorhanden, aber in dieser auf Login, VM-Übersicht und Konsole beschränkten Oberfläche nicht angeboten.
