import { useEffect, useRef, useState, type PointerEvent, type WheelEvent } from 'react';
import { draw, type Overlays, type ViewMode } from '../lib/render';
import { EVENT_NAMES, lengthMm, nearestStitch, type Stitches } from '../lib/stitches';
import type { Tokens } from '../lib/theme';
import type { Alert } from '../lib/types';
import { pan, rulerTicks, toDesign, zoomAt, type Viewport } from '../lib/viewport';

export interface CanvasViewProps {
  st: Stitches;
  colors: string[];
  view: Viewport;
  onView: (v: Viewport, byUser: boolean) => void;
  onFit: () => void;
  onSize: (w: number, h: number) => void;
  mode: ViewMode;
  overlays: Overlays;
  theme: Tokens;
  pos: number;
  showRestFaded: boolean;
  alerts: Alert[];
  selectedAlert: number | null;
  onPickAlert: (i: number) => void;
  onPick: (eventIndex: number | null) => void;
  headIntervalMm: number | null;
  heat: Map<string, number> | null;
}

/** Pick radius in screen pixels (spec: nearest stitch point within 6 px). */
export const PICK_PX = 6;
const DRAG_PX = 3;

/** The design canvas with rulers, zoom, pan, picking and hover (spec: Centre: design; Picking a stitch). */
export function CanvasView(p: CanvasViewProps) {
  const stage = useRef<HTMLDivElement>(null);
  const canvas = useRef<HTMLCanvasElement>(null);
  const rulerH = useRef<HTMLCanvasElement>(null);
  const rulerV = useRef<HTMLCanvasElement>(null);
  const [size, setSize] = useState({ w: 800, h: 500 });
  const [cursor, setCursor] = useState<[number, number] | null>(null);
  const [hover, setHover] = useState<{ i: number; px: number; py: number } | null>(null);
  const drag = useRef<{ x: number; y: number; moved: boolean } | null>(null);

  useEffect(() => {
    const el = stage.current;
    if (!el) return;
    const ro = new ResizeObserver(() => {
      const w = Math.max(1, Math.floor(el.clientWidth));
      const h = Math.max(1, Math.floor(el.clientHeight));
      setSize({ w, h });
      p.onSize(w, h);
    });
    ro.observe(el);
    return () => ro.disconnect();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  // draw the design
  useEffect(() => {
    const c = canvas.current;
    const ctx = c?.getContext('2d');
    if (!c || !ctx) return;
    const dpr = window.devicePixelRatio || 1;
    c.width = size.w * dpr;
    c.height = size.h * dpr;
    c.style.width = `${size.w}px`;
    c.style.height = `${size.h}px`;
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    draw(ctx, {
      st: p.st, colors: p.colors, view: p.view, width: size.w, height: size.h, mode: p.mode, overlays: p.overlays,
      theme: { canvas: p.theme.canvas, gridLine: p.theme.gridLine, axis: p.theme.axis, jump: p.theme.jump,
        accent: p.theme.accent, errMark: p.theme.errMark, warnMark: p.theme.warnMark, text: p.theme.text },
      pos: p.pos, showRestFaded: p.showRestFaded, alerts: p.alerts, selectedAlert: p.selectedAlert,
      headIntervalMm: p.headIntervalMm, heat: p.heat,
    });
  }, [p.st, p.colors, p.view, size, p.mode, p.overlays, p.theme, p.pos, p.showRestFaded, p.alerts, p.selectedAlert,
    p.headIntervalMm, p.heat]);

  // rulers
  useEffect(() => {
    drawRuler(rulerH.current, size.w, 20, p.view.left, p.view.scale, false, p.theme);
    drawRuler(rulerV.current, 20, size.h, p.view.top, p.view.scale, true, p.theme);
  }, [size, p.view, p.theme]);

  const local = (e: { clientX: number; clientY: number }): [number, number] => {
    const r = canvas.current!.getBoundingClientRect();
    return [e.clientX - r.left, e.clientY - r.top];
  };

  const onWheel = (e: WheelEvent) => {
    const [x, y] = local(e);
    p.onView(zoomAt(p.view, e.deltaY < 0 ? 1.2 : 1 / 1.2, x, y), true);
  };

  const onDown = (e: PointerEvent) => {
    drag.current = { x: e.clientX, y: e.clientY, moved: false };
    (e.target as Element).setPointerCapture?.(e.pointerId);
  };

  const onMove = (e: PointerEvent) => {
    const [x, y] = local(e);
    const [dx, dy] = toDesign(p.view, x, y);
    setCursor([dx, dy]);
    const d = drag.current;
    if (d) {
      const mx = e.clientX - d.x;
      const my = e.clientY - d.y;
      if (d.moved || Math.hypot(mx, my) > DRAG_PX) {
        d.moved = true;
        d.x = e.clientX;
        d.y = e.clientY;
        p.onView(pan(p.view, mx, my), true);
        setHover(null);
      }
      return;
    }
    const i = nearestStitch(p.st, dx * 10, dy * 10, (PICK_PX / p.view.scale) * 10, p.pos);
    setHover(i >= 0 ? { i, px: x, py: y } : null);
  };

  const onUp = (e: PointerEvent) => {
    const d = drag.current;
    drag.current = null;
    if (d && !d.moved) {
      const [x, y] = local(e);
      // an alert ring under the pointer wins
      const ring = p.overlays.alerts ? p.alerts.findIndex((a) => a.firstNumber > 0
        && Math.hypot((a.xMm - p.view.left) * p.view.scale - x, (a.yMm - p.view.top) * p.view.scale - y) <= 12) : -1;
      if (ring >= 0) {
        p.onPickAlert(ring);
        return;
      }
      const [dx, dy] = toDesign(p.view, x, y);
      const i = nearestStitch(p.st, dx * 10, dy * 10, (PICK_PX / p.view.scale) * 10, p.pos);
      p.onPick(i >= 0 ? i : null);
    }
  };

  return (
    <div className="canvas-wrap" style={{ flexDirection: 'column' }}>
      <div className="ruler-h">
        <div className="ruler-corner" />
        <div className="ruler"><canvas ref={rulerH} /></div>
      </div>
      <div className="canvas-wrap">
        <div className="ruler-v"><canvas ref={rulerV} /></div>
        <div className="stage" ref={stage}>
          <canvas ref={canvas} data-testid="design-canvas" onWheel={onWheel} onPointerDown={onDown}
                  onPointerMove={onMove} onPointerUp={onUp} onPointerLeave={() => { setHover(null); setCursor(null); }} />
          <div className="chip" style={{ left: 8, top: 8 }}>
            <span><span style={{ color: p.theme.errMark }}>◯</span> Error</span>
            <span><span style={{ color: p.theme.warnMark }}>◯</span> Warning</span>
            <span><span style={{ color: p.theme.jump }}>┄</span> Jump</span>
            <span><span style={{ color: p.theme.accent }}>●</span> Needle</span>
          </div>
          {cursor && (
            <div className="chip mono" style={{ left: 8, bottom: 8, height: 24 }}>
              X {cursor[0].toFixed(1)} Y {cursor[1].toFixed(1)} mm
            </div>
          )}
          <div className="chip" style={{ right: 8, bottom: 8, padding: 0, gap: 0 }}>
            <button className="btn ghost icon" aria-label="Zoom out" title="Zoom out"
                    onClick={() => p.onView(zoomAt(p.view, 1 / 1.5, size.w / 2, size.h / 2), true)}>−</button>
            <span style={{ minWidth: 48, textAlign: 'center', color: p.theme.text }} data-testid="zoom">
              {zoomLabel(p.view.scale)}
            </span>
            <button className="btn ghost icon" aria-label="Zoom in" title="Zoom in"
                    onClick={() => p.onView(zoomAt(p.view, 1.5, size.w / 2, size.h / 2), true)}>+</button>
            <button className="btn ghost" style={{ borderLeft: `1px solid ${p.theme.border}`, borderRadius: 0 }}
                    onClick={p.onFit} title="Fit the design">Fit</button>
          </div>
          {hover && (
            <div className="tooltip" style={{ left: hover.px + 12, top: hover.py + 12 }}>
              {EVENT_NAMES[p.st.type[hover.i]]} #{(hover.i + 1).toLocaleString('en-IN')} · {lengthMm(p.st, hover.i).toFixed(2)} mm
            </div>
          )}
        </div>
      </div>
    </div>
  );
}

/** Zoom shown as screen pixels per mm relative to 3.78 px/mm (1:1 on a 96-dpi screen). */
export function zoomLabel(scale: number): string {
  return `${Math.round((scale / 3.7795) * 100)}%`;
}

function drawRuler(c: HTMLCanvasElement | null, w: number, h: number, start: number, scale: number, vertical: boolean,
                   t: Tokens): void {
  const ctx = c?.getContext('2d');
  if (!c || !ctx) return;
  const dpr = window.devicePixelRatio || 1;
  c.width = w * dpr;
  c.height = h * dpr;
  c.style.width = `${w}px`;
  c.style.height = `${h}px`;
  ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
  ctx.clearRect(0, 0, w, h);
  ctx.font = '11px Inter, system-ui, sans-serif';
  ctx.fillStyle = t.muted;
  const length = vertical ? h : w;
  const across = vertical ? w : h;
  let lastLabelEnd = -Infinity;
  for (const tick of rulerTicks(start, length, scale)) {
    const len = tick.size === 'label' ? across : tick.size === 'mid' ? 8 : 4;
    ctx.fillStyle = tick.size === 'label' ? t.muted : t.border;
    const p = Math.round(tick.pos) + 0.5;
    if (vertical) ctx.fillRect(across - len, p, len, 1);
    else ctx.fillRect(p, across - len, 1, len);
    if (tick.size === 'label') {
      const text = String(tick.mm);
      const tw = ctx.measureText(text).width;
      if (tick.pos < lastLabelEnd + 4) continue; // labels never overlap (spec)
      lastLabelEnd = tick.pos + tw + 3;
      ctx.fillStyle = t.muted;
      if (vertical) {
        ctx.save();
        ctx.translate(12, p + 3);
        ctx.rotate(-Math.PI / 2);
        ctx.fillText(text, -tw, 0);
        ctx.restore();
      } else {
        ctx.fillText(text, p + 3, 11);
      }
    }
  }
}
