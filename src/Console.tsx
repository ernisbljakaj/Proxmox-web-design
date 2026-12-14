import { useEffect, useRef, useState } from 'react'
import type RFB from '@novnc/novnc'
import { ArrowLeft, ChevronDown, ChevronUp, Monitor, X } from 'lucide-react'
import { api, demoMode, websocketUrl, type Vm } from './api'
import ConsoleToolbar from './ConsoleToolbar'

type Props = { vm: Vm; onClose: () => void; onUnauthorized: () => void }
const labels = {
  connecting: 'Verbindung wird aufgebaut …', connected: 'Verbunden', closing: 'Verbindung wird getrennt …',
  offline: 'Getrennt', error: 'Verbindungsfehler',
}
type Status = keyof typeof labels

export default function Console({ vm, onClose, onUnauthorized }: Props) {
  const screen = useRef<HTMLDivElement>(null)
  const stage = useRef<HTMLDivElement>(null)
  const session = useRef<RFB | null>(null)
  const reconnectAfterClose = useRef(false)
  const [attempt, setAttempt] = useState<number | null>(0)
  const [status, setStatus] = useState<Status>('connecting')
  const [error, setError] = useState('')
  const [visible, setVisible] = useState(true)
  const [viewOnly, setViewOnly] = useState(false)
  const initialViewOnly = useRef(viewOnly)
  const [clipboard, setClipboard] = useState('')

  useEffect(() => {
    if (demoMode || attempt === null) return
    let disposed = false
    let client: RFB | undefined
    async function connect() {
      try {
        const { default: Client } = await import('@novnc/novnc')
        if (disposed) return
        const ticket = await api.console(vm.vmid)
        if (disposed || !screen.current) return
        client = new Client(screen.current, websocketUrl(ticket.wsUrl), { credentials: { password: ticket.password } })
        session.current = client
        client.viewOnly = initialViewOnly.current
        client.scaleViewport = true
        client.addEventListener('connect', () => { if (!disposed) setStatus('connected') })
        client.addEventListener('clipboard', event => {
          if (!disposed) setClipboard((event as CustomEvent<{ text: string }>).detail.text)
        })
        client.addEventListener('securityfailure', () => {
          if (!disposed) setError('VNC-Authentifizierung fehlgeschlagen.')
        })
        client.addEventListener('disconnect', event => {
          if (disposed) return
          session.current = null
          setClipboard('')
          if (reconnectAfterClose.current) {
            reconnectAfterClose.current = false
            setStatus('connecting')
            setAttempt(attempt => (attempt ?? 0) + 1)
          } else {
            const clean = (event as CustomEvent<{ clean: boolean }>).detail.clean
            setStatus(clean ? 'offline' : 'error')
            if (!clean) setError(previous => previous || 'Die Verbindung zur VM wurde unterbrochen.')
          }
        })
      } catch (cause) {
        if (disposed) return
        if (cause instanceof Error && 'status' in cause && cause.status === 401) { onUnauthorized(); return }
        setStatus('error')
        setError(cause instanceof Error ? cause.message : 'Konsole konnte nicht geöffnet werden.')
      }
    }
    void connect()
    return () => {
      disposed = true
      if (client && session.current === client) { session.current = null; client.disconnect() }
    }
  }, [vm.vmid, onUnauthorized, attempt])

  function changeConnection(reconnect: boolean) {
    setError('')
    if (session.current) {
      reconnectAfterClose.current = reconnect
      setStatus('closing')
      session.current.disconnect()
    } else {
      setStatus(reconnect ? 'connecting' : 'offline')
      setAttempt(value => reconnect ? (value ?? 0) + 1 : null)
    }
  }

  return <main className="console">
    <button className="back" onClick={onClose}><ArrowLeft size={17} /> Zurück zur Übersicht</button>
    <div className="console-heading"><div><span className="eyebrow">{demoMode ? 'KONSOLENVORSCHAU · DEMO-MODUS' : 'REMOTE-KONSOLE'}</span><h1>{vm.name || `VM ${vm.vmid}`}</h1></div><button className="icon-btn" onClick={onClose} aria-label="Konsole schließen"><X size={18} /></button></div>
    <div className="console-stage" ref={stage}>
      {!demoMode && <div className="console-bar">
        <div className="console-bar-head">
          <span className={'console-status ' + status} role="status"><i />{labels[status]}</span>
          <button aria-expanded={visible} aria-controls="console-tools" onClick={() => setVisible(!visible)}>
            {visible ? <ChevronUp /> : <ChevronDown />}Werkzeuge {visible ? 'ausblenden' : 'einblenden'}
          </button>
        </div>
        <ConsoleToolbar visible={visible} stage={stage} client={status === 'connected' ? session.current : null}
          connecting={status === 'connecting'} closing={status === 'closing'} changeConnection={changeConnection}
          received={clipboard} viewOnly={viewOnly} setViewOnly={value => {
            initialViewOnly.current = value
            if (session.current) session.current.viewOnly = value
            setViewOnly(value)
          }} />
      </div>}
      <div className="console-screen">
        <div ref={screen} className="vnc-screen" aria-label="VNC-Konsole" />
        {demoMode ? <div className="console-overlay"><Monitor size={40} /><h2>Simulierte Remote-Konsole</h2><p>Dies ist eine Demo. Eine Verbindung zur virtuellen Maschine besteht nicht.</p></div> : status !== 'connected' && <div className="console-overlay"><Monitor size={40} /><h2>{labels[status]}</h2>{error && <p role="alert">{error}</p>}</div>}
      </div>
    </div>
  </main>
}
