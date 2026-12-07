import type { ReactNode } from 'react';
import type { ThemeName } from '../lib/theme';

export interface ChromeProps {
  user: string;
  theme: ThemeName;
  onToggleTheme: () => void;
  onSignOut: () => void;
}

/** Title bar shared by every screen. */
export function TopBar({ chrome, children, menu }: { chrome: ChromeProps; children?: ReactNode; menu?: ReactNode }) {
  return (
    <header className="topbar">
      <a href="#/" className="logo" aria-label="Files" title="Files" />
      <nav style={{ display: 'flex' }}>
        {menu}
        <a className="btn ghost" href="#/" style={{ display: 'flex', alignItems: 'center', textDecoration: 'none' }}>Files</a>
      </nav>
      <span className="spacer" />
      {children}
      <span className="spacer" />
      <button className="btn ghost icon" onClick={chrome.onToggleTheme}
              aria-label="Switch theme" title={chrome.theme === 'dark' ? 'Light theme' : 'Dark theme'}>
        {chrome.theme === 'dark' ? '☀' : '☾'}
      </button>
      <button className="btn ghost" onClick={chrome.onSignOut} title="Sign out">Sign out</button>
      <span className="avatar" title={chrome.user}>{chrome.user.slice(0, 2).toUpperCase()}</span>
    </header>
  );
}
