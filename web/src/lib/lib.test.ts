import { xsrfToken, api, ApiError } from './api';
import { formatDuration, initialPlayer, playerReducer, secondsUpTo, SPEEDS } from './player';
import { draw, heatColour, heatGrid, type RenderInput } from './render';
import { decodeStitches, fromPoint, lengthMm, nearestStitch, sinceLastTrim, stopStarts } from './stitches';
import { buffer, SAMPLE, VIEW } from './testData';
import { centreOn, fit, gridStep, pan, rulerTicks, toDesign, toScreen, zoomAt } from './viewport';
import { route } from '../App';

const st = decodeStitches(buffer(SAMPLE));

describe('stitch data (server compact format)', () => {
  it('decodes every field', () => {
    expect(st.count).toBe(8);
    expect(st.x[2]).toBe(300);
    expect(st.type[2]).toBe(2);
    expect(st.stop[5]).toBe(1);
    expect(st.kind[0]).toBe(2);
  });
  it('bounds cover stitches, not trims or the start point', () => {
    expect(st.bounds).toEqual([30, 0, 360, 30]);
    expect(decodeStitches(buffer([])).bounds).toEqual([0, 0, 0, 0]);
  });
  it('refuses unknown data', () => {
    expect(() => decodeStitches(new ArrayBuffer(8))).toThrow('Unknown stitch data');
  });
  it('gives positions, lengths and stops', () => {
    expect(fromPoint(st, 0)).toEqual([0, 0]);
    expect(fromPoint(st, 1)).toEqual([30, 0]);
    expect(lengthMm(st, 1)).toBe(3);
    expect(stopStarts(st)).toEqual([0, 5]);
    expect(sinceLastTrim(st, 3)).toBe(1);
    expect(sinceLastTrim(st, 1)).toBe(2);
  });
  it('picks the nearest stitch within the radius and up to the player position', () => {
    expect(nearestStitch(st, 61, 2, 10)).toBe(1);
    expect(nearestStitch(st, 200, 200, 10)).toBe(-1);
    expect(nearestStitch(st, 360, 30, 10, 4)).toBe(-1);
    expect(nearestStitch(st, 300, 0, 10)).toBe(-1); // trims can't be picked
  });
});

describe('viewport (spec: zoom, grid and rulers)', () => {
  const v = { scale: 2, left: 10, top: 5 };
  it('screen and design coordinates are inverse', () => {
    const [sx, sy] = toScreen(v, 30, 25);
    expect([sx, sy]).toEqual([40, 40]);
    expect(toDesign(v, sx, sy)).toEqual([30, 25]);
  });
  it('fit centres the design with a margin', () => {
    const f = fit([0, 0, 1000, 500], 1080, 580);
    expect(f.scale).toBe(10);
    const [cx, cy] = toScreen(f, 50, 25);
    expect(cx).toBeCloseTo(540);
    expect(cy).toBeCloseTo(290);
  });
  it('zoom keeps the point under the cursor', () => {
    const z = zoomAt(v, 2, 100, 60);
    expect(toDesign(z, 100, 60)).toEqual(toDesign(v, 100, 60));
    expect(zoomAt(v, 1e9, 0, 0).scale).toBe(200);
  });
  it('pan and centre', () => {
    expect(pan(v, 20, 10)).toEqual({ scale: 2, left: 0, top: 0 });
    const c = centreOn(v, 100, 50, 400, 200, 4);
    expect(toScreen(c, 100, 50)).toEqual([200, 100]);
  });
  it('grid step is the smallest whose lines are at least 40 px apart (5, 10, 20, 50, 100 mm)', () => {
    expect(gridStep(2)).toBe(20);
    expect(gridStep(1.99)).toBe(50);
    expect(gridStep(0.4)).toBe(100);
    expect(gridStep(4)).toBe(10);
    expect(gridStep(8)).toBe(5);
  });
  it('rulers: numbers every 2 grid steps, medium ticks on steps, short at half steps', () => {
    const t = rulerTicks(0, 200, 2); // 20 mm grid
    expect(t.filter((k) => k.size === 'label').map((k) => k.mm)).toEqual([0, 40, 80]);
    expect(t.filter((k) => k.size === 'mid').map((k) => k.mm)).toEqual([20, 60, 100]);
    expect(t.filter((k) => k.size === 'short').map((k) => k.mm)).toEqual([10, 30, 50, 70, 90]);
  });
});

describe('player (spec: Player controls)', () => {
  const r = (s = initialPlayer(st.count), a: Parameters<typeof playerReducer>[1]) => playerReducer(s, a, st);
  it('opens at the last stitch, paused, at 8×', () => {
    expect(initialPlayer(8)).toEqual({ pos: 7, playing: false, speed: 8, carry: 0 });
  });
  it('restart, steps and go to stay inside the design', () => {
    expect(r(undefined, { kind: 'restart' }).pos).toBe(0);
    expect(r({ ...initialPlayer(8), pos: 2 }, { kind: 'step', by: -100 }).pos).toBe(0);
    expect(r({ ...initialPlayer(8), pos: 2 }, { kind: 'step', by: 1 }).pos).toBe(3);
    expect(r(undefined, { kind: 'goto', pos: 99 }).pos).toBe(7);
  });
  it('jumps between colours', () => {
    expect(r({ ...initialPlayer(8), pos: 2 }, { kind: 'nextColour' }).pos).toBe(5);
    expect(r({ ...initialPlayer(8), pos: 6 }, { kind: 'prevColour' }).pos).toBe(5);
    expect(r({ ...initialPlayer(8), pos: 5 }, { kind: 'prevColour' }).pos).toBe(0);
    expect(r({ ...initialPlayer(8), pos: 6 }, { kind: 'nextColour' }).pos).toBe(7);
  });
  it('play at the end starts again from stitch 1', () => {
    const p = r(undefined, { kind: 'toggle' });
    expect(p).toMatchObject({ playing: true, pos: 0 });
    expect(r(p, { kind: 'toggle' }).playing).toBe(false);
  });
  it('1× sews 10 stitches a second', () => {
    const p = { pos: 0, playing: true, speed: 1, carry: 0 };
    const t = r(p, { kind: 'tick', seconds: 0.25, stopAtColour: false, stopAt: new Set() });
    expect(t.pos).toBe(2);
    expect(t.carry).toBeCloseTo(0.5);
  });
  it('stops at the last stitch, at colour changes and at alerts when asked', () => {
    const p = { pos: 0, playing: true, speed: 64, carry: 0 };
    expect(r(p, { kind: 'tick', seconds: 1, stopAtColour: false, stopAt: new Set() })).toMatchObject({ pos: 7, playing: false });
    expect(r(p, { kind: 'tick', seconds: 1, stopAtColour: true, stopAt: new Set() })).toMatchObject({ pos: 4, playing: false });
    expect(r(p, { kind: 'tick', seconds: 1, stopAtColour: false, stopAt: new Set([3]) })).toMatchObject({ pos: 3, playing: false });
    expect(r({ ...p, playing: false }, { kind: 'tick', seconds: 1, stopAtColour: false, stopAt: new Set() }).pos).toBe(0);
  });
  it('speed steps through 1× to 64× and stops at the ends', () => {
    expect(SPEEDS).toEqual([1, 2, 4, 8, 16, 64]);
    expect(r(undefined, { kind: 'speed', dir: 1 }).speed).toBe(16);
    expect(r({ ...initialPlayer(8), speed: 64 }, { kind: 'speed', dir: 1 }).speed).toBe(64);
    expect(r({ ...initialPlayer(8), speed: 1 }, { kind: 'speed', dir: -1 }).speed).toBe(1);
    expect(r(undefined, { kind: 'setSpeed', speed: 3 }).speed).toBe(8);
    expect(r(undefined, { kind: 'setSpeed', speed: 2 }).speed).toBe(2);
    expect(r({ ...initialPlayer(8), playing: true }, { kind: 'pause' }).playing).toBe(false);
  });
  it('time sewn uses the run-time formula', () => {
    // stitches at 0, 1 and 3, the trim at 2, the colour change at 4
    expect(secondsUpTo(st, 4, VIEW.speeds)).toBeCloseTo(3 * 60 / 850 + 8 + 10);
    expect(formatDuration(42)).toBe('42 s');
    expect(formatDuration(125)).toBe('2 min 05 s');
    expect(formatDuration(3725)).toBe('1 h 02 min');
  });
});

describe('rendering', () => {
  it('heat colours by needle hits per 1 mm', () => {
    expect(heatColour(5)).toContain('234,179,8');
    expect(heatColour(9)).toContain('234,88,12');
    expect(heatColour(13)).toContain('220,38,38');
    const h = heatGrid(st);
    expect(h.get('36,0')).toBe(1);
    expect(h.get('3,0')).toBe(1);
  });
  it('draws without errors and rings each located alert', () => {
    const calls: string[] = [];
    const ctx = new Proxy({}, {
      get: (_t, k) => (k === 'canvas' ? {} : (...args: unknown[]) => { calls.push(String(k)); return args; }),
      set: () => true,
    }) as unknown as CanvasRenderingContext2D;
    const input: RenderInput = {
      st, colors: ['#f00', '#0f0'], view: { scale: 4, left: 0, top: -10 }, width: 400, height: 200, mode: 'realistic',
      overlays: { grid: true, jumps: true, alerts: true, heatmap: true, headInterval: true },
      theme: { canvas: '#000', gridLine: '#111', axis: '#222', jump: '#333', accent: '#00f', errMark: '#f00', warnMark: '#fa0', text: '#fff' },
      pos: 7, showRestFaded: true, alerts: VIEW.alerts, selectedAlert: 0, headIntervalMm: 300, heat: heatGrid(st),
    };
    draw(ctx, input);
    // 2 located alerts + needle dot
    expect(calls.filter((c) => c === 'arc').length).toBe(3);
    draw(ctx, { ...input, mode: 'needles', pos: 2 });
    expect(calls).toContain('fillRect');
  });
});

describe('api', () => {
  it('reads the XSRF token from the cookie', () => {
    expect(xsrfToken('a=1; XSRF-TOKEN=abc%3D; b=2')).toBe('abc=');
    expect(xsrfToken('a=1')).toBeNull();
  });
  it('sends the token on changes and shows the server message on errors', async () => {
    document.cookie = 'XSRF-TOKEN=tok';
    const fetchMock = vi.fn().mockResolvedValue(new Response(JSON.stringify({ error: 'This isn\'t a DST file.' }), { status: 400 }));
    vi.stubGlobal('fetch', fetchMock);
    await expect(api.upload(new File(['x'], 'x.dst'), 3)).rejects.toThrow("This isn't a DST file.");
    const headers = fetchMock.mock.calls[0][1].headers as Headers;
    expect(headers.get('X-XSRF-TOKEN')).toBe('tok');
    vi.unstubAllGlobals();
  });
  it('explains a network failure', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('offline')));
    const e = await api.files().catch((x) => x);
    expect(e).toBeInstanceOf(ApiError);
    expect(e.message).toBe("Can't reach the server. Check the connection and try again.");
    expect(e.status).toBe(0);
    vi.unstubAllGlobals();
  });
  it('gives a general message when the error has no text', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('oops', { status: 500 })));
    await expect(api.files()).rejects.toThrow('Something went wrong (500). Try again.');
    vi.unstubAllGlobals();
  });
});

describe('routes (spec: User flow)', () => {
  it('maps the address to a screen', () => {
    expect(route('')).toEqual({ page: 'files' });
    expect(route('#/file/11111111-1111-1111-1111-111111111111')).toEqual({ page: 'file', id: '11111111-1111-1111-1111-111111111111' });
    expect(route('#/file/nope')).toEqual({ page: 'files' });
  });
});
