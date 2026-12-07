import { useState } from 'react';
import { EVENT_NAMES, STITCH_TYPE_NAMES, lengthMm, sinceLastTrim, type Stitches } from '../lib/stitches';
import type { Alert, CheckStatus, FileView } from '../lib/types';

/** Checks list and stitch details (spec: Right: checks and inspector; Alerts list). */
export function RightPanel({ view, st, pos, selected, onSelect }: {
  view: FileView;
  st: Stitches;
  pos: number;
  selected: number | null;
  onSelect: (i: number) => void;
}) {
  const [showPassed, setShowPassed] = useState(false);
  const passed = view.statuses.filter((s) => s.state === 'PASSED');
  const notRun = view.statuses.filter((s) => s.state === 'NOT_RUN');
  const number = pos + 1;
  const here = view.alerts.filter((a) => a.firstNumber > 0 && a.firstNumber <= number && a.lastNumber >= number);
  const stop = view.stops[st.stop[pos]];
  const [x, y] = [st.x[pos] / 10, st.y[pos] / 10];

  return (
    <aside className="panel right" aria-label="Checks">
      <div className="section-head" style={{ padding: '0 12px' }}>
        <span className="title">Checks</span>
        <span className="label">
          <span className="err-text">{view.errors} error{view.errors === 1 ? '' : 's'}</span>
          {' · '}<span className="warn-text">{view.warnings} warning{view.warnings === 1 ? '' : 's'}</span>
          {' · '}<span className="ok-text">{view.passed} passed</span>
        </span>
      </div>
      <div className="section" style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
        {view.alerts.map((a, i) => (
          <AlertCard key={i} a={a} selected={selected === i} onClick={() => onSelect(i)} />
        ))}
        {view.alerts.length === 0 && <div className="ok-text">No problems found.</div>}
        {notRun.map((s) => (
          <div key={s.check} className="label">{s.check} · {s.summary}</div>
        ))}
        <button className="link" style={{ textAlign: 'left', paddingTop: 4 }} onClick={() => setShowPassed(!showPassed)}>
          {showPassed ? 'Hide' : 'Show'} {passed.length} passed checks
        </button>
        {showPassed && passed.map((s: CheckStatus) => (
          <div key={s.check} className="label" style={{ display: 'flex', gap: 6 }}>
            <span className="ok-text">✓</span><span>{s.summary}</span>
          </div>
        ))}
      </div>
      <div style={{ padding: '0 12px 8px' }}>
        <div className="section-head heading">Stitch #{number.toLocaleString('en-IN')}</div>
        <Row k="Command" v={EVENT_NAMES[st.type[pos]]} />
        <Row k="Type (detected)" v={STITCH_TYPE_NAMES[st.kind[pos]]} />
        <Row k="Length" v={`${lengthMm(st, pos).toFixed(2)} mm`} />
        <Row k="Position" v={`${x.toFixed(1)}, ${y.toFixed(1)} mm`} />
        <Row k="Colour" v={stop ? `${stop.index + 1} · ${stop.name}` : '—'} />
        <Row k="Since last trim" v={`${sinceLastTrim(st, pos).toLocaleString('en-IN')} stitches`} />
        {here.map((a) => (
          <div key={`${a.check}-${a.firstNumber}`} className={a.severity === 'ERROR' ? 'err-text' : 'warn-text'}
               style={{ fontSize: 12, marginTop: 4 }}>
            {a.title}{' '}
            <button className="link" onClick={() => onSelect(view.alerts.indexOf(a))}>Go to</button>
          </div>
        ))}
      </div>
    </aside>
  );
}

function Row({ k, v }: { k: string; v: string }) {
  return <div className="row28"><span className="label">{k}</span><span>{v}</span></div>;
}

function AlertCard({ a, selected, onClick }: { a: Alert; selected: boolean; onClick: () => void }) {
  return (
    <div role="button" tabIndex={0} className={`alert ${a.severity === 'ERROR' ? 'err' : 'warn'}${selected ? ' selected' : ''}`}
         onClick={onClick} onKeyDown={(e) => { if (e.key === 'Enter') onClick(); }} aria-pressed={selected}>
      <div className="head">
        <span className="what">{a.title}</span>
        {a.firstNumber > 0 && <span className="link">Go to</span>}
      </div>
      <div className="sub">{a.where ? `${a.where} · ` : ''}{a.why}</div>
    </div>
  );
}
