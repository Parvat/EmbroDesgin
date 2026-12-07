// Decodes the server's compact stitch format (FileService.stitches):
// "EMB1", int32 count, then 12 bytes per event: int32 x, int32 y (0.1 mm, y down),
// byte event type, byte detected stitch type, int16 colour stop. Little-endian.

export const EventType = { STITCH: 0, JUMP: 1, TRIM: 2, COLOR_CHANGE: 3, SEQUIN_A: 4, SEQUIN_B: 5, END: 6 } as const;
export const StitchType = { SATIN: 0, FILL: 1, RUN: 2, TIE: 3, NONE: 4 } as const;

export const EVENT_NAMES = ['Stitch', 'Jump', 'Trim', 'Colour change', 'Sequin A', 'Sequin B', 'End'];
export const STITCH_TYPE_NAMES = ['Satin', 'Fill', 'Running', 'Tie', '—'];

export interface Stitches {
  count: number;
  x: Int32Array;
  y: Int32Array;
  type: Uint8Array;
  kind: Uint8Array;
  stop: Uint16Array;
  /** Bounds of every event, 0.1 mm: minX, minY, maxX, maxY (all 0 when empty). */
  bounds: [number, number, number, number];
}

export function decodeStitches(buf: ArrayBuffer): Stitches {
  const v = new DataView(buf);
  const magic = String.fromCharCode(v.getUint8(0), v.getUint8(1), v.getUint8(2), v.getUint8(3));
  if (magic !== 'EMB1') throw new Error('Unknown stitch data');
  const count = v.getInt32(4, true);
  const s: Stitches = {
    count,
    x: new Int32Array(count),
    y: new Int32Array(count),
    type: new Uint8Array(count),
    kind: new Uint8Array(count),
    stop: new Uint16Array(count),
    bounds: [0, 0, 0, 0],
  };
  let minX = Infinity, minY = Infinity, maxX = -Infinity, maxY = -Infinity;
  for (let i = 0, o = 8; i < count; i++, o += 12) {
    s.x[i] = v.getInt32(o, true);
    s.y[i] = v.getInt32(o + 4, true);
    s.type[i] = v.getUint8(o + 8);
    s.kind[i] = v.getUint8(o + 9);
    s.stop[i] = v.getUint16(o + 10, true);
    const t = s.type[i];
    if (t === EventType.STITCH || t === EventType.SEQUIN_A || t === EventType.SEQUIN_B) {
      minX = Math.min(minX, s.x[i]); maxX = Math.max(maxX, s.x[i]);
      minY = Math.min(minY, s.y[i]); maxY = Math.max(maxY, s.y[i]);
    }
  }
  s.bounds = minX === Infinity ? [0, 0, 0, 0] : [minX, minY, maxX, maxY];
  return s;
}

/** Position before event i (the end of event i-1, or the start point). */
export function fromPoint(s: Stitches, i: number): [number, number] {
  return i <= 0 ? [0, 0] : [s.x[i - 1], s.y[i - 1]];
}

/** Length of event i in mm. */
export function lengthMm(s: Stitches, i: number): number {
  const [fx, fy] = fromPoint(s, i);
  return Math.hypot(s.x[i] - fx, s.y[i] - fy) / 10;
}

/** Index of the first event of each colour stop. */
export function stopStarts(s: Stitches): number[] {
  const starts = [0];
  for (let i = 0; i < s.count; i++) {
    if (s.type[i] === EventType.COLOR_CHANGE) starts.push(i + 1);
  }
  return starts;
}

/** Stitches sewn since the last trim (or the start), up to and including event i. */
export function sinceLastTrim(s: Stitches, i: number): number {
  let n = 0;
  for (let k = i; k >= 0; k--) {
    if (s.type[k] === EventType.TRIM) break;
    if (s.type[k] === EventType.STITCH) n++;
  }
  return n;
}

/** Nearest needle-down stitch to (x, y) in 0.1 mm within maxDist, or -1. */
export function nearestStitch(s: Stitches, x: number, y: number, maxDist: number, upTo = s.count - 1): number {
  let best = -1;
  let bestD = maxDist;
  for (let i = 0; i <= upTo && i < s.count; i++) {
    if (s.type[i] !== EventType.STITCH) continue;
    const d = Math.hypot(s.x[i] - x, s.y[i] - y);
    if (d <= bestD) {
      bestD = d;
      best = i;
    }
  }
  return best;
}
