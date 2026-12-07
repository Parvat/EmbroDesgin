import { useCallback, useEffect, useMemo, useReducer, useRef, useState } from 'react';
import { ApiError, api } from '../lib/api';
import { initialPlayer, playerReducer, secondsUpTo, type PlayerAction, type PlayerState } from '../lib/player';
import { heatGrid, type Overlays, type ViewMode } from '../lib/render';
import { decodeStitches, type Stitches } from '../lib/stitches';
import { THEMES } from '../lib/theme';
import type { FileView, SavedProfile, Stop } from '../lib/types';
import { centreOn, fit, toScreen, type Viewport } from '../lib/viewport';
import { CanvasView } from './CanvasView';
import { LeftPanel } from './LeftPanel';
import { PlayerBar } from './PlayerBar';
import { ProfileDialog } from './ProfileDialog';
import { RightPanel } from './RightPanel';
import { TopBar, type ChromeProps } from './TopBar';

export const FABRICS = ['Georgette', 'Chiffon', 'Net', 'Silk', 'Crepe', 'Cotton'];
const ALERT_VIEW_MM = 30;

const OVERLAY_LABELS: [keyof Overlays, string][] = [
  ['jumps', 'Jumps'], ['alerts', 'Alerts'], ['heatmap', 'Heatmap'], ['headInterval', 'Head interval'], ['grid', 'Grid'],
];

/** The inspector screen (spec: Screen layout and views). */
export function Inspector({ id, ...chrome }: { id: string } & ChromeProps) {
  const [view, setView] = useState<FileView | null>(null);
  const [st, setSt] = useState<Stitches | null>(null);
  const [profiles, setProfiles] = useState<SavedProfile[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [adding, setAdding] = useState(false);

  useEffect(() => {
    let live = true;
    Promise.all([api.file(id), api.stitches(id), api.profiles()])
      .then(([v, buf, p]) => {
        if (!live) return;
        setView(v);
        setSt(decodeStitches(buf));
        setProfiles(p);
      })
      .catch((e) => live && setError(e instanceof ApiError ? e.message : 'The file could not be opened.'));
    return () => { live = false; };
  }, [id]);

  if (error) {
    return (
      <div className="app">
        <TopBar chrome={chrome} />
        <div className="banner" role="alert">{error}<span className="spacer" /><a className="btn" href="#/">Back to files</a></div>
      </div>
    );
  }
  if (!view || !st) {
    return <div className="app"><TopBar chrome={chrome} /><div className="page muted">Opening…</div></div>;
  }
  return (
    <>
      <Loaded chrome={chrome} view={view} setView={setView} st={st} profiles={profiles}
              onAddMachine={() => setAdding(true)} />
      {adding && (
        <ProfileDialog onClose={() => setAdding(false)} onSaved={async (p) => {
          setAdding(false);
          setProfiles((ps) => [...ps, p]);
          setView(await api.recheck(view.id, p.id, view.fabric));
          try { localStorage.setItem('profileId', String(p.id)); } catch { /* not remembered */ }
        }} />
      )}
    </>
  );
}

function Loaded({ chrome, view, setView, st, profiles, onAddMachine }: {
  chrome: ChromeProps;
  view: FileView;
  setView: (v: FileView) => void;
  st: Stitches;
  profiles: SavedProfile[];
  onAddMachine: () => void;
}) {
  const theme = THEMES[chrome.theme];
  const stRef = useRef(st);
  stRef.current = st;
  const [player, dispatch] = useReducer(
    (s: PlayerState, a: PlayerAction) => playerReducer(s, a, stRef.current), st.count, initialPlayer);
  const [vp, setVp] = useState<Viewport>({ scale: 1, left: 0, top: 0 });
  const size = useRef({ w: 800, h: 500 });
  const fitted = useRef(false);
  const [mode, setMode] = useState<ViewMode>('stitches');
  const [overlays, setOverlays] = useState<Overlays>({ grid: true, jumps: true, alerts: true, heatmap: false, headInterval: true });
  const [selected, setSelected] = useState<number | null>(null);
  const [follow, setFollow] = useState(true);
  const [faded, setFaded] = useState(false);
  const [stopAtColour, setStopAtColour] = useState(false);
  const [stopAtAlerts, setStopAtAlerts] = useState(false);
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState<string | null>(null);
  const [overlayMenu, setOverlayMenu] = useState(false);
  const [narrowToolbar, setNarrowToolbar] = useState(window.innerWidth < 1400);
  const gotoRef = useRef<HTMLInputElement>(null);

  const colors = useMemo(() => view.stops.map((s) => s.color), [view.stops]);
  const heat = useMemo(() => (overlays.heatmap ? heatGrid(st) : null), [overlays.heatmap, st]);
  const alertStops = useMemo(() => new Set(view.alerts.filter((a) => a.firstNumber > 0).map((a) => a.firstNumber - 1)),
    [view.alerts]);
  const profile = profiles.find((p) => p.id === view.profileId)?.profile ?? null;
  const total = view.summary.sewingSeconds + view.summary.sequinSeconds + view.summary.colorStopSeconds + view.summary.trimSeconds;
  const sewn = useMemo(() => secondsUpTo(st, player.pos, view.speeds), [st, player.pos, view.speeds]);

  const doFit = useCallback(() => setVp(fit(st.bounds, size.current.w, size.current.h)), [st]);

  const onSize = useCallback((w: number, h: number) => {
    size.current = { w, h };
    if (!fitted.current) {
      fitted.current = true;
      setVp(fit(st.bounds, w, h));
    }
  }, [st]);

  useEffect(() => {
    const on = () => setNarrowToolbar(window.innerWidth < 1400);
    window.addEventListener('resize', on);
    return () => window.removeEventListener('resize', on);
  }, []);

  // playback
  useEffect(() => {
    if (!player.playing) return;
    let last = performance.now();
    let raf = requestAnimationFrame(function frame(now) {
      dispatch({ kind: 'tick', seconds: Math.min(0.1, (now - last) / 1000), stopAtColour, stopAt: stopAtAlerts ? alertStops : new Set() });
      last = now;
      raf = requestAnimationFrame(frame);
    });
    return () => cancelAnimationFrame(raf);
  }, [player.playing, stopAtColour, stopAtAlerts, alertStops]);

  // follow the needle when zoomed in (spec: Follow needle)
  useEffect(() => {
    if (!follow || !player.playing) return;
    const fitScale = fit(st.bounds, size.current.w, size.current.h).scale;
    if (vp.scale <= fitScale * 1.05) return;
    const [sx, sy] = toScreen(vp, st.x[player.pos] / 10, st.y[player.pos] / 10);
    const m = 40;
    if (sx < m || sy < m || sx > size.current.w - m || sy > size.current.h - m) {
      setVp(centreOn(vp, st.x[player.pos] / 10, st.y[player.pos] / 10, size.current.w, size.current.h));
    }
  }, [player.pos, player.playing, follow, st, vp]);

  const selectAlert = useCallback((i: number) => {
    const a = view.alerts[i];
    if (!a) return;
    setSelected(i);
    if (a.firstNumber > 0) {
      const scale = Math.min(size.current.w, size.current.h) / ALERT_VIEW_MM;
      setVp(centreOn(vp, a.xMm, a.yMm, size.current.w, size.current.h, Math.max(vp.scale, scale)));
      dispatch({ kind: 'pause' });
      dispatch({ kind: 'goto', pos: a.firstNumber - 1 });
    }
  }, [view.alerts, vp]);

  // keyboard (spec: player keys; N / Shift+N for alerts)
  useEffect(() => {
    const on = (e: KeyboardEvent) => {
      const t = e.target as HTMLElement;
      if (t && (t.tagName === 'INPUT' || t.tagName === 'SELECT' || t.tagName === 'TEXTAREA')) return;
      let a: PlayerAction | null = null;
      switch (e.key) {
        case 'Home': a = { kind: 'restart' }; break;
        case 'ArrowLeft': a = { kind: 'step', by: e.shiftKey ? -100 : -1 }; break;
        case 'ArrowRight': a = { kind: 'step', by: e.shiftKey ? 100 : 1 }; break;
        case '[': a = { kind: 'prevColour' }; break;
        case ']': a = { kind: 'nextColour' }; break;
        case ' ': a = { kind: 'toggle' }; break;
        case '-': a = { kind: 'speed', dir: -1 }; break;
        case '+': case '=': a = { kind: 'speed', dir: 1 }; break;
        case 'g': case 'G': e.preventDefault(); gotoRef.current?.focus(); return;
        case 'n': case 'N': {
          if (view.alerts.length === 0) return;
          const cur = selected ?? -1;
          const next = e.shiftKey ? (cur <= 0 ? view.alerts.length - 1 : cur - 1) : (cur + 1) % view.alerts.length;
          selectAlert(next);
          return;
        }
        default: return;
      }
      e.preventDefault();
      dispatch(a);
    };
    window.addEventListener('keydown', on);
    return () => window.removeEventListener('keydown', on);
  }, [view.alerts, selected, selectAlert]);

  const run = async (p: Promise<FileView>) => {
    setBusy(true);
    setMessage(null);
    try {
      setView(await p);
      setSelected(null);
    } catch (e) {
      setMessage(e instanceof ApiError ? e.message : 'Something went wrong.');
    } finally {
      setBusy(false);
    }
  };

  const onProfile = (value: string) => {
    if (value === 'add') {
      onAddMachine();
      return;
    }
    const pid = value === '' ? null : Number(value);
    try { localStorage.setItem('profileId', pid == null ? '' : String(pid)); } catch { /* not remembered */ }
    void run(api.recheck(view.id, pid, view.fabric));
  };

  const saveStop = async (stop: Stop) => {
    const stops = view.stops.map((s) => (s.index === stop.index ? stop : s));
    setView(await api.colors(view.id, stops));
  };

  const overlayButtons = OVERLAY_LABELS.map(([k, label]) => (
    <button key={k} className="toggle" aria-pressed={overlays[k]} title={`Show or hide ${label.toLowerCase()}`}
            onClick={() => setOverlays({ ...overlays, [k]: !overlays[k] })}>{label}</button>
  ));

  return (
    <div className="app">
      <div className="narrow inspector">
        <div>The inspector needs a window at least 1366 pixels wide. Make the window wider or use a bigger screen.</div>
      </div>
      <TopBar chrome={chrome}>
        <span className="muted">DST inspector /</span><span>{view.name}</span><span className="label">Read only</span>
      </TopBar>
      <div className="toolbar">
        <select className="field" aria-label="Machine profile" value={view.profileId ?? ''} disabled={busy}
                title={profile ? `${profile.name}: ${profile.heads} heads, ${profile.headIntervalMm} mm head interval, ${profile.needles} needles` : 'Machine profile'}
                onChange={(e) => onProfile(e.target.value)}>
          <option value="">No machine profile</option>
          {profiles.map((p) => <option key={p.id} value={p.id}>{p.profile.name} · {p.profile.headIntervalMm} mm</option>)}
          <option value="add">Add machine…</option>
        </select>
        <select className="field" aria-label="Fabric" value={view.fabric ?? ''} disabled={busy} title="Fabric"
                onChange={(e) => void run(api.recheck(view.id, view.profileId, e.target.value || null))}>
          <option value="">Fabric: not set</option>
          {FABRICS.map((f) => <option key={f} value={f}>{f}</option>)}
        </select>
        <span className="sep" />
        <div className="seg" title="View" role="group" aria-label="View">
          {(['realistic', 'stitches', 'needles'] as ViewMode[]).map((m) => (
            <button key={m} aria-pressed={mode === m} onClick={() => setMode(m)}>
              {m === 'realistic' ? 'Realistic' : m === 'stitches' ? 'Stitches' : 'Needles'}
            </button>
          ))}
        </div>
        <span className="sep" />
        {narrowToolbar ? (
          <span style={{ position: 'relative' }}>
            <button className="btn" aria-expanded={overlayMenu} onClick={() => setOverlayMenu(!overlayMenu)}>Overlays ▾</button>
            {overlayMenu && <div className="menu" style={{ left: 0, right: 'auto' }}>{overlayButtons}</div>}
          </span>
        ) : overlayButtons}
        <span className="spacer" />
        <button className="btn" disabled title="Editing comes in Phase 2">Open in editor</button>
        <button className="btn primary" disabled title="Production sheet comes in the next update">Production sheet</button>
      </div>
      {message && (
        <div className="banner" role="alert">{message}<span className="spacer" />
          <button className="btn ghost" onClick={() => setMessage(null)}>Dismiss</button></div>
      )}
      <div className="body">
        <LeftPanel view={view} currentStop={st.stop[player.pos] ?? 0} onSaveStop={saveStop} />
        <main className="centre">
          <CanvasView st={st} colors={colors} view={vp} onSize={onSize} onFit={doFit}
                      onView={(v, byUser) => { setVp(v); if (byUser && player.playing) setFollow(false); }}
                      mode={mode} overlays={overlays} theme={theme} pos={player.pos} showRestFaded={faded}
                      alerts={view.alerts} selectedAlert={selected} onPickAlert={selectAlert}
                      onPick={(i) => { if (i !== null) dispatch({ kind: 'goto', pos: i }); }}
                      headIntervalMm={profile?.headIntervalMm ?? null} heat={heat} />
          <PlayerBar view={view} st={st} player={player} dispatch={dispatch}
                     follow={follow} setFollow={setFollow} faded={faded} setFaded={setFaded}
                     stopAtColour={stopAtColour} setStopAtColour={setStopAtColour}
                     stopAtAlerts={stopAtAlerts} setStopAtAlerts={setStopAtAlerts}
                     sewnSeconds={sewn} totalSeconds={total} gotoRef={gotoRef} />
        </main>
        <RightPanel view={view} st={st} pos={player.pos} selected={selected} onSelect={selectAlert} />
      </div>
    </div>
  );
}
