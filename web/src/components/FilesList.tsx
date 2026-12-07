import { useCallback, useEffect, useRef, useState, type DragEvent } from 'react';
import { ApiError, api } from '../lib/api';
import type { FileListItem } from '../lib/types';
import { Thumbnail } from './Thumbnail';
import { TopBar, type ChromeProps } from './TopBar';

const RESULT_TEXT = { PASS: 'Pass', REVIEW: 'Review', FAIL: 'Fail' } as const;

/** Saved files, newest first, and Open DST (spec: User flow steps 2 and 3). */
export function FilesList(chrome: ChromeProps) {
  const [files, setFiles] = useState<FileListItem[] | null>(null);
  const [error, setError] = useState<{ message: string; retry?: () => void } | null>(null);
  const [busy, setBusy] = useState(false);
  const [dragging, setDragging] = useState(false);
  const input = useRef<HTMLInputElement>(null);

  const load = useCallback(() => {
    api.files().then(setFiles).catch((e) => setError({ message: (e as Error).message, retry: load }));
  }, []);
  useEffect(load, [load]);

  const open = useCallback(async (file: File) => {
    setBusy(true);
    setError(null);
    try {
      const saved = (() => { try { return localStorage.getItem('profileId'); } catch { return null; } })();
      const v = await api.upload(file, saved ? Number(saved) : null);
      window.location.hash = `#/file/${v.id}`;
    } catch (e) {
      const msg = e instanceof ApiError ? e.message : 'Upload failed.';
      setError({ message: msg, retry: e instanceof ApiError && e.status === 0 ? () => open(file) : undefined });
    } finally {
      setBusy(false);
    }
  }, []);

  const onDrop = (e: DragEvent) => {
    e.preventDefault();
    setDragging(false);
    const f = e.dataTransfer.files[0];
    if (f) void open(f);
  };

  return (
    <div className={`app${dragging ? ' drop' : ''}`}
         onDragOver={(e) => { e.preventDefault(); setDragging(true); }}
         onDragLeave={() => setDragging(false)} onDrop={onDrop}>
      <TopBar chrome={chrome}><span>Files</span></TopBar>
      {error && (
        <div className="banner" role="alert">
          <span>{error.message}</span>
          {error.retry && <button className="btn" onClick={error.retry}>Retry</button>}
          <span className="spacer" />
          <button className="btn ghost" onClick={() => setError(null)}>Dismiss</button>
        </div>
      )}
      <div className="page">
        <div className="card">
          <div style={{ display: 'flex', alignItems: 'center', height: 48, padding: '0 12px', gap: 12 }}>
            <span className="title">Saved files</span>
            <span className="label">Drop a DST anywhere on this page, or</span>
            <span className="spacer" />
            <input ref={input} type="file" accept=".dst,.DST" hidden data-testid="file-input"
                   onChange={(e) => { const f = e.target.files?.[0]; if (f) void open(f); e.target.value = ''; }} />
            <button className="btn primary" disabled={busy} onClick={() => input.current?.click()}>
              {busy ? 'Opening…' : 'Open DST'}
            </button>
          </div>
          {files && files.length === 0 && (
            <div style={{ padding: '24px 12px' }} className="muted">No files yet. Open a DST to check it.</div>
          )}
          {files && files.length > 0 && (
            <table className="table">
              <thead>
                <tr><th style={{ width: 96 }} /><th>Name</th><th>Size</th><th>Stitches</th><th>Checks</th><th>Opened</th></tr>
              </thead>
              <tbody>
                {files.map((f) => (
                  <tr key={f.id} className="click" onClick={() => { window.location.hash = `#/file/${f.id}`; }}>
                    <td><Thumbnail id={f.id} /></td>
                    <td>{f.name}</td>
                    <td>{f.widthMm.toFixed(1)} × {f.heightMm.toFixed(1)} mm</td>
                    <td>{f.stitches.toLocaleString('en-IN')}</td>
                    <td>
                      <span className={`badge ${f.result}`}>{RESULT_TEXT[f.result]}</span>
                      <span className="label" style={{ marginLeft: 8 }}>
                        {f.errors > 0 && `${f.errors} error${f.errors > 1 ? 's' : ''}`}
                        {f.errors > 0 && f.warnings > 0 && ' · '}
                        {f.warnings > 0 && `${f.warnings} warning${f.warnings > 1 ? 's' : ''}`}
                      </span>
                    </td>
                    <td className="label">{new Date(f.uploadedAt).toLocaleString()}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      </div>
    </div>
  );
}
