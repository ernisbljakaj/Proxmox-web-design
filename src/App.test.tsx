// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import type { User, Vm } from './api'

const mocked = vi.hoisted(() => ({
  me: vi.fn(), login: vi.fn(), logout: vi.fn(), vms: vi.fn(),
}))
vi.mock('./api', async importOriginal => {
  const real = await importOriginal<typeof import('./api')>()
  return { ...real, demoMode: false, api: { ...real.api, ...mocked } }
})
vi.mock('./Console', () => ({ default: () => <div>Mock-Konsole</div> }))

import App from './App'
import { ApiError } from './api'

const user: User = { id: 7, username: 'test.user', role: 'user', expiresAt: null }
const vms: Vm[] = [{ vmid: 104, node: 'pve1', name: 'Test-VM', status: 'running' }]

beforeEach(() => { vi.clearAllMocks(); mocked.vms.mockResolvedValue(vms); mocked.logout.mockResolvedValue(undefined) })
afterEach(cleanup)

describe('gemeinsame Anwendung', () => {
  it('zeigt nach erfolgreicher Session-Prüfung die VMs des Backends', async () => {
    mocked.me.mockResolvedValue(user)
    render(<App />)
    expect(await screen.findByText('Test-VM')).toBeTruthy()
    expect(mocked.vms).toHaveBeenCalledOnce()
    expect(screen.queryByText('DEMO-MODUS')).toBeNull()
    fireEvent.click(screen.getByRole('button', { name: /VM öffnen/ }))
    expect(screen.getByText('Mock-Konsole')).toBeTruthy()
  })

  it('zeigt bei fehlender Session das Login und meldet sich an', async () => {
    mocked.me.mockRejectedValue(new ApiError(401, 'UNAUTHENTICATED', 'Missing session'))
    mocked.login.mockResolvedValue(user)
    render(<App />)
    const username = await screen.findByPlaceholderText('z. B. vorname.nachname')
    fireEvent.change(username, { target: { value: 'test.user' } })
    fireEvent.change(screen.getByPlaceholderText('Dein Passwort'), { target: { value: 'nur-test' } })
    fireEvent.click(screen.getByRole('button', { name: 'Anmelden' }))
    await waitFor(() => expect(mocked.login).toHaveBeenCalledWith('test.user', 'nur-test'))
    expect(await screen.findByText('Test-VM')).toBeTruthy()
  })

  it('wechselt bei Backend-Fehler nicht automatisch in den Demo-Modus', async () => {
    mocked.me.mockRejectedValue(new ApiError(0, 'NETWORK_ERROR', 'Das Backend ist nicht erreichbar.'))
    render(<App />)
    expect(await screen.findByText('Das Backend ist nicht erreichbar.')).toBeTruthy()
    expect(screen.queryByText('Test-VM')).toBeNull()
    expect(mocked.vms).not.toHaveBeenCalled()
  })
})
