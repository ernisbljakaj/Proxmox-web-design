// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import type { User, Vm } from './api'

const mocked = vi.hoisted(() => ({
  me: vi.fn(), login: vi.fn(), logout: vi.fn(), vms: vi.fn(), vmAction: vi.fn(), taskStatus: vi.fn(),
}))
vi.mock('./api', async importOriginal => {
  const real = await importOriginal<typeof import('./api')>()
  return { ...real, demoMode: false, api: { ...real.api, ...mocked } }
})
vi.mock('./Console', () => ({ default: () => <div>Mock-Konsole</div> }))

import { StrictMode } from 'react'
import App from './App'
import { ApiError } from './api'

const user: User = { id: 7, username: 'test.user', role: 'user', expiresAt: null }
const vms: Vm[] = [{ vmid: 104, node: 'pve1', name: 'Test-VM', status: 'running' }]

beforeEach(() => { vi.clearAllMocks(); mocked.vms.mockResolvedValue(vms); mocked.logout.mockResolvedValue(undefined); mocked.vmAction.mockResolvedValue({ vmid: 104, action: 'shutdown', upid: 'UPID:pve1:test' }); mocked.taskStatus.mockResolvedValue({ status: 'stopped', exitstatus: 'OK' }) })
afterEach(cleanup)

describe('gemeinsame Anwendung', () => {
  it('zeigt nach erfolgreicher Session-Prüfung die VMs des Backends', async () => {
    mocked.me.mockResolvedValue(user)
    render(<StrictMode><App /></StrictMode>)
    expect(await screen.findByText('Test-VM')).toBeTruthy()
    expect(mocked.me).toHaveBeenCalledOnce()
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

  it.each([
    ['start', 'Starten', 'stopped', 'running'],
    ['shutdown', 'Herunterfahren', 'running', 'stopped'],
    ['reboot', 'Neustarten', 'running', 'running'],
  ])('bestätigt %s und aktualisiert danach die VM-Liste', async (action, label, before, after) => {
    mocked.me.mockResolvedValue(user)
    mocked.vms.mockResolvedValueOnce([{ ...vms[0], status: before }]).mockResolvedValue([{ ...vms[0], status: after }])
    mocked.vmAction.mockResolvedValue({ vmid: 104, action, upid: 'UPID:pve1:test' })
    render(<App />)
    expect(await screen.findByText('Test-VM')).toBeTruthy()
    fireEvent.click(screen.getByRole('button', { name: label }))
    expect(mocked.vmAction).not.toHaveBeenCalled()
    fireEvent.click(screen.getByRole('button', { name: 'Bestätigen' }))
    await waitFor(() => expect(mocked.vmAction).toHaveBeenCalledWith(104, action))
    await screen.findByText(`${label} abgeschlossen: Test-VM.`)
    expect(screen.getByRole('button', { name: after === 'stopped' ? 'Starten' : 'Herunterfahren' })).toBeTruthy()
    expect(mocked.vms).toHaveBeenCalledTimes(2)
    expect(mocked.taskStatus).toHaveBeenCalledWith('UPID:pve1:test')
  })

  it('zeigt eine serverseitige Ablehnung der VM-Aktion an', async () => {
    mocked.me.mockResolvedValue(user)
    mocked.vmAction.mockRejectedValue(new ApiError(403, 'FORBIDDEN', 'Keine Berechtigung'))
    render(<App />)
    expect(await screen.findByText('Test-VM')).toBeTruthy()
    fireEvent.click(screen.getByRole('button', { name: 'Herunterfahren' }))
    fireEvent.click(screen.getByRole('button', { name: 'Bestätigen' }))
    expect(await screen.findByRole('alert')).toHaveProperty('textContent', expect.stringContaining('Keine Berechtigung'))
    expect(mocked.taskStatus).not.toHaveBeenCalled()
  })
})

it('meldet den Benutzer ab und entfernt die VM-Liste', async () => {
  mocked.me.mockResolvedValue(user)
  render(<App />)
  await screen.findByText('Test-VM')
  fireEvent.click(screen.getByRole('button', { name: 'Abmelden' }))
  await screen.findByRole('button', { name: 'Anmelden' })
  expect(mocked.logout).toHaveBeenCalledOnce()
  expect(screen.queryByText('Test-VM')).toBeNull()
})


it('wartet bei langsamer VM-Liste und übernimmt beim Polling den neuen Status', async () => {
  mocked.me.mockResolvedValue(user)
  let resolve!: (value: Vm[]) => void
  mocked.vms.mockReturnValueOnce(new Promise(done => { resolve = done }))
  vi.useFakeTimers()
  try {
    render(<App />)
    await act(async () => { await vi.advanceTimersByTimeAsync(0) })
    await act(async () => { await vi.advanceTimersByTimeAsync(30000) })
    expect(mocked.vms).toHaveBeenCalledOnce()
    await act(async () => { resolve(vms) })
    mocked.vms.mockResolvedValue([{ ...vms[0], status: 'stopped' }])
    await act(async () => { await vi.advanceTimersByTimeAsync(15000) })
    expect(screen.getByRole('button', { name: 'Starten' })).toBeTruthy()
  } finally { vi.useRealTimers() }
})
