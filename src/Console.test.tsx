// @vitest-environment jsdom
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'

import type RFB from '@novnc/novnc'

const clients: RFB[] = []
const mocked = vi.hoisted(() => ({ console: vi.fn(), disconnect: vi.fn(), constructor: vi.fn() }))
vi.mock('./api', async importOriginal => {
  const real = await importOriginal<typeof import('./api')>()
  return { ...real, demoMode: false, api: { ...real.api, console: mocked.console } }
})
vi.mock('@novnc/novnc', () => ({ default: class extends EventTarget {
  scaleViewport = false
  resizeSession = false
  viewOnly = false
  qualityLevel = 6
  compressionLevel = 2
  focus = vi.fn()
  sendKey = vi.fn()
  sendCtrlAltDel = vi.fn()
  clipboardPasteFrom = vi.fn()
  constructor(...args: unknown[]) { super(); clients.push(this); mocked.constructor(...args) }
  disconnect() { mocked.disconnect() }
} }))

import { StrictMode } from 'react'
import Console from './Console'

beforeEach(() => { vi.clearAllMocks(); clients.length = 0 })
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

const button = (name: string) => screen.getByRole('button', { name })
const click = (name: string) => fireEvent.click(button(name))
function emit(client: RFB, event: string, detail = {}) {
  act(() => { client.dispatchEvent(new CustomEvent(event, { detail })) })
}
async function connected() {
  mocked.console.mockResolvedValue({ password: 'first', wsUrl: '/api/proxmox/vms/802/console/ws?ticket=first' })
  render(<Console vm={{ vmid: 802, node: 'zeus', status: 'running' }} onClose={() => {}} onUnauthorized={() => {}} />)
  await waitFor(() => expect(clients.length).toBe(1))
  emit(clients[0], 'connect')
  return clients[0]
}

it('steuert Darstellung und Encoding auf derselben Verbindung', async () => {
  const client = await connected()
  click('Anzeige')
  const mode = screen.getByLabelText('Darstellung')
  fireEvent.change(mode, { target: { value: 'native' } })
  expect(client.scaleViewport).toBe(false)
  expect(client.resizeSession).toBe(false)
  fireEvent.change(mode, { target: { value: 'remote' } })
  expect(client.resizeSession).toBe(true)
  click('Nur ansehen')
  expect(client.viewOnly).toBe(true)
  expect(client.resizeSession).toBe(false)
  click('Nur ansehen')
  expect(client.resizeSession).toBe(true)
  fireEvent.change(mode, { target: { value: 'fit' } })
  expect(client.scaleViewport).toBe(true)
  expect(client.resizeSession).toBe(false)
  fireEvent.change(screen.getByLabelText('Bildqualität'), { target: { value: '9' } })
  fireEvent.change(screen.getByLabelText('Kompression'), { target: { value: '4' } })
  expect([client.qualityLevel, client.compressionLevel]).toEqual([9, 4])
  expect(mocked.console).toHaveBeenCalledOnce()
})

it('sendet Sondertasten und löst gehaltene Tasten beim Ausblenden', async () => {
  const client = await connected()
  click('Tasten')
  for (const key of ['Ctrl', 'Alt', 'Shift', 'Windows', 'Tab', 'Esc']) click(key)
  expect(vi.mocked(client.sendKey).mock.calls).toEqual([
    [0xffe3, 'ControlLeft', true], [0xffe9, 'AltLeft', true], [0xffe1, 'ShiftLeft', true],
    [0xffeb, 'MetaLeft', true], [0xff09, 'Tab'], [0xff1b, 'Escape'],
  ])
  click('Werkzeuge ausblenden')
  expect(screen.queryByRole('button', { name: 'Tasten' })).toBeNull()
  expect(client.sendKey).toHaveBeenCalledWith(0xffe3, 'ControlLeft', false)
  click('Werkzeuge einblenden')
  click('Ctrl+Alt+Del')
  expect(client.sendCtrlAltDel).toHaveBeenCalledOnce()
})

it('überträgt Clipboard-Text in beide Richtungen und sperrt Eingaben im Ansichtsmodus', async () => {
  const client = await connected()
  emit(client, 'clipboard', { text: 'aus der VM' })
  click('Zwischenablage')
  expect((screen.getByLabelText('Von der VM empfangen') as HTMLTextAreaElement).value).toBe('aus der VM')
  fireEvent.change(screen.getByLabelText('Text an die VM'), { target: { value: 'an die VM' } })
  click('Text senden')
  expect(client.clipboardPasteFrom).toHaveBeenCalledWith('an die VM')
  click('Nur ansehen')
  expect(button('Tasten')).toHaveProperty('disabled', true)
  expect(button('Zwischenablage')).toHaveProperty('disabled', true)
})

it('wartet beim Reconnect auf Disconnect, holt ein neues Ticket und trennt auf Wunsch endgültig', async () => {
  const client = await connected()
  mocked.console.mockResolvedValue({ password: 'second', wsUrl: '/api/proxmox/vms/802/console/ws?ticket=second' })
  click('Neu verbinden')
  expect(mocked.disconnect).toHaveBeenCalledOnce()
  expect(mocked.console).toHaveBeenCalledOnce()
  emit(client, 'disconnect', { clean: true })
  await waitFor(() => expect(clients.length).toBe(2))
  expect(mocked.constructor.mock.calls[1][1]).toMatch(/ticket=second$/)
  emit(clients[1], 'connect')
  click('Trennen')
  emit(clients[1], 'disconnect', { clean: true })
  expect(screen.getByRole('status').textContent).toBe('Getrennt')
  expect(mocked.console).toHaveBeenCalledTimes(2)
})

it('kennzeichnet fehlendes Vollbild und verarbeitet Browser-Vollbildwechsel', async () => {
  await connected()
  expect(button('Vollbild nicht verfügbar')).toHaveProperty('disabled', true)
  const stage = document.querySelector('.console-stage')!
  const enter = vi.fn(), exit = vi.fn()
  Object.defineProperty(stage, 'requestFullscreen', { configurable: true, value: enter })
  Object.defineProperty(document, 'fullscreenEnabled', { configurable: true, value: true })
  Object.defineProperty(document, 'exitFullscreen', { configurable: true, value: exit })
  try {
    click('Anzeige')
    click('Vollbild')
    expect(enter).toHaveBeenCalledOnce()
    Object.defineProperty(document, 'fullscreenElement', { configurable: true, value: stage })
    fireEvent(document, new Event('fullscreenchange'))
    click('Vollbild beenden')
    expect(exit).toHaveBeenCalledOnce()
  } finally {
    for (const key of ['fullscreenEnabled', 'exitFullscreen', 'fullscreenElement']) Reflect.deleteProperty(document, key)
  }
})
