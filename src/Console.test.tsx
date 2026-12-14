// @vitest-environment jsdom
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { cleanup, render, screen, waitFor } from '@testing-library/react'

const mocked = vi.hoisted(() => ({ console: vi.fn(), disconnect: vi.fn(), constructor: vi.fn() }))
vi.mock('./api', async importOriginal => {
  const real = await importOriginal<typeof import('./api')>()
  return { ...real, demoMode: false, api: { ...real.api, console: mocked.console } }
})
vi.mock('@novnc/novnc', () => ({ default: class {
  scaleViewport = false
  resizeSession = false
  constructor(...args: unknown[]) { mocked.constructor(...args) }
  addEventListener() {}
  disconnect() { mocked.disconnect() }
} }))

import { StrictMode } from 'react'
import Console from './Console'

beforeEach(() => { vi.clearAllMocks() })
afterEach(cleanup)

it('verwendet das kurzlebige Ticket für noVNC und trennt beim Schließen', async () => {
  mocked.console.mockResolvedValue({ node: 'pve1', vmid: 104, port: 5901, ticket: 'ticket', password: 'vnc-pass', wsUrl: '/api/proxmox/vms/104/console/ws?node=pve1&port=5901&ticket=PVEVNC%3A%2B%2F%25%3D' })
  const { unmount } = render(<StrictMode><Console vm={{ vmid: 104, node: 'pve1', name: 'Test-VM', status: 'running' }} onClose={() => {}} onUnauthorized={() => {}} /></StrictMode>)
  await waitFor(() => expect(mocked.constructor).toHaveBeenCalledOnce())
  expect(mocked.console).toHaveBeenCalledOnce()
  expect(mocked.console).toHaveBeenCalledWith(104)
  expect(mocked.constructor.mock.calls[0][1]).toBe('ws://localhost:3000/api/proxmox/vms/104/console/ws?node=pve1&port=5901&ticket=PVEVNC%3A%2B%2F%25%3D')
  expect(mocked.constructor.mock.calls[0][2]).toEqual({ credentials: { password: 'vnc-pass' } })
  unmount()
  expect(mocked.disconnect).toHaveBeenCalledOnce()
  expect(screen.queryByText('Test-VM')).toBeNull()
})


it('öffnet nach Verlassen der Konsole keinen Socket für ein verspätetes Ticket', async () => {
  let resolve!: (value: { wsUrl: string; password: string }) => void
  mocked.console.mockReturnValue(new Promise(done => { resolve = done }))
  const view = render(<Console vm={{ vmid: 802, node: 'zeus', status: 'running' }} onClose={() => {}} onUnauthorized={() => {}} />)
  await waitFor(() => expect(mocked.console).toHaveBeenCalledOnce())
  view.unmount()
  resolve({ wsUrl: '/api/proxmox/vms/802/console/ws', password: 'test' })
  await Promise.resolve()
  expect(mocked.constructor).not.toHaveBeenCalled()
})
