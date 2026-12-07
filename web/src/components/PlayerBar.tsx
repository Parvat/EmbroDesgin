import { useRef, useState, type PointerEvent, type RefObject } from 'react';
import { SPEEDS, formatDuration, type PlayerAction, type PlayerState } from '../lib/player';
import type { Stitches } from '../lib/stitches';
import type { FileView } from '../lib/types';

/** Player bar under the canvas (spec: Player controls, Track). */
export function PlayerBar({ view, st, player, dispatch, follow, setFollow, faded, setFaded, stopAtColour,
  setStopAtColour, stopAtAlerts, setStopAtAlerts, sewnSeconds, totalSeconds, gotoRef }: {
  view: FileView;
  st: Stitches;
  player: PlayerState;
  dispatch: (a: PlayerAction) => void;
  follow: boolean; setFollow: (v: boolean) => void;
  faded: boolean; setFaded: (v: boolean) => void;
  stopAtColour: boolean; setStopAtColour: (v: boolean) => void;
  stopAtAlerts: boolean; setStopAtAlerts: (v: boolean) => void;
  sewnSeconds: number;
  totalSeconds: number;
  gotoRef: RefObject<HTMLInputElement | null>;
}) {
  const track = useRef<HTMLDivElement>(null);
  const [gotoText, setGotoText] = useState('');
  const [menu, setMenu] = useState(false);
  const n = st.count;
  const stop = view.stops[st.stop[player.pos]];

  // Each colour's part of the track is as long as its share of events.
  const segments: { stop: number; from: number; to: number }[] = [];
  for (let i = 0; i < n; i++) {
    const last = segments[segments.length - 1];
    if (last && last.stop === st.stop[i]) last.to = i;
    else segments.push({ stop: st.stop[i], from: i, to: i });
  }

  const seek = (e: PointerEvent) => {
    const r = track.current!.getBoundingClientRect();
    const f = Math.min(1, Math.max(0, (e.clientX - r.left) / r.width));
    dispatch({ kind: 'goto', pos: Math.round(f * (n - 1)) });
  };

  const buttons: [string, string, PlayerAction][] = [
    ['⏮', 'Restart (Home)', { kind: 'restart' }],
    ['⏪', 'Previous colour ([)', { kind: 'prevColour' }],
    ['◂ 100', '100 back (Shift+←)', { kind: 'step', by: -100 }],
    ['◂ 1', 'One back (←)', { kind: 'step', by: -1 }],
  ];
  const after: [string, string, PlayerAction][] = [
    ['1 ▸', 'One forward (→)', { kind: 'step', by: 1 }],
    ['100 ▸', '100 forward (Shift+→)', { kind: 'step', by: 100 }],
    ['⏩', 'Next colour (])', { kind: 'nextColour' }],
  ];

  const submitGoto = () => {
    const v = parseInt(gotoText.replace(/[^0-9]/g, ''), 10);
    if (!Number.isNaN(v)) dispatch({ kind: 'goto', pos: v - 1 });
    setGotoText('');
  };

  return (
    <div className="player" aria-label="Stitch-out player">
      <div className="player-row">
        {buttons.map(([g, label, a]) => (
          <button key={label} className="btn" title={label} aria-label={label} onClick={() => dispatch(a)}>{g}</button>
        ))}
        <button className="btn primary" title="Play / pause (Space)" aria-label={player.playing ? 'Pause' : 'Play'}
                onClick={() => dispatch({ kind: 'toggle' })}>{player.playing ? '❚❚ Pause' : '▶ Play'}</button>
        {after.map(([g, label, a]) => (
          <button key={label} className="btn" title={label} aria-label={label} onClick={() => dispatch(a)}>{g}</button>
        ))}
        <select className="field" style={{ marginLeft: 8 }} title="Speed (– / +)" aria-label="Speed"
                value={player.speed} onChange={(e) => dispatch({ kind: 'setSpeed', speed: Number(e.target.value) })}>
          {SPEEDS.map((s) => <option key={s} value={s}>Speed {s}×</option>)}
        </select>
        <span style={{ position: 'relative' }}>
          <button className="btn" aria-expanded={menu} onClick={() => setMenu(!menu)} title="Player options">Options ▾</button>
          {menu && (
            <div className="menu" style={{ top: 'auto', bottom: 34, left: 0, right: 'auto' }} role="menu">
              <button className="toggle" role="menuitemcheckbox" aria-pressed={follow} aria-checked={follow}
                      onClick={() => setFollow(!follow)} title="Keep the needle on screen">Follow needle</button>
              <button className="toggle" role="menuitemcheckbox" aria-pressed={faded} aria-checked={faded}
                      onClick={() => setFaded(!faded)} title="Draw unsewn stitches faint">Show rest faded</button>
              <button className="toggle" role="menuitemcheckbox" aria-pressed={stopAtColour} aria-checked={stopAtColour}
                      onClick={() => setStopAtColour(!stopAtColour)} title="Pause at each colour change">Stop at colour changes</button>
              <button className="toggle" role="menuitemcheckbox" aria-pressed={stopAtAlerts} aria-checked={stopAtAlerts}
                      onClick={() => setStopAtAlerts(!stopAtAlerts)} title="Pause at each alert">Stop at alerts</button>
            </div>
          )}
        </span>
        <span className="spacer" />
        <label className="label" style={{ display: 'flex', alignItems: 'center', gap: 8 }} title="Go to stitch (G)">
          Go to stitch
          <input ref={gotoRef} className="field mono" style={{ width: 84, textAlign: 'right' }} value={gotoText}
                 placeholder={(player.pos + 1).toLocaleString('en-IN')} aria-label="Go to stitch"
                 onChange={(e) => setGotoText(e.target.value)}
                 onKeyDown={(e) => { if (e.key === 'Enter') { submitGoto(); (e.target as HTMLInputElement).blur(); } }} />
        </label>
      </div>
      <div className="marks" aria-hidden="true">
        {view.alerts.filter((a) => a.firstNumber > 0).map((a, i) => (
          <span key={i} className="mark" title={a.title}
                style={{ left: `calc(${((a.firstNumber - 1) / Math.max(1, n - 1)) * 100}% - 3px)`,
                  background: a.severity === 'ERROR' ? 'var(--errMark)' : 'var(--warnMark)' }} />
        ))}
      </div>
      <div className="track" ref={track} data-testid="track" role="slider" aria-label="Sewing position"
           aria-valuemin={1} aria-valuemax={n} aria-valuenow={player.pos + 1}
           onPointerDown={(e) => { (e.target as Element).setPointerCapture?.(e.pointerId); seek(e); }}
           onPointerMove={(e) => { if (e.buttons === 1) seek(e); }}>
        {segments.map((s) => (
          <span key={`${s.stop}-${s.from}`} style={{ width: `${((s.to - s.from + 1) / n) * 100}%`,
            background: view.stops[s.stop]?.color ?? '#888' }} />
        ))}
        <span style={{ position: 'absolute', top: 0, bottom: 0, width: 2, background: 'var(--text)',
          left: `${(player.pos / Math.max(1, n - 1)) * 100}%` }} />
      </div>
      <div className="player-info">
        <span>Colour {(stop?.index ?? 0) + 1} of {view.stops.length} · {stop?.name}</span>
        <span>
          <span className="mono">Stitch {(player.pos + 1).toLocaleString('en-IN')} / {n.toLocaleString('en-IN')}</span>
          {' · '}{formatDuration(sewnSeconds)} sewn · {formatDuration(totalSeconds - sewnSeconds)} left
        </span>
      </div>
    </div>
  );
}
