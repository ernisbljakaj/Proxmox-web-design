import { useCallback, useEffect, useRef, useState, type RefObject } from 'react'
import { Clipboard, Eye, Keyboard, Maximize, Minimize, RotateCw, SlidersHorizontal, Unplug } from 'lucide-react'
import type RFB from '@novnc/novnc'

type Props = {
  visible: boolean
  stage: RefObject<HTMLDivElement | null>
  client: RFB | null
  connecting: boolean
  closing: boolean
  changeConnection: (reconnect: boolean) => void
  received: string
  viewOnly: boolean
  setViewOnly: (value: boolean) => void
}

const modifiers = [
  { label: 'Ctrl', symbol: 0xffe3, code: 'ControlLeft' },
  { label: 'Alt', symbol: 0xffe9, code: 'AltLeft' },
  { label: 'Shift', symbol: 0xffe1, code: 'ShiftLeft' },
  { label: 'Windows', symbol: 0xffeb, code: 'MetaLeft' },
]
type Panel = 'keys' | 'clipboard' | 'display'

export default function ConsoleToolbar({ visible, stage, client, connecting, closing, changeConnection, received, viewOnly, setViewOnly }: Props) {
  const [panel, setPanel] = useState<Panel | null>(null)
  const [full, setFull] = useState(false)
  const [fullscreenError, setFullscreenError] = useState('')
  const [mode, setMode] = useState('fit')
  const [quality, setQuality] = useState(6)
  const [compression, setCompression] = useState(2)
  const [draft, setDraft] = useState('')
  const held = useRef(new Set<string>())
  const [pressed, setPressed] = useState<string[]>([])
  const writable = !!client && !viewOnly
  const fullscreenAvailable = !!document.fullscreenEnabled && !!stage.current?.requestFullscreen

  useEffect(() => {
    if (!client) return
    client.scaleViewport = mode === 'fit'
    client.resizeSession = mode === 'remote' && !viewOnly
  }, [client, mode, viewOnly])
  useEffect(() => { if (client) client.qualityLevel = quality }, [client, quality])
  useEffect(() => { if (client) client.compressionLevel = compression }, [client, compression])

  const release = useCallback(() => {
    for (const key of modifiers) {
      if (held.current.has(key.code)) client?.sendKey(key.symbol, key.code, false)
    }
    held.current.clear()
    setPressed([])
  }, [client])

  useEffect(() => {
    window.addEventListener('blur', release)
    return () => { window.removeEventListener('blur', release); release() }
  }, [release])
  useEffect(() => { if (!visible || panel !== 'keys') release() }, [visible, panel, release])
  useEffect(() => {
    const changed = () => setFull(!!stage.current && document.fullscreenElement === stage.current)
    document.addEventListener('fullscreenchange', changed)
    return () => document.removeEventListener('fullscreenchange', changed)
  }, [stage])

  async function fullscreen() {
    setFullscreenError('')
    try {
      if (full) await document.exitFullscreen()
      else await stage.current?.requestFullscreen()
    } catch { setFullscreenError('Der Browser hat den Vollbildwechsel abgelehnt.') }
  }

  function toggleModifier(key: typeof modifiers[number]) {
    if (!writable) return
    const down = !held.current.has(key.code)
    client.sendKey(key.symbol, key.code, down)
    if (down) held.current.add(key.code)
    else held.current.delete(key.code)
    setPressed([...held.current])
    client.focus()
  }
  function switchPanel(value: Panel) { setPanel(panel === value ? null : value) }

  return <div id="console-tools" hidden={!visible}>
    <div className="console-tools">
      <button onClick={() => void fullscreen()} disabled={!fullscreenAvailable}>
        {full ? <Minimize /> : <Maximize />}{!fullscreenAvailable ? 'Vollbild nicht verfügbar' : full ? 'Vollbild beenden' : 'Vollbild'}
      </button>
      <button aria-expanded={panel === 'display'} onClick={() => switchPanel('display')}><SlidersHorizontal />Anzeige</button>
      <button disabled={!writable} aria-expanded={panel === 'keys'} onClick={() => switchPanel('keys')}><Keyboard />Tasten</button>
      <button disabled={!writable} aria-expanded={panel === 'clipboard'} onClick={() => switchPanel('clipboard')}><Clipboard />Zwischenablage</button>
      <button disabled={!client} aria-pressed={viewOnly} onClick={() => { release(); setViewOnly(!viewOnly) }}><Eye />Nur ansehen</button>
      <div className="console-session-tools">
        <button disabled={connecting || closing} onClick={() => { release(); changeConnection(true) }}><RotateCw />Neu verbinden</button>
        <button disabled={closing || (!client && !connecting)} onClick={() => { release(); changeConnection(false) }}><Unplug />Trennen</button>
      </div>
    </div>
    {fullscreenError && <p role="alert">{fullscreenError}</p>}
    {panel === 'display' && <div className="console-panel">
      <div className="console-settings">
        <label>Darstellung<select value={mode} onChange={e => setMode(e.target.value)}>
          <option value="fit">Ans Fenster anpassen</option>
          <option value="native">Originalauflösung (1:1)</option>
          <option value="remote" disabled={viewOnly}>Remote-Auflösung anfordern</option>
        </select></label>
        <label>Bildqualität · {quality}<input aria-label="Bildqualität" type="range" min="0" max="9" value={quality} onChange={e => setQuality(Number(e.target.value))} /></label>
        <label>Kompression · {compression}<input aria-label="Kompression" type="range" min="0" max="9" value={compression} onChange={e => setCompression(Number(e.target.value))} /></label>
      </div>
      <p>{mode === 'remote' && (viewOnly ? 'Remote Resize ist im Ansichtsmodus pausiert. ' : 'Remote Resize benötigt ExtendedDesktopSize auf der Gegenstelle. ')}Bildqualität und Kompression wirken bei unterstützten Encodings.</p>
    </div>}
    {panel === 'keys' && writable && <div className="console-panel">
      <div className="console-keys">
        {modifiers.map(key => <button key={key.code} aria-pressed={pressed.includes(key.code)} onClick={() => toggleModifier(key)}>{key.label}</button>)}
        <button onClick={() => { client.sendKey(0xff09, 'Tab'); client.focus() }}>Tab</button>
        <button onClick={() => { client.sendKey(0xff1b, 'Escape'); client.focus() }}>Esc</button>
        <button onClick={() => { release(); client.sendCtrlAltDel(); client.focus() }}>Ctrl+Alt+Del</button>
      </div>
      <p>Ctrl, Alt, Shift und Windows bleiben bis zum zweiten Klick gedrückt.</p>
    </div>}
    {panel === 'clipboard' && writable && <div className="console-panel console-clipboard">
      <label>Text an die VM<textarea rows={2} value={draft} onChange={e => setDraft(e.target.value)} /></label>
      <button disabled={!draft} onClick={() => client.clipboardPasteFrom(draft)}>Text senden</button>
      <label>Von der VM empfangen<textarea readOnly rows={2} value={received} onFocus={e => e.target.select()} /></label>
      <p>Text hier einfügen oder zum Kopieren markieren. Die VM muss die VNC-Zwischenablage unterstützen.</p>
    </div>}
  </div>
}
