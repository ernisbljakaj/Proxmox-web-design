# Proxmox Manager Backend

Java 25 API gateway / application-management layer between a frontend and Proxmox VE.
HTTP/REST + WebSocket. **No SSH, no automatic user/token provisioning, no password-hash
retrieval, no TLS/SSL configuration in code.**

## Requirements
- JDK 25, Maven 3.9+
- MariaDB 10.6+ / 11.x (you populate it yourself)
- Docker (only for the optional Testcontainers integration tests)

## Build & run
~~~bash
cp .env.example .env   # then edit
mvn clean package
java -jar target/proxmox-manager-backend.jar
~~~
Run tests: `mvn test` (Testcontainers tests auto-skip without Docker).

## Database
Apply `src/main/resources/db/schema.sql`, then insert users, password hashes and per-user
Proxmox tokens yourself. The backend never writes credentials. One token per user
(`proxmox_tokens.user_id` is UNIQUE).

Supported `password_hash` formats:
- bcrypt: `$2a$` / `$2b$` / `$2y$` (pure-Java verification, no JNA/libcrypt)
- `pbkdf2-sha256$<iterations>$<saltBase64>$<hashBase64>`

Generate a bcrypt hash (example): `htpasswd -bnBC 12 "" 'yourpassword' | tr -d ':\n'`

## Configuration (.env)
| Key | Meaning |
|-----|---------|
| APP_HOST / APP_PORT | Bind address/port |
| DB_HOST / DB_PORT / DB_NAME / DB_USER / DB_PASSWORD | MariaDB connection |
| PROXMOX_HOST / PROXMOX_PORT | Proxmox API endpoint |
| PROXMOX_SCHEME | `https` (default) or `http` if the endpoint explicitly supports it |
| PROXMOX_CONNECT_TIMEOUT / PROXMOX_REQUEST_TIMEOUT | milliseconds |
| SESSION_TIMEOUT_MINUTES | server-side session lifetime |

`PROXMOX_SCHEME` is the only addition beyond the base spec; it lets the client match the
transport your deployment actually uses. **No certificate verification is disabled.** For a
self-signed PVE cert, trust it at the JVM/deployment level (e.g. import the PVE CA into a
truststore and pass `-Djavax.net.ssl.trustStore=...`). That is deployment configuration, not
backend TLS code.

## Authentication & sessions
- `POST /api/auth/login` verifies the stored hash, loads the user's token, creates a
  server-side session (SHA-256-hashed opaque identifier stored in `sessions`), and sets an
  `HttpOnly; SameSite=Lax` cookie. The Proxmox token is never returned.
- `POST /api/auth/logout` invalidates the session. `GET /api/auth/me` returns the current user.
- Every protected route validates the session, loads the user, and loads **that user's** token.
- Sessions expire and are purged periodically.

## HTTP endpoints
All responses use `{ "success": true, "data": ... }` or
`{ "success": false, "error": { "code", "message" } }`.

| Method | Path | Proxmox call |
|--------|------|--------------|
| GET | /api/proxmox/nodes | GET /nodes |
| GET | /api/proxmox/nodes/{node} | GET /nodes/{node}/status |
| GET | /api/proxmox/vms | GET /cluster/resources?type=vm (permission-filtered, aggregated) |
| GET | /api/proxmox/nodes/{node}/vms | GET /nodes/{node}/qemu |
| GET | /api/proxmox/vms/{vmid} | VM config (node resolved via resources) |
| GET | /api/proxmox/vms/{vmid}/status | status/current |
| GET | /api/proxmox/vms/{vmid}/config | config |
| POST | /api/proxmox/vms/{vmid}/{start,shutdown,stop,reboot,reset,suspend,resume} | status/{action} |
| POST | /api/proxmox/nodes/{node}/vms | POST /nodes/{node}/qemu |
| DELETE | /api/proxmox/vms/{vmid} | DELETE /nodes/{node}/qemu/{vmid} |
| POST | /api/proxmox/vms/{vmid}/clone | clone |
| PUT | /api/proxmox/vms/{vmid}/config | config |
| PUT | /api/proxmox/vms/{vmid}/resize | resize |
| POST | /api/proxmox/vms/{vmid}/migrate | migrate |
| GET | /api/proxmox/nodes/{node}/tasks/{upid}/status | tasks/{upid}/status |
| GET | /api/proxmox/nodes/{node}/tasks/{upid}/log | tasks/{upid}/log |
| GET | /api/users/me · /api/users (admin) | local DB |

Task-based operations return `202` with the Proxmox `UPID`. VM creation returns `201`.
vmid-based routes resolve the node through `/cluster/resources` using the user's token, so a
VM that is not visible to that token yields `404` (user isolation), and Proxmox still enforces
its own permissions on every forwarded call.

Status codes: 200/201/202 success; 400 invalid request; 401 unauthenticated; 403 forbidden;
404 not found; 409 conflict; 422 invalid operation/config; 502 Proxmox failure; 504 Proxmox
timeout; 500 internal error. Upstream 401/403 map to 403, 404 to 404, 400 to 422, others to 502.

## VNC / noVNC console
Verified against current Proxmox sources (`qemu-server` Qemu.pm, `pve-access-control`
AccessControl.pm, `pve-http-server` AnyEvent.pm):
- `vncproxy` and `vncwebsocket` accept API tokens.
- The VNC ticket is verified **at the WebSocket upgrade** via the `vncticket` query parameter
  plus the user's `PVEAPIToken` header. There is no "send ticket as first frame" step for VM VNC.
- Modern PVE returns a separate VNC `password` (also embedded as `password:PVEVNC:...` in the
  ticket) that noVNC needs for RFB authentication.
- The `vncproxy` worker waits ~10 s for the upgrade; `pveproxy` rejects fragmented WS frames.

Flow implemented here (mirrors Proxmox's own UI):
1. `POST /api/proxmox/vms/{vmid}/console` — validates session + VM access + running state,
   calls `vncproxy?websocket=1`, returns `{node, vmid, port, ticket, password, wsUrl}`.
   The ticket/password are short-lived, VM-scoped VNC credentials — **not** the API token.
2. Frontend opens `WS /api/proxmox/vms/{vmid}/console/ws?node=..&port=..&ticket=..` (cookie auth).
   The upgrade is rejected with 401 if unauthenticated. The backend connects upstream with the
   user's token, then forwards complete binary/text frames bidirectionally (reassembling
   fragmented upstream frames). noVNC uses `password` for VNC auth.

> Deviation from the original spec: ticket acquisition happens in the REST console call rather
> than inside the WS handler. This is required so noVNC receives the VNC password and so the
> 10-second accept window is respected, while keeping the VNC stream pure binary and the API
> token server-side.

## Security limitations (plain HTTP)
Per the spec the backend does not configure HTTPS. Session cookies and credentials over plain
HTTP are exposed to network interception. Deploy behind a trusted network / TLS-terminating
reverse proxy. This is a deployment limitation, not something the backend mitigates in code.

## Testing
Unit tests mock Proxmox responses (JDK HttpServer stub + Mockito). `DatabaseIntegrationTest`
uses Testcontainers MariaDB and is skipped without Docker. The bidirectional VNC proxy is
exercised against a real Proxmox test environment (never production) — see console flow above.
