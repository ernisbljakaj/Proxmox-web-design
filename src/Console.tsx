import { useEffect, useRef, useState } from 'react'
import type RFB from '@novnc/novnc'
import { ArrowLeft, Monitor, X } from 'lucide-react'
import { api, demoMode, websocketUrl, type Vm } from './api'

type Props = { vm: Vm; onClose: () => void; onUnauthorized: () => void }

export default function Console({ vm, onClose, onUnauthorized }: Props) {
  const screen = useRef<HTMLDivElement>(null)
  const [state, setState] = useState<'connecting' | 'connected' | 'error'>('connecting')
  const [error, setError] = useState('')

  useEffect(() => {
    if (demoMode) { setState('connected'); return }
    let disposed = false
    let rfb: RFB | undefined
    async function connect() {
      try {
        const { default: Client } = await import('@novnc/novnc')
        if (disposed) return
        const ticket = await api.console(vm.vmid)
        if (disposed || !screen.current) return
        rfb = new Client(screen.current, websocketUrl(ticket.wsUrl), { credentials: { password: ticket.password } })
        rfb.scaleViewport = true
        rfb.resizeSession = false
        rfb.addEventListener('connect', () => { if (!disposed) setState('connected') })
        rfb.addEventListener('disconnect', () => { if (!disposed) { setState('error'); setError(previous => previous || 'Konsolenverbindung getrennt.') } })
        rfb.addEventListener('securityfailure', () => { if (!disposed) { setState('error'); setError('VNC-Authentifizierung fehlgeschlagen.') } })
      } catch (cause) {
        if (disposed) return
        if (cause instanceof Error && 'status' in cause && cause.status === 401) { onUnauthorized(); return }
        setState('error')
        setError(cause instanceof Error ? cause.message : 'Konsole konnte nicht geöffnet werden.')
      }
    }
    void connect()
    return () => { disposed = true; rfb?.disconnect() }
  }, [vm.vmid, onUnauthorized])

  return <main className="console">
    <button className="back" onClick={onClose}><ArrowLeft size={17} /> Zurück zur Übersicht</button>
    <div className="console-heading"><div><span className="eyebrow">{demoMode ? 'KONSOLENVORSCHAU · DEMO-MODUS' : 'REMOTE-KONSOLE'}</span><h1>{vm.name || `VM ${vm.vmid}`}</h1></div><button className="icon-btn" onClick={onClose} aria-label="Konsole schließen"><X size={18} /></button></div>
    <div className="console-screen">
      <div ref={screen} className="vnc-screen" aria-label="VNC-Konsole" />
      {demoMode ? <div className="console-overlay"><Monitor size={40} /><h2>Simulierte Remote-Konsole</h2><p>Dies ist eine Demo. Eine Verbindung zur virtuellen Maschine besteht nicht.</p></div> : state !== 'connected' && <div className="console-overlay" role={state === 'error' ? 'alert' : 'status'}><Monitor size={40} /><h2>{state === 'error' ? 'Konsole nicht verfügbar' : 'Verbindung wird aufgebaut …'}</h2>{error && <p>{error}</p>}</div>}
    </div>
  </main>
}
