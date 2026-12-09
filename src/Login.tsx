import { useState, type FormEvent } from 'react'
import { Cloud, Eye, EyeOff } from 'lucide-react'

type Props = { onLogin: (username: string, password: string) => Promise<void>; demo: boolean }

export default function Login({ onLogin, demo }: Props) {
  const [showPassword, setShowPassword] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = event.currentTarget
    const username = (form.elements.namedItem('username') as HTMLInputElement).value
    const password = (form.elements.namedItem('password') as HTMLInputElement).value
    setBusy(true); setError('')
    try { await onLogin(username, password) }
    catch (cause) { setError(cause instanceof Error ? cause.message : 'Anmeldung fehlgeschlagen.') }
    finally { setBusy(false) }
  }

  return <main className="login-page">
    <div className="grid-glow" />
    <section className="login-card" aria-labelledby="login-title">
      <div className="login-logo"><span><Cloud size={19} /></span><b>VirtuDesk</b></div>
      <div className="login-copy"><h1 id="login-title">Willkommen bei VirtuDesk</h1><p>Melde dich an, um auf deine virtuellen Maschinen zuzugreifen.</p></div>
      {demo && <p className="login-demo">DEMO-MODUS · Beliebige Eingaben, keine Backend-Verbindung.</p>}
      <form onSubmit={submit}>
        <label>VirtuDesk-Benutzername<input name="username" autoComplete="username" placeholder="z. B. vorname.nachname" required /></label>
        <label>Passwort<div className="input-icon"><input name="password" type={showPassword ? 'text' : 'password'} autoComplete="current-password" placeholder="Dein Passwort" required /><button type="button" onClick={() => setShowPassword(value => !value)} aria-label={showPassword ? 'Passwort verbergen' : 'Passwort anzeigen'} aria-pressed={showPassword}>{showPassword ? <EyeOff size={17} /> : <Eye size={17} />}</button></div></label>
        {error && <p className="login-error" role="alert">{error}</p>}
        <button className="login-primary" type="submit" disabled={busy}>{busy ? 'Anmelden …' : 'Anmelden'}</button>
      </form>
      <p className="form-hint">Die Anmeldung erfolgt über das VirtuDesk-Backend.</p>
    </section>
    <footer>VirtuDesk · Deine virtuellen Maschinen. Ein Klick entfernt.</footer>
  </main>
}
