// Stitch-out player state (spec: Stitch-out player and stitch details).
// Positions are event indexes, 0-based; the user sees index + 1 as the stitch number.

import { EventType, stopStarts, type Stitches } from './stitches';
import type { Speeds } from './types';

export const SPEEDS = [1, 2, 4, 8, 16, 64];
/** 1× = 10 stitches a second. */
export const STITCHES_PER_SECOND_AT_1X = 10;

export interface PlayerState {
  pos: number;
  playing: boolean;
  speed: number;
  /** Fractional progress carried between animation frames. */
  carry: number;
}

export const initialPlayer = (count: number): PlayerState =>
  ({ pos: Math.max(0, count - 1), playing: false, speed: 8, carry: 0 });

export const clampPos = (pos: number, count: number) => Math.max(0, Math.min(count - 1, pos));

export type PlayerAction =
  | { kind: 'restart' }
  | { kind: 'step'; by: number }
  | { kind: 'goto'; pos: number }
  | { kind: 'prevColour' }
  | { kind: 'nextColour' }
  | { kind: 'toggle' }
  | { kind: 'pause' }
  | { kind: 'speed'; dir: 1 | -1 }
  | { kind: 'setSpeed'; speed: number }
  | { kind: 'tick'; seconds: number; stopAtColour: boolean; stopAt: Set<number> };

export function playerReducer(s: PlayerState, a: PlayerAction, st: Stitches): PlayerState {
  const n = st.count;
  switch (a.kind) {
    case 'restart':
      return { ...s, pos: 0, playing: false, carry: 0 };
    case 'step':
      return { ...s, pos: clampPos(s.pos + a.by, n), playing: false, carry: 0 };
    case 'goto':
      return { ...s, pos: clampPos(a.pos, n), carry: 0 };
    case 'prevColour': {
      const starts = stopStarts(st);
      let target = 0;
      for (const b of starts) if (b < s.pos) target = b;
      return { ...s, pos: clampPos(target, n), playing: false, carry: 0 };
    }
    case 'nextColour': {
      const next = stopStarts(st).find((b) => b > s.pos);
      return { ...s, pos: clampPos(next ?? n - 1, n), playing: false, carry: 0 };
    }
    case 'toggle':
      if (s.playing) return { ...s, playing: false, carry: 0 };
      // Play again from stitch 1 when at the end (spec).
      return { ...s, playing: true, pos: s.pos >= n - 1 ? 0 : s.pos, carry: 0 };
    case 'pause':
      return { ...s, playing: false, carry: 0 };
    case 'speed': {
      const i = SPEEDS.indexOf(s.speed);
      return { ...s, speed: SPEEDS[Math.max(0, Math.min(SPEEDS.length - 1, i + a.dir))] };
    }
    case 'setSpeed':
      return SPEEDS.includes(a.speed) ? { ...s, speed: a.speed } : s;
    case 'tick': {
      if (!s.playing) return s;
      const total = s.carry + a.seconds * s.speed * STITCHES_PER_SECOND_AT_1X;
      const steps = Math.floor(total);
      let pos = s.pos;
      for (let k = 0; k < steps; k++) {
        if (pos >= n - 1) return { ...s, pos: n - 1, playing: false, carry: 0 };
        pos++;
        if ((a.stopAtColour && st.type[pos] === EventType.COLOR_CHANGE) || a.stopAt.has(pos)) {
          return { ...s, pos, playing: false, carry: 0 };
        }
      }
      return { ...s, pos, carry: total - steps };
    }
  }
}

/** Seconds sewn up to and including event pos, with the same formula as the run time (spec). */
export function secondsUpTo(st: Stitches, pos: number, speeds: Speeds): number {
  let stitches = 0, sequins = 0, colours = 0, trims = 0;
  for (let i = 0; i <= pos && i < st.count; i++) {
    const t = st.type[i];
    if (t === EventType.STITCH) stitches++;
    else if (t === EventType.SEQUIN_A || t === EventType.SEQUIN_B) sequins++;
    else if (t === EventType.COLOR_CHANGE) colours++;
    else if (t === EventType.TRIM) trims++;
  }
  return stitches * 60 / speeds.stitchesPerMinute + sequins * 60 / speeds.sequinsPerMinute
    + colours * speeds.colorChangeSeconds + trims * speeds.trimSeconds;
}

export function formatDuration(seconds: number): string {
  const s = Math.max(0, Math.round(seconds));
  const h = Math.floor(s / 3600);
  const m = Math.floor((s % 3600) / 60);
  const sec = s % 60;
  if (h > 0) return `${h} h ${String(m).padStart(2, '0')} min`;
  if (m > 0) return `${m} min ${String(sec).padStart(2, '0')} s`;
  return `${sec} s`;
}
