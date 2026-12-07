import type { FileListItem, FileView, MachineProfile, SavedProfile, Stop } from './types';

/** An error the user should read: the server's plain message, or a network message. */
export class ApiError extends Error {
  constructor(message: string, readonly status: number) {
    super(message);
  }
}

/** The XSRF-TOKEN cookie the server sets; sent back as a header on every change. */
export function xsrfToken(cookie: string = document.cookie): string | null {
  const m = cookie.split(';').map((c) => c.trim()).find((c) => c.startsWith('XSRF-TOKEN='));
  return m ? decodeURIComponent(m.substring('XSRF-TOKEN='.length)) : null;
}

async function call(path: string, init: RequestInit = {}): Promise<Response> {
  const headers = new Headers(init.headers);
  const method = (init.method ?? 'GET').toUpperCase();
  if (method !== 'GET') {
    const t = xsrfToken();
    if (t) headers.set('X-XSRF-TOKEN', t);
  }
  let res: Response;
  try {
    res = await fetch(path, { ...init, headers, credentials: 'same-origin' });
  } catch {
    throw new ApiError("Can't reach the server. Check the connection and try again.", 0);
  }
  if (!res.ok) {
    let message = `Something went wrong (${res.status}). Try again.`;
    try {
      const body = await res.json();
      if (body && typeof body.error === 'string') message = body.error;
    } catch {
      // not JSON; keep the general message
    }
    throw new ApiError(message, res.status);
  }
  return res;
}

const json = async <T>(p: Promise<Response>): Promise<T> => (await p).json() as Promise<T>;

export const api = {
  /** Also makes the server set the XSRF-TOKEN cookie. */
  me: () => json<{ name: string }>(call('/api/me')),
  login: (username: string, password: string) =>
    call('/api/login', { method: 'POST', body: new URLSearchParams({ username, password }) }),
  logout: () => call('/api/logout', { method: 'POST' }),
  files: () => json<FileListItem[]>(call('/api/files')),
  file: (id: string) => json<FileView>(call(`/api/files/${id}`)),
  stitches: async (id: string) => (await call(`/api/files/${id}/stitches`)).arrayBuffer(),
  upload: (file: File, profileId?: number | null) => {
    const form = new FormData();
    form.append('file', file);
    if (profileId != null) form.append('profileId', String(profileId));
    return json<FileView>(call('/api/files', { method: 'POST', body: form }));
  },
  recheck: (id: string, profileId: number | null, fabric: string | null) =>
    json<FileView>(call(`/api/files/${id}/check`, {
      method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ profileId, fabric }),
    })),
  colors: (id: string, stops: Stop[]) =>
    json<FileView>(call(`/api/files/${id}/colors`, {
      method: 'PUT', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        colors: stops.map((s) => ({ color: s.color, name: s.name, guessed: s.guessed })),
        sequinStops: stops.filter((s) => s.sequin).map((s) => s.index),
      }),
    })),
  /** Production sheet PDF; returns the file and the name the server gave it. */
  sheet: async (id: string, version: 'trader' | 'full', traderId?: string) => {
    const res = await call(`/api/files/${id}/sheet`, {
      method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ version, traderId }),
    });
    const cd = res.headers.get('Content-Disposition') ?? '';
    const m = /filename="([^"]+)"/.exec(cd);
    return { blob: await res.blob(), fileName: m ? m[1] : `sheet_${version}.pdf` };
  },
  profiles: () => json<SavedProfile[]>(call('/api/profiles')),
  addProfile: (p: MachineProfile) =>
    json<SavedProfile>(call('/api/profiles', {
      method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(p),
    })),
};
