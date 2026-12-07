// Draws the design on a canvas (spec: Centre: design; What the canvas shows while playing).

import { EventType, type Stitches } from './stitches';
import type { Alert } from './types';
import { gridStep, toScreen, type Viewport } from './viewport';

export type ViewMode = 'realistic' | 'stitches' | 'needles';

export interface Overlays {
  grid: boolean;
  jumps: boolean;
  alerts: boolean;
  heatmap: boolean;
  headInterval: boolean;
}

export interface Theme {
  canvas: string;
  gridLine: string;
  axis: string;
  jump: string;
  accent: string;
  errMark: string;
  warnMark: string;
  text: string;
}

export interface RenderInput {
  st: Stitches;
  colors: string[];
  view: Viewport;
  width: number;
  height: number;
  mode: ViewMode;
  overlays: Overlays;
  theme: Theme;
  /** Current player position (event index). */
  pos: number;
  showRestFaded: boolean;
  alerts: Alert[];
  selectedAlert: number | null;
  headIntervalMm: number | null;
  /** Needle hits per 1 mm cell, for the heatmap; computed once per file. */
  heat: Map<string, number> | null;
}

/** Thread width in the realistic view, mm. */
export const THREAD_MM = 0.4;
/** Sequin drawn as a ring of this diameter, mm. */
export const SEQUIN_MM = 3;

export function draw(ctx: CanvasRenderingContext2D, r: RenderInput): void {
  const { view: v, width, height, theme } = r;
  ctx.fillStyle = theme.canvas;
  ctx.fillRect(0, 0, width, height);

  if (r.overlays.grid) drawGrid(ctx, r);

  if (r.overlays.heatmap && r.heat) drawHeat(ctx, r);

  if (r.showRestFaded && r.pos < r.st.count - 1) {
    ctx.globalAlpha = 0.18;
    drawEvents(ctx, r, r.pos + 1, r.st.count - 1);
    ctx.globalAlpha = 1;
  }
  drawEvents(ctx, r, 0, r.pos);

  if (r.overlays.headInterval && r.headIntervalMm) {
    const left = r.st.bounds[0] / 10;
    ctx.setLineDash([6, 4]);
    ctx.strokeStyle = theme.accent;
    ctx.lineWidth = 1;
    for (const x of [left, left + r.headIntervalMm]) {
      const [sx] = toScreen(v, x, 0);
      ctx.beginPath();
      ctx.moveTo(Math.round(sx) + 0.5, 0);
      ctx.lineTo(Math.round(sx) + 0.5, height);
      ctx.stroke();
    }
    ctx.setLineDash([]);
  }

  if (r.overlays.alerts) {
    r.alerts.forEach((a, i) => {
      if (a.firstNumber <= 0) return;
      const [sx, sy] = toScreen(v, a.xMm, a.yMm);
      ctx.strokeStyle = a.severity === 'ERROR' ? theme.errMark : theme.warnMark;
      ctx.lineWidth = i === r.selectedAlert ? 3 : 2;
      ctx.beginPath();
      ctx.arc(sx, sy, i === r.selectedAlert ? 14 : 10, 0, Math.PI * 2);
      ctx.stroke();
    });
  }

  // needle position
  if (r.st.count > 0) {
    const [nx, ny] = toScreen(v, r.st.x[r.pos] / 10, r.st.y[r.pos] / 10);
    ctx.fillStyle = theme.accent;
    ctx.strokeStyle = theme.canvas;
    ctx.lineWidth = 1.5;
    ctx.beginPath();
    ctx.arc(nx, ny, 5, 0, Math.PI * 2);
    ctx.fill();
    ctx.stroke();
  }
}

function drawEvents(ctx: CanvasRenderingContext2D, r: RenderInput, from: number, to: number): void {
  const { st, view: v, mode, colors } = r;
  const lineWidth = mode === 'realistic' ? Math.max(1, THREAD_MM * v.scale) : 1;
  ctx.lineCap = 'round';
  ctx.lineJoin = 'round';
  let path = false;
  let stop = -1;
  const flush = () => {
    if (path) ctx.stroke();
    path = false;
  };
  for (let i = Math.max(0, from); i <= to && i < st.count; i++) {
    const t = st.type[i];
    const [fx, fy] = i === 0 ? [0, 0] : [st.x[i - 1], st.y[i - 1]];
    const [ax, ay] = toScreen(v, fx / 10, fy / 10);
    const [bx, by] = toScreen(v, st.x[i] / 10, st.y[i] / 10);
    if (t === EventType.STITCH) {
      if (mode === 'needles') {
        ctx.fillStyle = colors[st.stop[i]] ?? '#888';
        ctx.fillRect(bx - 1.5, by - 1.5, 3, 3);
        continue;
      }
      if (st.stop[i] !== stop || !path) {
        flush();
        stop = st.stop[i];
        ctx.strokeStyle = colors[stop] ?? '#888';
        ctx.lineWidth = lineWidth;
        ctx.beginPath();
        ctx.moveTo(ax, ay);
        path = true;
      }
      ctx.lineTo(bx, by);
    } else if (t === EventType.JUMP || t === EventType.TRIM) {
      flush();
      if (r.overlays.jumps) {
        ctx.strokeStyle = r.theme.jump;
        ctx.lineWidth = 1;
        ctx.setLineDash(t === EventType.TRIM ? [2, 4] : [5, 3]);
        ctx.beginPath();
        ctx.moveTo(ax, ay);
        ctx.lineTo(bx, by);
        ctx.stroke();
        ctx.setLineDash([]);
      }
    } else if (t === EventType.SEQUIN_A || t === EventType.SEQUIN_B) {
      flush();
      ctx.strokeStyle = colors[st.stop[i]] ?? '#ccc';
      ctx.lineWidth = 1.5;
      ctx.beginPath();
      ctx.arc(bx, by, Math.max(2, (SEQUIN_MM / 2) * v.scale), 0, Math.PI * 2);
      ctx.stroke();
    } else {
      flush();
    }
  }
  flush();
}

function drawGrid(ctx: CanvasRenderingContext2D, r: RenderInput): void {
  const { view: v, width, height, theme } = r;
  const step = gridStep(v.scale);
  ctx.strokeStyle = theme.gridLine;
  ctx.lineWidth = 1;
  ctx.beginPath();
  const x0 = Math.floor(v.left / step) * step;
  for (let x = x0; (x - v.left) * v.scale <= width; x += step) {
    const sx = Math.round((x - v.left) * v.scale) + 0.5;
    ctx.moveTo(sx, 0);
    ctx.lineTo(sx, height);
  }
  const y0 = Math.floor(v.top / step) * step;
  for (let y = y0; (y - v.top) * v.scale <= height; y += step) {
    const sy = Math.round((y - v.top) * v.scale) + 0.5;
    ctx.moveTo(0, sy);
    ctx.lineTo(width, sy);
  }
  ctx.stroke();
  // axes through the start point
  const [ox, oy] = toScreen(v, 0, 0);
  ctx.strokeStyle = theme.axis;
  ctx.beginPath();
  ctx.moveTo(Math.round(ox) + 0.5, 0);
  ctx.lineTo(Math.round(ox) + 0.5, height);
  ctx.moveTo(0, Math.round(oy) + 0.5);
  ctx.lineTo(width, Math.round(oy) + 0.5);
  ctx.stroke();
}

function drawHeat(ctx: CanvasRenderingContext2D, r: RenderInput): void {
  const { view: v } = r;
  for (const [key, n] of r.heat!) {
    if (n <= 4) continue;
    const [cx, cy] = key.split(',').map(Number);
    const [sx, sy] = toScreen(v, cx, cy);
    ctx.fillStyle = heatColour(n);
    ctx.fillRect(sx, sy, Math.max(1, v.scale), Math.max(1, v.scale));
  }
}

/** Colour of a 1 mm cell with n needle hits: yellow at 5, red above 12. */
export function heatColour(n: number): string {
  if (n > 12) return 'rgba(220,38,38,0.65)';
  if (n > 8) return 'rgba(234,88,12,0.55)';
  return 'rgba(234,179,8,0.4)';
}

/** Needle hits per 1 mm cell; key "xMm,yMm" of the cell's corner. */
export function heatGrid(st: Stitches): Map<string, number> {
  const m = new Map<string, number>();
  for (let i = 0; i < st.count; i++) {
    if (st.type[i] !== EventType.STITCH) continue;
    const key = `${Math.floor(st.x[i] / 10)},${Math.floor(st.y[i] / 10)}`;
    m.set(key, (m.get(key) ?? 0) + 1);
  }
  return m;
}
