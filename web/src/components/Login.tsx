import { useState, type FormEvent } from 'react';
import { ApiError, api } from '../lib/api';

/** Sign in (spec: User flow step 1; one account). */
export function Login({ onSignedIn }: { onSignedIn: () => Promise<void> | void }) {
  const [name, setName] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await api.login(name, password);
      await onSignedIn();
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Sign-in failed. Try again.');
    } finally {
      setBusy(false);
    }
  };

  return (
    <form className="center-box" onSubmit={submit}>
      <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
        <span className="logo" />
        <span className="title">DST inspector</span>
      </div>
      <label className="form-row">
        <span className="label">Name</span>
        <input className="field" value={name} onChange={(e) => setName(e.target.value)} autoComplete="username" autoFocus />
      </label>
      <label className="form-row">
        <span className="label">Password</span>
        <input className="field" type="password" value={password} onChange={(e) => setPassword(e.target.value)}
               autoComplete="current-password" />
      </label>
      {error && <div className="err-text" role="alert">{error}</div>}
      <button className="btn primary" type="submit" disabled={busy || !name || !password}>Sign in</button>
    </form>
  );
}
