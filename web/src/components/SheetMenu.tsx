import { useState } from 'react';
import { ApiError, api } from '../lib/api';
import type { FileView } from '../lib/types';

/** Saves a downloaded file in the browser. */
export function saveFile(blob: Blob, fileName: string): void {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = fileName;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

function lastTrader(): string {
  try { return localStorage.getItem('traderId') ?? ''; } catch { return ''; }
}

/** Production sheet button: trader or full version (spec: Production sheet PDF). */
export function SheetMenu({ view }: { view: FileView }) {
  const [open, setOpen] = useState(false);
  const [asking, setAsking] = useState(false);
  const [trader, setTrader] = useState(lastTrader());
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const failing = view.result === 'FAIL';

  const download = async (version: 'trader' | 'full', traderId?: string) => {
    setBusy(true);
    setError(null);
    try {
      const { blob, fileName } = await api.sheet(view.id, version, traderId);
      saveFile(blob, fileName);
      setAsking(false);
      setOpen(false);
      if (traderId) {
        try { localStorage.setItem('traderId', traderId); } catch { /* not remembered */ }
      }
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'The sheet could not be made. Try again.');
    } finally {
      setBusy(false);
    }
  };

  return (
    <span style={{ position: 'relative' }}>
      <button className="btn primary" aria-expanded={open} onClick={() => { setOpen(!open); setError(null); }}>
        Production sheet ▾
      </button>
      {open && (
        <div className="menu" role="menu" style={{ minWidth: 260, padding: 8, gap: 4 }}>
          <button className="toggle" role="menuitem" disabled={failing || busy} onClick={() => setAsking(true)}
                  title={failing ? 'This file fails the checks, so it can’t go to a trader' : 'Short sheet to send with the DST'}>
            Trader version…
          </button>
          {failing && <span className="label" style={{ padding: '0 8px' }}>Fix the errors first; trader sheets are only for files without errors.</span>}
          <button className="toggle" role="menuitem" disabled={busy} onClick={() => void download('full')}
                  title="Everything, with close-ups of each alert, for sampling">
            {busy && !asking ? 'Making the sheet…' : 'Full version'}
          </button>
          {error && !asking && <span className="err-text" role="alert" style={{ padding: '0 8px', fontSize: 12 }}>{error}</span>}
        </div>
      )}
      {asking && (
        <div className="dialog-back" onClick={() => setAsking(false)}>
          <form className="dialog" role="dialog" aria-label="Trader version" onClick={(e) => e.stopPropagation()}
                onSubmit={(e) => { e.preventDefault(); void download('trader', trader.trim()); }}>
            <div className="title">Trader version</div>
            <label className="form-row"><span className="label">Trader's ID (printed on every page)</span>
              <input className="field" value={trader} onChange={(e) => setTrader(e.target.value)} autoFocus maxLength={40}
                     placeholder="e.g. T-0042" />
            </label>
            {error && <div className="err-text" role="alert">{error}</div>}
            <div style={{ display: 'flex', gap: 8, justifyContent: 'flex-end' }}>
              <button type="button" className="btn" onClick={() => setAsking(false)}>Cancel</button>
              <button type="submit" className="btn primary" disabled={busy || !trader.trim()}>
                {busy ? 'Making the sheet…' : 'Download'}
              </button>
            </div>
          </form>
        </div>
      )}
    </span>
  );
}
