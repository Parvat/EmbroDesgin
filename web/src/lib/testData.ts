// Builds stitch buffers in the server's format for tests.
import type { FileView } from './types';

export type Ev = [x: number, y: number, type: number, stop?: number, kind?: number];

export function buffer(events: Ev[]): ArrayBuffer {
  const b = new ArrayBuffer(8 + events.length * 12);
  const v = new DataView(b);
  'EMB1'.split('').forEach((c, i) => v.setUint8(i, c.charCodeAt(0)));
  v.setInt32(4, events.length, true);
  events.forEach(([x, y, t, stop = 0, kind = 2], i) => {
    const o = 8 + i * 12;
    v.setInt32(o, x, true);
    v.setInt32(o + 4, y, true);
    v.setUint8(o + 8, t);
    v.setUint8(o + 9, kind);
    v.setUint16(o + 10, stop, true);
  });
  return b;
}

/** 0 stitch 3 mm, stitch, trim, stitch, colour change, stitch, stitch, end. */
export const SAMPLE: Ev[] = [
  [30, 0, 0], [60, 0, 0], [300, 0, 2], [330, 0, 0], [330, 0, 3], [360, 0, 0, 1], [360, 30, 0, 1], [360, 30, 6, 1],
];

export const VIEW: FileView = {
  id: '11111111-1111-1111-1111-111111111111', name: 'border.dst', uploadedAt: '2026-12-07T10:00:00Z', sizeBytes: 600,
  profileId: null, profileName: null, fabric: null, result: 'FAIL', errors: 1, warnings: 1, passed: 8,
  summary: { widthMm: 36, heightMm: 3, stitches: 5, colors: 2, colorChanges: 1, trims: 1, jumps: 0, sequins: 0,
    averageStitchMm: 3, longestStitchMm: 3, satinShare: 0, fillShare: 0, runShare: 1, sewingSeconds: 0.35,
    sequinSeconds: 0, colorStopSeconds: 10, trimSeconds: 8, startOffsetMm: 18 },
  speeds: { stitchesPerMinute: 850, sequinsPerMinute: 600, colorChangeSeconds: 10, trimSeconds: 8 },
  events: SAMPLE.length,
  stops: [
    { index: 0, color: '#C89B3C', name: 'Colour 1', guessed: true, sequin: false, empty: false, stitches: 3, sequinDrops: 0, trims: 1 },
    { index: 1, color: '#2F6B35', name: 'Colour 2', guessed: true, sequin: false, empty: false, stitches: 2, sequinDrops: 0, trims: 0 },
  ],
  alerts: [
    { check: 'C9', severity: 'ERROR', title: 'Untrimmed jump 10.0 mm', where: '#4 · colour 1', why: 'Loose thread lies on the fabric.',
      firstNumber: 4, lastNumber: 4, count: 1, measured: 10, limit: 7, xMm: 33, yMm: 0 },
    { check: 'C7', severity: 'WARNING', title: 'Long stitch 7.1 mm', where: '#7 · colour 2', why: 'Snags and loops.',
      firstNumber: 7, lastNumber: 7, count: 1, measured: 7.1, limit: 7, xMm: 36, yMm: 3 },
    { check: 'C2', severity: 'WARNING', title: "Header doesn't match the stitches", where: '', why: 'Some controllers…',
      firstNumber: 0, lastNumber: 0, count: 1, measured: 0, limit: 0, xMm: 0, yMm: 0 },
  ],
  statuses: [
    { check: 'C1', state: 'PASSED', summary: 'File reads cleanly (8 records)' },
    { check: 'C3', state: 'NOT_RUN', summary: 'Needs machine profile' },
    { check: 'C7', state: 'ALERTS', summary: 'Longest stitch 7.1 mm (limit 7)' },
  ],
};
