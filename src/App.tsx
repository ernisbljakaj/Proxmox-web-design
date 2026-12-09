import { useCallback, useEffect, useState } from "react";
import {
  ArrowUpRight,
  Cloud,
  Computer,
  LayoutGrid,
  LogOut,
  Moon,
  Search,
  Sun,
} from "lucide-react";
import { api, ApiError, demoMode, type User, type Vm } from './api'
import Login from './Login'
import Console from './Console'

export default function App() {
  const [light, setLight] = useState(false);
  const [query, setQuery] = useState("");
  const [status, setStatus] = useState("all");
  const [selected, setSelected] = useState<Vm | null>(null);
  const [user, setUser] = useState<User | null>(null);
  const [checking, setChecking] = useState(true);
  const [machines, setMachines] = useState<Vm[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  const unauthorized = useCallback(() => { setUser(null); setSelected(null); setMachines([]); setError('') }, [])

  useEffect(() => {
    let active = true
    api.me().then(value => { if (active) setUser(value) })
      .catch(cause => { if (active && !(cause instanceof ApiError && cause.status === 401)) setError(cause instanceof Error ? cause.message : 'Sitzung konnte nicht geprüft werden.') })
      .finally(() => { if (active) setChecking(false) })
    return () => { active = false }
  }, [])

  const loadVms = useCallback(async () => {
    setLoading(true); setError('')
    try { setMachines(await api.vms()) }
    catch (cause) {
      if (cause instanceof ApiError && cause.status === 401) { unauthorized(); return }
      setMachines([])
      setError(cause instanceof Error ? cause.message : 'VMs konnten nicht geladen werden.')
    } finally { setLoading(false) }
  }, [unauthorized])

  useEffect(() => { if (user) void loadVms() }, [user, loadVms])

  async function login(username: string, password: string) {
    const loggedIn = await api.login(username, password)
    setError(''); setUser(loggedIn)
  }

  async function logout() {
    try { await api.logout(); unauthorized() }
    catch (cause) {
      if (cause instanceof ApiError && cause.status === 401) { unauthorized(); return }
      setError(cause instanceof Error ? cause.message : 'Abmeldung fehlgeschlagen.')
    }
  }

  const filtered = machines.filter(
    (vm) =>
      `${vm.name || ''} ${vm.vmid} ${vm.node}`
        .toLowerCase()
        .includes(query.toLowerCase()) &&
      (status === "all" || (status === "running") === (vm.status === 'running')),
  );
  if (checking) return <div className="session-loading" role="status">Sitzung wird geprüft …</div>
  if (!user) return <><Login onLogin={login} demo={demoMode} />{error && <p className="startup-error" role="alert">{error}</p>}</>

  return (
    <div className={light ? "app light" : "app"}>
      <header>
        <div className="logo">
          <span>
            <Cloud size={20} />
          </span>
          VirtuDesk
        </div>
        <div className="header-right">
          {demoMode && <span className="demo">DEMO-MODUS</span>}
          <button
            className="icon-btn"
            onClick={() => setLight(!light)}
            aria-label={
              light ? "Dark Mode aktivieren" : "Light Mode aktivieren"
            }
          >
            {light ? <Moon size={18} /> : <Sun size={18} />}
          </button>
          <div className="divider" />
          <div className="avatar">{user.username.slice(0, 2).toUpperCase()}</div>
          <div className="profile">
            <strong>{user.username}</strong>
            <small>{demoMode ? 'Demo-Benutzerin' : 'VirtuDesk-Benutzer'}</small>
          </div>
          <button className="icon-btn" onClick={() => void logout()} aria-label="Abmelden"><LogOut size={18} /></button>
        </div>
      </header>
      {selected ? <Console vm={selected} onClose={() => setSelected(null)} onUnauthorized={unauthorized} /> : (
        <main>
          <div className="intro">
            <span className="eyebrow">
              <span className="dot" /> DEIN ARBEITSPLATZ
            </span>
            <h1>Meine virtuellen Maschinen</h1>
            <p>Wähle eine virtuelle Maschine aus, um dich zu verbinden.</p>
          </div>
          {error && <div className="api-error" role="alert">{error} <button onClick={() => void loadVms()}>Erneut versuchen</button></div>}
          <div className="toolbar">
            <div className="section-title">
              <LayoutGrid size={17} />
              <strong>Alle Maschinen</strong>
              <span className="count">{machines.length}</span>
            </div>
            <div className="controls">
              <label className="search">
                <Search size={17} />
                <input
                  placeholder="Maschinen suchen …"
                  aria-label="Maschinen suchen"
                  value={query}
                  onChange={(e) => setQuery(e.target.value)}
                />
              </label>
              <select
                aria-label="Status filtern"
                value={status}
                onChange={(e) => setStatus(e.target.value)}
              >
                <option value="all">Alle Status</option>
                <option value="running">Läuft</option>
                <option value="stopped">Ausgeschaltet</option>
              </select>
            </div>
          </div>
          {loading && <p role="status">Virtuelle Maschinen werden geladen …</p>}
          <div className="grid">
            {filtered.map((vm) => (
              <article className="card" key={vm.vmid}>
                <div className="card-top">
                  <div className="os-icon">
                    <Computer size={22} />
                  </div>
                  <span className={vm.status === 'running' ? "status running" : "status"}>
                    <i />
                    {vm.status === 'running' ? "Läuft" : vm.status === 'stopped' ? "Ausgeschaltet" : vm.status}
                  </span>
                </div>
                <h2>{vm.name || `VM ${vm.vmid}`}</h2>
                <p>{vm.node}</p>
                <div className="card-details">
                  <span>VM-ID</span>
                  <strong>{vm.vmid}</strong>
                </div>
                <button
                  className="open"
                  disabled={vm.status !== 'running'}
                  onClick={() => setSelected(vm)}
                >
                  {vm.status === 'running' ? (
                    <>
                      VM öffnen <ArrowUpRight size={16} />
                    </>
                  ) : (
                    "Nicht verfügbar"
                  )}
                </button>
              </article>
            ))}
          </div>
          {!loading && !error && filtered.length === 0 && (
            <div className="empty">
              <Search size={26} />
              <h2>Keine Maschinen gefunden</h2>
              <p>Versuche einen anderen Suchbegriff oder Status.</p>
              <button
                onClick={() => {
                  setQuery("");
                  setStatus("all");
                }}
              >
                Filter zurücksetzen
              </button>
            </div>
          )}
          {demoMode && <div className="footnote"><span className="dot" /> Demo-Daten · Es wird keine Verbindung zu Proxmox hergestellt.</div>}
        </main>
      )}
    </div>
  );
}
