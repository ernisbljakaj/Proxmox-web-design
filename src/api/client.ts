import type { Session, User, VirtualMachine } from '../types'

const mode = import.meta.env.VITE_API_MODE ?? 'mock'
// Demo credentials and mock responses are deliberately unavailable in production builds.
const isDemoMode = mode === 'mock' && import.meta.env.DEV
const baseUrl = import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080/api'
const delay = (ms = 650) => new Promise(resolve => window.setTimeout(resolve, ms))
const demoUser: User = { id: 'usr_42', name: 'Lena Meier', username: 'lena.meier', role: 'Schülerin' }
const machines: VirtualMachine[] = [
  { id: '104', name: 'Windows 11 – Informatik', os: 'windows', status: 'running', node: 'pve-01' },
  { id: '116', name: 'Ubuntu Development', os: 'linux', status: 'running', node: 'pve-02' },
  { id: '121', name: 'Windows Server Lab', os: 'windows', status: 'stopped', node: 'pve-01' },
]
async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(`${baseUrl}${path}`, { headers: { 'Content-Type': 'application/json', ...init?.headers }, ...init })
  if (!response.ok) throw new Error('Die Anfrage konnte nicht verarbeitet werden.')
  return response.json() as Promise<T>
}
export const api = {
  isDemo: isDemoMode,
  async login(username: string, password: string, realm: string): Promise<Session> {
    if (!isDemoMode) return request<Session>('/auth/login', { method: 'POST', body: JSON.stringify({ username, password, realm }) })
    await delay(); if (!username.trim() || !password.trim()) throw new Error('Bitte gib deine Benutzer-ID und dein Passwort ein.')
    return { user: { ...demoUser, username }, accessToken: 'demo-session-token' }
  },
  async logout() { if (!isDemoMode) await request('/auth/logout', { method: 'POST' }); await delay(180) },
  async getMe(): Promise<User> { return isDemoMode ? demoUser : request<User>('/auth/me') },
  async getMachines(): Promise<VirtualMachine[]> { if (isDemoMode) { await delay(820); return machines }; return request<VirtualMachine[]>('/vms') },
  async createConsole(vmId: string): Promise<{ url: string }> { if (isDemoMode) { await delay(950); return { url: `demo://novnc/${vmId}` } }; return request(`/vms/${vmId}/console`, { method: 'POST' }) },
}
