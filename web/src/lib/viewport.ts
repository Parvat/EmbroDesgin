// Screen <-> design coordinates, zoom and the grid/ruler steps (spec: Centre: design).
// Design units are 0.1 mm; the view keeps a scale in pixels per mm and the design point at the screen origin.

export interface Viewport {
  /** Pixels per mm. */
  scale: number;
  /** Design x (mm) shown at the left edge. */
  left: number;
  /** Design y (mm) shown at the top edge. */
  top: number;
}

export const MIN_SCALE = 0.2;
export const MAX_SCALE = 200;

export const toScreen = (v: Viewport, xMm: number, yMm: number): [number, number] =>
  [(xMm - v.left) * v.scale, (yMm - v.top) * v.scale];

export const toDesign = (v: Viewport, px: number, py: number): [number, number] =>
  [px / v.scale + v.left, py / v.scale + v.top];

/** Whole design in view with a margin; bounds in 0.1 mm. */
export function fit(bounds: [number, number, number, number], width: number, height: number, margin = 40): Viewport {
  const w = Math.max((bounds[2] - bounds[0]) / 10, 1);
  const h = Math.max((bounds[3] - bounds[1]) / 10, 1);
  const scale = clamp(Math.min((width - 2 * margin) / w, (height - 2 * margin) / h), MIN_SCALE, MAX_SCALE);
  const cx = (bounds[0] + bounds[2]) / 20;
  const cy = (bounds[1] + bounds[3]) / 20;
  return { scale, left: cx - width / 2 / scale, top: cy - height / 2 / scale };
}

/** Zoom by factor keeping the design point under (px, py) fixed. */
export function zoomAt(v: Viewport, factor: number, px: number, py: number): Viewport {
  const scale = clamp(v.scale * factor, MIN_SCALE, MAX_SCALE);
  const [dx, dy] = toDesign(v, px, py);
  return { scale, left: dx - px / scale, top: dy - py / scale };
}

/** Centre the view on a design point (mm), optionally at a new scale. */
export function centreOn(v: Viewport, xMm: number, yMm: number, width: number, height: number, scale = v.scale): Viewport {
  const s = clamp(scale, MIN_SCALE, MAX_SCALE);
  return { scale: s, left: xMm - width / 2 / s, top: yMm - height / 2 / s };
}

export const pan = (v: Viewport, dxPx: number, dyPx: number): Viewport =>
  ({ ...v, left: v.left - dxPx / v.scale, top: v.top - dyPx / v.scale });

/** Grid steps in mm, smallest first (spec: 5, 10, 20, 50, 100 mm; default 20). */
export const GRID_STEPS = [5, 10, 20, 50, 100, 200, 500];
export const MIN_GRID_PX = 40;

/** Smallest step whose lines are at least 40 px apart on screen. */
export function gridStep(scale: number): number {
  for (const s of GRID_STEPS) {
    if (s * scale >= MIN_GRID_PX) return s;
  }
  return GRID_STEPS[GRID_STEPS.length - 1];
}

export interface Tick {
  /** Screen position along the ruler, px. */
  pos: number;
  /** mm value. */
  mm: number;
  /** 'label' every 2 grid steps, 'mid' at every grid step, 'short' at half steps. */
  size: 'label' | 'mid' | 'short';
}

/** Ruler ticks for a ruler showing design values from `start` mm over `lengthPx` pixels. */
export function rulerTicks(start: number, lengthPx: number, scale: number): Tick[] {
  const step = gridStep(scale);
  const half = step / 2;
  const first = Math.floor(start / half) * half;
  const end = start + lengthPx / scale;
  const ticks: Tick[] = [];
  for (let mm = first; mm <= end; mm += half) {
    const rounded = Math.round(mm * 1000) / 1000;
    const pos = (rounded - start) * scale;
    if (pos < 0) continue;
    const onStep = isMultiple(rounded, step);
    const size = isMultiple(rounded, step * 2) ? 'label' : onStep ? 'mid' : 'short';
    ticks.push({ pos, mm: rounded, size });
  }
  return ticks;
}

function isMultiple(v: number, step: number): boolean {
  const r = Math.abs(v / step - Math.round(v / step));
  return r < 1e-6;
}

export function clamp(v: number, lo: number, hi: number): number {
  return Math.min(hi, Math.max(lo, v));
}
