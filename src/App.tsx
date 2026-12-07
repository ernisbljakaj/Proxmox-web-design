import { useState } from "react";
import {
  ArrowLeft,
  ArrowUpRight,
  Cloud,
  Computer,
  LayoutGrid,
  Monitor,
  Moon,
  Search,
  Sun,
  X,
} from "lucide-react";

type Machine = {
  id: number;
  name: string;
  os: string;
  running: boolean;
  color: string;
};
const machines: Machine[] = [
  {
    id: 104,
    name: "Windows 11 – Informatik",
    os: "Windows 11",
    running: true,
    color: "blue",
  },
  {
    id: 116,
    name: "Ubuntu Development",
    os: "Ubuntu Linux",
    running: true,
    color: "orange",
  },
  {
    id: 121,
    name: "Windows Server Lab",
    os: "Windows Server",
    running: false,
    color: "blue",
  },
];

export default function App() {
  const [light, setLight] = useState(false);
  const [query, setQuery] = useState("");
  const [status, setStatus] = useState("all");
  const [selected, setSelected] = useState<Machine | null>(null);
  const filtered = machines.filter(
    (vm) =>
      `${vm.name} ${vm.id} ${vm.os}`
        .toLowerCase()
        .includes(query.toLowerCase()) &&
      (status === "all" || (status === "running") === vm.running),
  );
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
          <span className="demo">DEMO-MODUS</span>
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
          <div className="avatar">LM</div>
          <div className="profile">
            <strong>Lena Meier</strong>
            <small>Demo-Benutzerin</small>
          </div>
        </div>
      </header>
      {selected ? (
        <main className="console">
          <button className="back" onClick={() => setSelected(null)}>
            <ArrowLeft size={17} /> Zurück zur Übersicht
          </button>
          <div className="console-heading">
            <div>
              <span className="eyebrow">KONSOLENVORSCHAU</span>
              <h1>{selected.name}</h1>
            </div>
            <button
              className="icon-btn"
              onClick={() => setSelected(null)}
              aria-label="Konsole schließen"
            >
              <X size={18} />
            </button>
          </div>
          <div className="console-screen">
            <Monitor size={40} />
            <h2>Simulierte Remote-Konsole</h2>
            <p>
              Dies ist eine Demo. Eine Verbindung zur virtuellen Maschine
              besteht nicht.
            </p>
          </div>
        </main>
      ) : (
        <main>
          <div className="intro">
            <span className="eyebrow">
              <span className="dot" /> DEIN ARBEITSPLATZ
            </span>
            <h1>Meine virtuellen Maschinen</h1>
            <p>Wähle eine virtuelle Maschine aus, um dich zu verbinden.</p>
          </div>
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
          <div className="grid">
            {filtered.map((vm) => (
              <article className="card" key={vm.id}>
                <div className="card-top">
                  <div className={`os-icon ${vm.color}`}>
                    <Computer size={22} />
                  </div>
                  <span className={vm.running ? "status running" : "status"}>
                    <i />
                    {vm.running ? "Läuft" : "Ausgeschaltet"}
                  </span>
                </div>
                <h2>{vm.name}</h2>
                <p>{vm.os}</p>
                <div className="card-details">
                  <span>VM-ID</span>
                  <strong>{vm.id}</strong>
                </div>
                <button
                  className="open"
                  disabled={!vm.running}
                  onClick={() => setSelected(vm)}
                >
                  {vm.running ? (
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
          {filtered.length === 0 && (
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
          <div className="footnote">
            <span className="dot" /> Demo-Daten · Es wird keine Verbindung zu
            Proxmox hergestellt.
          </div>
        </main>
      )}
    </div>
  );
}
