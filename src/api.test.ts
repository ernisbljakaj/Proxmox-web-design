// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'

afterEach(() => { vi.unstubAllGlobals(); vi.unstubAllEnvs(); vi.resetModules() })

describe('API-Client', () => {
  it('sendet Login über die Cookie-Session und liest die Datenhülle', async () => {
    vi.stubEnv('VITE_DEMO_MODE', 'false')
    const fetch = vi.fn().mockResolvedValue({ ok: true, status: 200, json: async () => ({ success: true, data: { id: 1, username: 'alice', role: 'user', expiresAt: null } }) })
    vi.stubGlobal('fetch', fetch)
    const { api } = await import('./api')
    expect((await api.login('alice', 'test-pass')).username).toBe('alice')
    expect(fetch).toHaveBeenCalledWith('/api/auth/login', expect.objectContaining({ credentials: 'include', method: 'POST', body: JSON.stringify({ username: 'alice', password: 'test-pass' }) }))
  })

  it('verwendet bei einem Backend-Fehler keine Demo-VMs', async () => {
    vi.stubEnv('VITE_DEMO_MODE', 'false')
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new Error('network down')))
    const { api } = await import('./api')
    await expect(api.vms()).rejects.toMatchObject({ status: 0, code: 'NETWORK_ERROR' })
  })

  it('aktiviert Demo-Daten nur ausdrücklich und ohne Netzwerkzugriff', async () => {
    vi.stubEnv('VITE_DEMO_MODE', 'true')
    const fetch = vi.fn()
    vi.stubGlobal('fetch', fetch)
    const { api, demoMode } = await import('./api')
    expect(demoMode).toBe(true)
    await api.login('demo', 'test-pass')
    expect((await api.vms()).length).toBe(3)
    expect(fetch).not.toHaveBeenCalled()
  })

  it.each(['start', 'shutdown', 'reboot'] as const)('ruft %s und den zugehörigen Task-Status auf', async action => {
    vi.stubEnv('VITE_DEMO_MODE', 'false')
    const upid = 'UPID:pve1:00000001:00000002:00000003:qmstart:104:user@pve!token:'
    const fetch = vi.fn().mockResolvedValueOnce({ ok: true, status: 202, json: async () => ({ success: true, data: { vmid: 104, action, upid } }) })
      .mockResolvedValueOnce({ ok: true, status: 200, json: async () => ({ success: true, data: { status: 'stopped', exitstatus: 'OK' } }) })
    vi.stubGlobal('fetch', fetch)
    const { api } = await import('./api')
    expect((await api.vmAction(104, action)).upid).toBe(upid)
    expect((await api.taskStatus(upid)).exitstatus).toBe('OK')
    expect(fetch.mock.calls[0][0]).toBe(`/api/proxmox/vms/104/${action}`)
    expect(fetch.mock.calls[1][0]).toBe(`/api/proxmox/nodes/pve1/tasks/${encodeURIComponent(upid)}/status`)
  })

  it('aktualisiert im Demo-Modus den VM-Status ohne Netzwerk', async () => {
    vi.stubEnv('VITE_DEMO_MODE', 'true')
    const fetch = vi.fn()
    vi.stubGlobal('fetch', fetch)
    const { api } = await import('./api')
    const task = await api.vmAction(121, 'start')
    expect((await api.taskStatus(task.upid)).exitstatus).toBe('OK')
    expect((await api.vms()).find(vm => vm.vmid === 121)?.status).toBe('running')
    expect(fetch).not.toHaveBeenCalled()
  })
})
