import { useState } from 'react'
import { ChevronDown, Cloud, Eye, EyeOff } from 'lucide-react'

export default function App() {
  const [showPassword, setShowPassword] = useState(false)
  return <main className="login-page">
    <div className="grid-glow" />
    <section className="login-card" aria-labelledby="login-title">
      <div className="logo"><span><Cloud size={19} /></span><b>VirtuDesk</b></div>
      <div className="login-copy"><h1 id="login-title">Willkommen bei VirtuDesk</h1><p>Melde dich an, um auf deine virtuellen Maschinen zuzugreifen.</p></div>
      <form onSubmit={event => event.preventDefault()}>
        <label>Proxmox-Benutzer-ID<input autoComplete="username" placeholder="z. B. vorname.nachname" required /></label>
        <label>Passwort<div className="input-icon"><input type={showPassword ? 'text' : 'password'} autoComplete="current-password" placeholder="Dein Passwort" required /><button type="button" onClick={() => setShowPassword(value => !value)} aria-label={showPassword ? 'Passwort verbergen' : 'Passwort anzeigen'} aria-pressed={showPassword}>{showPassword ? <EyeOff size={17} /> : <Eye size={17} />}</button></div></label>
        <label>Realm<div className="select-wrap"><select defaultValue="pve"><option value="pve">Proxmox VE</option><option value="pam">Linux PAM</option></select><ChevronDown size={16} /></div></label>
        <button className="primary full" type="submit" disabled>Anmelden</button>
      </form>
      <p className="form-hint">Die Anmeldung wird mit dem Backend verbunden.</p>
    </section>
    <footer>VirtuDesk · Deine virtuellen Maschinen. Ein Klick entfernt.</footer>
  </main>
}
