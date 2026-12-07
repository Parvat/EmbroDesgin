import { useState } from 'react';
import { formatDuration } from '../lib/player';
import type { FileView, Stop } from '../lib/types';

/** Summary, stitch types and colour sequence (spec: Left: summary; Thread colours). */
export function LeftPanel({ view, currentStop, onSaveStop }: {
  view: FileView;
  currentStop: number;
  onSaveStop: (stop: Stop) => Promise<void>;
}) {
  const s = view.summary;
  const [editing, setEditing] = useState<number | null>(null);
  const rows: [string, string][] = [
    ['Size', `${s.widthMm.toFixed(1)} × ${s.heightMm.toFixed(1)} mm`],
    ['Stitches', s.stitches.toLocaleString('en-IN')],
    ['Colours', String(s.colors)],
    ['Trims', s.trims.toLocaleString('en-IN')],
    ['Jumps', s.jumps.toLocaleString('en-IN')],
    ['Sequins', s.sequins.toLocaleString('en-IN')],
    ['Avg / max stitch', `${s.averageStitchMm.toFixed(1)} / ${s.longestStitchMm.toFixed(1)} mm`],
    ['Run time', formatDuration(s.sewingSeconds + s.sequinSeconds + s.colorStopSeconds + s.trimSeconds)],
  ];
  if (s.startOffsetMm > 50) rows.push(['Start offset', `${s.startOffsetMm.toFixed(0)} mm from centre`]);
  const pct = (v: number) => `${Math.round(v * 100)}%`;
  return (
    <aside className="panel left" aria-label="Summary">
      <div className="section" style={{ paddingBottom: 8 }}>
        <div className="section-head heading">Summary</div>
        {rows.map(([k, v]) => (
          <div className="row28" key={k}><span className="label">{k}</span><span>{v}</span></div>
        ))}
      </div>
      <div className="section">
        <div className="section-head heading">Stitch types (detected)</div>
        <div style={{ display: 'flex', height: 6, borderRadius: 3, overflow: 'hidden' }}>
          <span style={{ width: pct(s.satinShare), background: 'var(--accent)' }} />
          <span style={{ width: pct(s.fillShare), background: 'var(--accentSoft)' }} />
          <span style={{ width: pct(s.runShare), background: 'var(--border)' }} />
        </div>
        <div className="label" style={{ display: 'flex', justifyContent: 'space-between', marginTop: 8 }}>
          <span>Satin {pct(s.satinShare)}</span><span>Fill {pct(s.fillShare)}</span><span>Run {pct(s.runShare)}</span>
        </div>
      </div>
      <div style={{ paddingBottom: 8, position: 'relative' }}>
        <div className="section-head heading" style={{ padding: '0 12px' }}>Colour sequence</div>
        {view.stops.map((stop) => (
          <button key={stop.index} className={`stop-row${stop.index === currentStop ? ' current' : ''}`}
                  onClick={() => setEditing(editing === stop.index ? null : stop.index)}
                  title="Set the real thread" aria-label={`Colour ${stop.index + 1}: ${stop.name}`}>
            <span className="label" style={{ width: 22 }}>{stop.index + 1}</span>
            <span className={`swatch${stop.sequin ? ' seq' : ''}`} style={{ background: stop.color }} />
            <span style={{ flex: 1, overflow: 'hidden', textOverflow: 'ellipsis' }}>
              {stop.name}{stop.guessed && <span className="label"> (guessed)</span>}
            </span>
            <span className="label">
              {stop.empty ? 'empty' : stop.sequin ? `${stop.sequinDrops} drops` : stop.stitches.toLocaleString('en-IN')}
            </span>
          </button>
        ))}
        {editing !== null && (
          <StopEditor key={editing} stop={view.stops[editing]} onClose={() => setEditing(null)}
                      onSave={async (st) => { await onSaveStop(st); setEditing(null); }} />
        )}
        <div className="label" style={{ padding: '8px 12px 0' }}>
          DST files have no real thread colours. Click a colour to set it.
        </div>
      </div>
    </aside>
  );
}

function StopEditor({ stop, onSave, onClose }: { stop: Stop; onSave: (s: Stop) => Promise<void>; onClose: () => void }) {
  const [color, setColor] = useState(stop.color);
  const [name, setName] = useState(stop.guessed ? '' : stop.name);
  const [sequin, setSequin] = useState(stop.sequin);
  const [error, setError] = useState<string | null>(null);
  const save = async () => {
    try {
      await onSave({ ...stop, color: color.toUpperCase(), name: name.trim(), sequin, guessed: false });
    } catch (e) {
      setError((e as Error).message);
    }
  };
  return (
    <div className="popover" style={{ left: 12, top: 40 + 28 * (stop.index + 1) }} role="dialog"
         aria-label={`Thread for colour ${stop.index + 1}`}>
      <div className="heading">Colour {stop.index + 1}</div>
      <label className="row28"><span className="label">Colour</span>
        <input type="color" value={color} onChange={(e) => setColor(e.target.value)} aria-label="Thread colour" />
      </label>
      <label className="form-row"><span className="label">Thread name</span>
        <input className="field" value={name} maxLength={60} placeholder="e.g. Gold 1012"
               onChange={(e) => setName(e.target.value)} autoFocus />
      </label>
      <label className="row28" style={{ justifyContent: 'flex-start' }}>
        <input type="checkbox" checked={sequin} onChange={(e) => setSequin(e.target.checked)} />
        <span>Sequin needle</span>
      </label>
      {error && <div className="err-text" role="alert">{error}</div>}
      <div style={{ display: 'flex', gap: 8, justifyContent: 'flex-end' }}>
        <button className="btn" onClick={onClose}>Cancel</button>
        <button className="btn primary" onClick={save} disabled={!name.trim()}>Save</button>
      </div>
    </div>
  );
}
