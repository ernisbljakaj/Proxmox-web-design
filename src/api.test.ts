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
})
