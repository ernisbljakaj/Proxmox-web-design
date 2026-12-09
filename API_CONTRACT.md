You're right — the frontend only talks to *your backend*. Here's the contract purely from the frontend's perspective, with no Proxmox internals.

---

## Conventions

- **Base:** same origin, all paths under `/api`
- **Auth:** `PM_SESSION` HttpOnly cookie (browser sends automatically with `credentials: 'include'`)
- **Envelope (always):**
  ```json
  { "success": true,  "data": … }
  { "success": false, "error": { "code": "…", "message": "…" } }
  ```
- **Async ops** return `202` with a task id (`upid`). Poll until done.
- **401** = session gone → show login. **403** = not allowed. **404** = doesn't exist or not yours. **422** = validation. **502/504** = backend can't reach infra.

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
| GET | `/api/proxmox/vms/{vmid}` | Config object (see below) | Node auto-resolved |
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
→ `{ updated: true }`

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

Poll status every ~1.5 s until `status === "stopped"`, then check `exitstatus === "OK"`. Toast success/failure, refresh affected VM.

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
Build absolute: `(protocol==='https:'?'wss':'ws') + '://' + host + data.wsUrl`. Cookie sent automatically. **Open within ~10 s** of step 1.

The socket carries raw binary RFB. Feed to noVNC:
```js
import RFB from '@novnc/novnc/core/rfb.js';
const rfb = new RFB(container, wsAbsoluteUrl, {
  credentials: { password: data.password }
});
rfb.scaleViewport = true;
```
- Unauthenticated → HTTP 401 before upgrade
- Failure → WS close 1011
- Sanity check: first bytes = `RFB 003.008\n`
- `password` is the VNC auth credential. `ticket` is opaque. Neither is an API token.

---

## Frontend implementation checklist

1. Login / logout / session restore (`me` on boot, global 401 → login)
2. Fleet table from `GET /api/proxmox/vms` + search/filter/sort + auto-refresh
3. Node overview from `GET /api/proxmox/nodes`
4. VM detail drawer/page (status + config)
5. Lifecycle buttons → POST action → track upid → poll → toast + refresh
6. Create / clone / migrate / resize / config-edit / delete forms with 422 error display
7. Task monitor (polling + log viewer)
8. Console: ticket call → noVNC WS with returned `password`
9. Admin-only users list (role-gated)
10. Global error handler mapping `error.code` + status to UI feedback

That's the entire surface. Nothing else exists.