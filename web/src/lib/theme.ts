// Colours from the approved mock (Pro CAD, blue accent, dark and light).

export type ThemeName = 'dark' | 'light';

export interface Tokens {
  bg: string; chrome: string; panel: string; border: string; text: string; muted: string;
  field: string; segOn: string; segShadow: string;
  canvas: string; gridLine: string; axis: string; jump: string;
  accent: string; onAccent: string; accentText: string; selRow: string; accentSoft: string;
  warnBg: string; warnBorder: string; warnText: string; warnMark: string;
  errBg: string; errBorder: string; errText: string; errMark: string; ok: string;
}

const accent = { accent: '#3B82F6', onAccent: '#FFFFFF', ok: '#4CAF7A' };

export const THEMES: Record<ThemeName, Tokens> = {
  dark: {
    ...accent,
    bg: '#17181B', chrome: '#1F2024', panel: '#1C1D21', border: '#2E3036', text: '#E4E6EA', muted: '#9A9EA6',
    field: '#2A2C31', segOn: '#3A3D44', segShadow: 'none',
    canvas: '#111215', gridLine: '#26282D', axis: '#3B4252', jump: '#8C96A8',
    accentText: '#8AB4FF', selRow: '#1A2638', accentSoft: '#1E40AF',
    warnBg: '#2C2517', warnBorder: '#5A4520', warnText: '#F2C46A', warnMark: '#F59E0B',
    errBg: '#2E1A1A', errBorder: '#5C2B2B', errText: '#FF8A80', errMark: '#EF4444',
  },
  light: {
    ...accent,
    bg: '#EEF0F3', chrome: '#FFFFFF', panel: '#FFFFFF', border: '#DADDE2', text: '#1E2228', muted: '#5E6570',
    field: '#EEF0F3', segOn: '#FFFFFF', segShadow: '0 1px 2px rgba(0,0,0,.12)',
    canvas: '#F4F5F7', gridLine: '#DCE0E6', axis: '#B9C0CB', jump: '#7C8696',
    accentText: '#1D4ED8', selRow: '#E6EEFE', accentSoft: '#93C5FD',
    warnBg: '#FFF6E3', warnBorder: '#F1D59A', warnText: '#8A5D06', warnMark: '#D97706',
    errBg: '#FEF3F2', errBorder: '#FECDCA', errText: '#B42318', errMark: '#DC2626',
  },
};

/** Sets the tokens as CSS variables on the page. */
export function applyTheme(name: ThemeName, root: HTMLElement = document.documentElement): void {
  const t = THEMES[name];
  for (const [k, v] of Object.entries(t)) {
    root.style.setProperty(`--${k}`, v);
  }
  root.dataset.theme = name;
}

export function savedTheme(): ThemeName {
  try {
    return localStorage.getItem('theme') === 'light' ? 'light' : 'dark';
  } catch {
    return 'dark';
  }
}

export function saveTheme(name: ThemeName): void {
  try {
    localStorage.setItem('theme', name);
  } catch {
    // storage blocked: the theme just isn't remembered
  }
}
