export type User = { id: number; username: string; role: string; expiresAt: string | null }
export type Vm = { vmid: number; node: string; name?: string; status: string; tags?: string; maxmem?: number; mem?: number; cpu?: number }
export type ConsoleTicket = { node: string; vmid: number; port: number; ticket: string; password: string; wsUrl: string }
export type VmAction = 'start' | 'shutdown' | 'reboot'
export type VmTask = { vmid: number; action: VmAction; upid: string }
export type TaskStatus = { status: string; exitstatus?: string }

// Vite replaces DEV with false in production builds, so demo data cannot be enabled there.
export const demoMode = import.meta.env.DEV && import.meta.env.VITE_DEMO_MODE === 'true'

export class ApiError extends Error {
  constructor(public status: number, public code: string, message: string) { super(message) }
}

type Envelope<T> = { success: true; data: T } | { success: false; error: { code: string; message: string } }

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  let response: Response
  try {
    response = await fetch(`/api${path}`, {
      ...init,
      credentials: 'include',
      headers: { ...(init?.body ? { 'Content-Type': 'application/json' } : {}), ...init?.headers },
    })
  } catch {
    throw new ApiError(0, 'NETWORK_ERROR', 'Das Backend ist nicht erreichbar.')
  }
  let payload: Envelope<T>
  try { payload = await response.json() as Envelope<T> }
  catch { throw new ApiError(response.status, 'INVALID_RESPONSE', 'Ungültige Antwort des Backends.') }
  if (!response.ok || !payload.success) {
    const error = payload.success ? undefined : payload.error
    throw new ApiError(response.status, error?.code ?? 'API_ERROR', error?.message ?? 'Die Anfrage ist fehlgeschlagen.')
  }
  return payload.data
}

const demoUser: User = { id: 1, username: 'Lena Meier', role: 'Demo-Benutzerin', expiresAt: null }
const demoVms: Vm[] = [
  { vmid: 104, node: 'pve-01', name: 'Windows 11 – Informatik', status: 'running' },
  { vmid: 116, node: 'pve-02', name: 'Ubuntu Development', status: 'running' },
  { vmid: 121, node: 'pve-01', name: 'Windows Server Lab', status: 'stopped' },
]
let demoLoggedIn = false
let demoUsername = demoUser.username
const demoMachines = demoVms.map(vm => ({ ...vm }))

export const api = {
  async login(username: string, password: string): Promise<User> {
    if (demoMode) {
      if (!username.trim() || !password) throw new ApiError(400, 'VALIDATION_ERROR', 'Benutzername und Passwort sind erforderlich.')
      demoLoggedIn = true
      demoUsername = username.trim()
      return { ...demoUser, username: demoUsername }
    }
    return request<User>('/auth/login', { method: 'POST', body: JSON.stringify({ username, password }) })
  },
  async me(): Promise<User> {
    if (demoMode) {
      if (!demoLoggedIn) throw new ApiError(401, 'UNAUTHENTICATED', 'Nicht angemeldet.')
      return { ...demoUser, username: demoUsername }
    }
    return request<User>('/auth/me')
  },
  async logout(): Promise<void> {
    if (demoMode) { demoLoggedIn = false; return }
    await request<{ loggedOut: boolean }>('/auth/logout', { method: 'POST' })
  },
  async vms(): Promise<Vm[]> {
    if (demoMode) return demoMachines.map(vm => ({ ...vm }))
    return request<Vm[]>('/proxmox/vms')
  },
  async vmAction(vmid: number, action: VmAction): Promise<VmTask> {
    if (demoMode) {
      const vm = demoMachines.find(item => item.vmid === vmid)
      if (!vm) throw new ApiError(404, 'NOT_FOUND', 'VM nicht gefunden.')
      vm.status = action === 'start' ? 'running' : action === 'shutdown' ? 'stopped' : 'running'
      return { vmid, action, upid: `UPID:${vm.node}:demo` }
    }
    return request<VmTask>(`/proxmox/vms/${vmid}/${action}`, { method: 'POST' })
  },
  async taskStatus(upid: string): Promise<TaskStatus> {
    if (demoMode) return { status: 'stopped', exitstatus: 'OK' }
    const node = upid.split(':')[1]
    if (!node || !/^[A-Za-z0-9._-]+$/.test(node)) throw new ApiError(0, 'INVALID_TASK', 'Ungültige Task-ID des Backends.')
    return request<TaskStatus>(`/proxmox/nodes/${encodeURIComponent(node)}/tasks/${encodeURIComponent(upid)}/status`)
  },
  async console(vmid: number): Promise<ConsoleTicket> {
    return request<ConsoleTicket>(`/proxmox/vms/${vmid}/console`, { method: 'POST' })
  },
}

export function websocketUrl(path: string): string {
  if (!path.startsWith('/api/proxmox/vms/') || path.startsWith('//')) throw new ApiError(0, 'INVALID_URL', 'Ungültige Konsolen-Adresse.')
  return `${location.protocol === 'https:' ? 'wss:' : 'ws:'}//${location.host}${path}`
}
