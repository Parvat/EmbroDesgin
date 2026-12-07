import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { buffer, SAMPLE, VIEW } from '../lib/testData';
import { applyTheme, THEMES } from '../lib/theme';
import { Inspector } from './Inspector';
import { Login } from './Login';
import { FilesList } from './FilesList';
import { zoomLabel } from './CanvasView';

const chrome = { user: 'pp', theme: 'dark' as const, onToggleTheme: () => {}, onSignOut: () => {} };

function mockServer(handlers: Record<string, (init?: RequestInit) => unknown>) {
  const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
    const key = `${(init?.method ?? 'GET').toUpperCase()} ${url}`;
    const h = handlers[key];
    if (!h) return new Response(JSON.stringify({ error: `no handler for ${key}` }), { status: 500 });
    const body = h(init);
    if (body instanceof ArrayBuffer) return new Response(body, { status: 200 });
    if (body instanceof Response) return body;
    return new Response(JSON.stringify(body), { status: 200 });
  });
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

afterEach(() => vi.unstubAllGlobals());

describe('Login', () => {
  it('shows the server message when the password is wrong', async () => {
    mockServer({ 'POST /api/login': () => new Response(JSON.stringify({ error: 'Wrong name or password.' }), { status: 401 }) });
    render(<Login onSignedIn={() => {}} />);
    fireEvent.change(screen.getByLabelText('Name'), { target: { value: 'pp' } });
    fireEvent.change(screen.getByLabelText('Password'), { target: { value: 'x' } });
    fireEvent.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Wrong name or password.');
  });
  it('signs in', async () => {
    mockServer({ 'POST /api/login': () => new Response('', { status: 200 }) });
    const done = vi.fn();
    render(<Login onSignedIn={done} />);
    fireEvent.change(screen.getByLabelText('Name'), { target: { value: 'pp' } });
    fireEvent.change(screen.getByLabelText('Password'), { target: { value: 'x' } });
    fireEvent.click(screen.getByRole('button', { name: 'Sign in' }));
    await waitFor(() => expect(done).toHaveBeenCalled());
  });
});

describe('Files list (spec: User flow steps 2 and 3)', () => {
  it('lists files with their result and opens a new one', async () => {
    mockServer({
      'GET /api/files': () => [{ id: VIEW.id, name: 'border.dst', uploadedAt: VIEW.uploadedAt, result: 'FAIL', stitches: 18406,
        widthMm: 300, heightMm: 46.2, errors: 2, warnings: 3 }],
      [`GET /api/files/${VIEW.id}/stitches`]: () => buffer(SAMPLE),
      'POST /api/files': () => VIEW,
    });
    render(<FilesList {...chrome} />);
    expect(await screen.findByText('border.dst')).toBeInTheDocument();
    expect(screen.getByText('Fail')).toBeInTheDocument();
    expect(screen.getByText('2 errors · 3 warnings')).toBeInTheDocument();
    expect(screen.getByText('18,406')).toBeInTheDocument();
    fireEvent.change(screen.getByTestId('file-input'), { target: { files: [new File(['LA:'], 'new.dst')] } });
    await waitFor(() => expect(window.location.hash).toBe(`#/file/${VIEW.id}`));
  });
  it('shows a refused file\'s message', async () => {
    mockServer({
      'GET /api/files': () => [],
      'POST /api/files': () => new Response(JSON.stringify({ error: "This isn't a DST file: the file is empty." }), { status: 400 }),
    });
    render(<FilesList {...chrome} />);
    expect(await screen.findByText('No files yet. Open a DST to check it.')).toBeInTheDocument();
    fireEvent.change(screen.getByTestId('file-input'), { target: { files: [new File([''], 'empty.dst')] } });
    expect(await screen.findByRole('alert')).toHaveTextContent("This isn't a DST file: the file is empty.");
  });
});

describe('Inspector (spec: Screen layout, Alerts, Player, Stitch details)', () => {
  beforeEach(() => applyTheme('dark'));

  const open = async (extra: Record<string, (init?: RequestInit) => unknown> = {}) => {
    const f = mockServer({
      [`GET /api/files/${VIEW.id}`]: () => VIEW,
      [`GET /api/files/${VIEW.id}/stitches`]: () => buffer(SAMPLE),
      'GET /api/profiles': () => [{ id: 4, profile: { name: 'Machine A', heads: 20, headIntervalMm: 300, needles: 9,
        sequinNeedles: 1, frameTravelXMm: 400, frameTravelYMm: 500, trimJumps: 3 } }],
      ...extra,
    });
    render(<Inspector id={VIEW.id} {...chrome} />);
    await screen.findByText('border.dst');
    await act(async () => {}); // let the keyboard and size listeners attach
    return f;
  };

  it('shows the summary, colours, checks and the last stitch', async () => {
    await open();
    expect(screen.getByText('36.0 × 3.0 mm')).toBeInTheDocument();
    expect(screen.getAllByText('(guessed)')).toHaveLength(2);
    expect(screen.getByText('1 error')).toBeInTheDocument();
    expect(screen.getByText('Untrimmed jump 10.0 mm')).toBeInTheDocument();
    expect(screen.getByText('C3 · Needs machine profile')).toBeInTheDocument();
    expect(screen.getByText('Stitch #8')).toBeInTheDocument();
  });

  it('clicking an alert moves the player to its stitch', async () => {
    await open();
    fireEvent.click(screen.getByText('Long stitch 7.1 mm'));
    expect(screen.getByText('Stitch #7')).toBeInTheDocument();
    const cards = screen.getAllByText('Long stitch 7.1 mm');
    expect(cards[0].closest('.alert')).toHaveClass('selected');
    // the stitch details list the alert on this stitch too
    expect(cards).toHaveLength(2);
  });

  it('N and Shift+N step through the alerts', async () => {
    await open();
    fireEvent.keyDown(window, { key: 'n' });
    expect(screen.getByText('Stitch #4')).toBeInTheDocument();
    fireEvent.keyDown(window, { key: 'n' });
    expect(screen.getByText('Stitch #7')).toBeInTheDocument();
    fireEvent.keyDown(window, { key: 'N', shiftKey: true });
    expect(screen.getByText('Stitch #4')).toBeInTheDocument();
  });

  it('player keys and buttons move the stitch', async () => {
    await open();
    fireEvent.keyDown(window, { key: 'Home' });
    expect(screen.getByText('Stitch #1')).toBeInTheDocument();
    fireEvent.keyDown(window, { key: 'ArrowRight' });
    expect(screen.getByText('Stitch #2')).toBeInTheDocument();
    fireEvent.keyDown(window, { key: ']' });
    expect(screen.getByText('Stitch #6')).toBeInTheDocument();
    fireEvent.keyDown(window, { key: '[' });
    expect(screen.getByText('Stitch #1')).toBeInTheDocument();
    fireEvent.click(screen.getByLabelText('One forward (→)'));
    expect(screen.getByText('Stitch #2')).toBeInTheDocument();
    fireEvent.keyDown(window, { key: '+' });
    expect(screen.getByLabelText('Speed')).toHaveValue('16');
  });

  it('go to stitch moves there; G focuses the box', async () => {
    await open();
    fireEvent.keyDown(window, { key: 'g' });
    const box = screen.getByLabelText('Go to stitch');
    expect(box).toHaveFocus();
    fireEvent.change(box, { target: { value: '3' } });
    fireEvent.keyDown(box, { key: 'Enter' });
    expect(screen.getByText('Stitch #3')).toBeInTheDocument();
  });

  it('stitch details describe the current stitch', async () => {
    await open();
    fireEvent.keyDown(window, { key: 'Home' });
    fireEvent.keyDown(window, { key: 'ArrowRight' });
    fireEvent.keyDown(window, { key: 'ArrowRight' });
    const details = screen.getByText('Stitch #3').parentElement!;
    expect(within(details).getByText('Trim')).toBeInTheDocument();
    expect(within(details).getByText('24.00 mm')).toBeInTheDocument();
    expect(within(details).getByText('0 stitches')).toBeInTheDocument();
  });

  it('passed checks expand', async () => {
    await open();
    fireEvent.click(screen.getByText('Show 1 passed checks'));
    expect(screen.getByText('File reads cleanly (8 records)')).toBeInTheDocument();
  });

  it('choosing a machine re-runs the checks', async () => {
    const f = await open({ [`POST /api/files/${VIEW.id}/check`]: () => ({ ...VIEW, profileId: 4, errors: 0, alerts: [] }) });
    fireEvent.change(screen.getByLabelText('Machine profile'), { target: { value: '4' } });
    await screen.findByText('No problems found.');
    const call = f.mock.calls.find((c) => String(c[0]).endsWith('/check'))!;
    expect(JSON.parse(String(call[1]!.body))).toEqual({ profileId: 4, fabric: null });
  });

  it('setting a thread colour saves every stop and keeps the others marked as guessed', async () => {
    const f = await open({ [`PUT /api/files/${VIEW.id}/colors`]: () => ({ ...VIEW,
      stops: [{ ...VIEW.stops[0], name: 'Gold 1012', guessed: false }, VIEW.stops[1]] }) });
    fireEvent.click(screen.getByLabelText('Colour 1: Colour 1'));
    fireEvent.change(screen.getByPlaceholderText('e.g. Gold 1012'), { target: { value: 'Gold 1012' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save' }));
    expect(await screen.findByText('Gold 1012')).toBeInTheDocument();
    const call = f.mock.calls.find((c) => String(c[0]).endsWith('/colors'))!;
    const body = JSON.parse(String(call[1]!.body));
    expect(body.colors[0]).toEqual({ color: '#C89B3C', name: 'Gold 1012', guessed: false });
    expect(body.colors[1].guessed).toBe(true);
    expect(body.sequinStops).toEqual([]);
  });

  it('overlay buttons fold into one menu on narrower windows, and toggle', async () => {
    await open();
    fireEvent.click(screen.getByRole('button', { name: 'Overlays ▾' }));
    const heat = screen.getByRole('button', { name: 'Heatmap' });
    expect(heat).toHaveAttribute('aria-pressed', 'false');
    fireEvent.click(heat);
    expect(heat).toHaveAttribute('aria-pressed', 'true');
  });

  it('shows a clear message when the file can\'t be opened', async () => {
    mockServer({ [`GET /api/files/${VIEW.id}`]: () => new Response(JSON.stringify({ error: 'No saved file with that id.' }), { status: 404 }) });
    render(<Inspector id={VIEW.id} {...chrome} />);
    expect(await screen.findByRole('alert')).toHaveTextContent('No saved file with that id.');
  });

  it('plays and pauses with Space', async () => {
    vi.useFakeTimers({ toFake: ['requestAnimationFrame', 'cancelAnimationFrame', 'performance'] });
    try {
      await open();
      fireEvent.change(screen.getByLabelText('Speed'), { target: { value: '1' } });
      fireEvent.keyDown(window, { key: ' ' });
      expect(screen.getByLabelText('Pause')).toBeInTheDocument();
      act(() => { vi.advanceTimersByTime(200); });
      fireEvent.keyDown(window, { key: ' ' });
      expect(screen.getByLabelText('Play')).toBeInTheDocument();
    } finally {
      vi.useRealTimers();
    }
  });
});

describe('theme and zoom label', () => {
  it('sets the theme colours as CSS variables', () => {
    applyTheme('light');
    expect(document.documentElement.style.getPropertyValue('--accent')).toBe(THEMES.light.accent);
    expect(document.documentElement.dataset.theme).toBe('light');
  });
  it('shows zoom where 100% is real size on a normal screen', () => {
    expect(zoomLabel(3.7795)).toBe('100%');
    expect(zoomLabel(7.559)).toBe('200%');
  });
});

describe('Production sheet (spec: Production sheet PDF)', () => {
  const pdf = () => new Response(new Blob(['%PDF-1.7']), { status: 200, headers: {
    'Content-Type': 'application/pdf', 'Content-Disposition': 'attachment; filename="border_2026-12-07_full.pdf"' } });

  beforeEach(() => {
    URL.createObjectURL = vi.fn(() => 'blob:x');
    URL.revokeObjectURL = vi.fn();
  });

  const openInspector = async (view = VIEW, extra: Record<string, (init?: RequestInit) => unknown> = {}) => {
    const f = mockServer({
      [`GET /api/files/${view.id}`]: () => view,
      [`GET /api/files/${view.id}/stitches`]: () => buffer(SAMPLE),
      'GET /api/profiles': () => [],
      ...extra,
    });
    render(<Inspector id={view.id} {...chrome} />);
    await screen.findByText('border.dst');
    await act(async () => {});
    fireEvent.click(screen.getByRole('button', { name: 'Production sheet ▾' }));
    return f;
  };

  it('a failing file can only get the full version, and says why', async () => {
    await openInspector();
    expect(screen.getByRole('menuitem', { name: 'Trader version…' })).toBeDisabled();
    expect(screen.getByText('Fix the errors first; trader sheets are only for files without errors.')).toBeInTheDocument();
  });

  it('full version downloads with the server\'s file name', async () => {
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {});
    const f = await openInspector(VIEW, { [`POST /api/files/${VIEW.id}/sheet`]: pdf });
    fireEvent.click(screen.getByRole('menuitem', { name: 'Full version' }));
    await waitFor(() => expect(click).toHaveBeenCalled());
    const a = click.mock.instances[0] as unknown as HTMLAnchorElement;
    expect(a.download).toBe('border_2026-12-07_full.pdf');
    const call = f.mock.calls.find((c) => String(c[0]).endsWith('/sheet'))!;
    expect(JSON.parse(String(call[1]!.body))).toEqual({ version: 'full' });
    click.mockRestore();
  });

  it('trader version asks for the trader ID and sends it', async () => {
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {});
    const passing = { ...VIEW, result: 'REVIEW' as const, errors: 0 };
    const f = await openInspector(passing, { [`POST /api/files/${VIEW.id}/sheet`]: pdf });
    fireEvent.click(screen.getByRole('menuitem', { name: 'Trader version…' }));
    const dialog = screen.getByRole('dialog', { name: 'Trader version' });
    expect(within(dialog).getByRole('button', { name: 'Download' })).toBeDisabled();
    fireEvent.change(within(dialog).getByPlaceholderText('e.g. T-0042'), { target: { value: ' T-0042 ' } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Download' }));
    await waitFor(() => expect(click).toHaveBeenCalled());
    const call = f.mock.calls.find((c) => String(c[0]).endsWith('/sheet'))!;
    expect(JSON.parse(String(call[1]!.body))).toEqual({ version: 'trader', traderId: 'T-0042' });
    expect(localStorage.getItem('traderId')).toBe('T-0042');
    click.mockRestore();
  });

  it('shows the server\'s message when the sheet is refused', async () => {
    await openInspector(VIEW, { [`POST /api/files/${VIEW.id}/sheet`]: () =>
      new Response(JSON.stringify({ error: 'Something specific.' }), { status: 400 }) });
    fireEvent.click(screen.getByRole('menuitem', { name: 'Full version' }));
    expect(await screen.findByText('Something specific.')).toBeInTheDocument();
  });
});
