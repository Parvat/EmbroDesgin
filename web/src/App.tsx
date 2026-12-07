import { useCallback, useEffect, useState } from 'react';
import { ApiError, api } from './lib/api';
import { applyTheme, savedTheme, saveTheme, type ThemeName } from './lib/theme';
import { Login } from './components/Login';
import { FilesList } from './components/FilesList';
import { Inspector } from './components/Inspector';

/** Screens: '#/' files list, '#/file/<id>' inspector (spec: User flow). */
export function route(hash: string): { page: 'files' } | { page: 'file'; id: string } {
  const m = /^#\/file\/([0-9a-fA-F-]{36})$/.exec(hash);
  return m ? { page: 'file', id: m[1] } : { page: 'files' };
}

export function App() {
  const [user, setUser] = useState<string | null | undefined>(undefined);
  const [hash, setHash] = useState(window.location.hash);
  const [theme, setTheme] = useState<ThemeName>(savedTheme());

  useEffect(() => applyTheme(theme), [theme]);
  useEffect(() => {
    const on = () => setHash(window.location.hash);
    window.addEventListener('hashchange', on);
    return () => window.removeEventListener('hashchange', on);
  }, []);
  useEffect(() => {
    api.me().then((m) => setUser(m.name)).catch((e) => setUser(e instanceof ApiError && e.status === 401 ? null : null));
  }, []);

  const toggleTheme = useCallback(() => {
    const next = theme === 'dark' ? 'light' : 'dark';
    saveTheme(next);
    setTheme(next);
  }, [theme]);

  const signOut = useCallback(async () => {
    try {
      await api.logout();
    } finally {
      setUser(null);
      window.location.hash = '#/';
    }
  }, []);

  if (user === undefined) return null;
  if (user === null) {
    return <Login onSignedIn={async () => setUser((await api.me()).name)} />;
  }
  const r = route(hash);
  const chrome = { user, theme, onToggleTheme: toggleTheme, onSignOut: signOut };
  return r.page === 'file'
    ? <Inspector key={r.id} id={r.id} {...chrome} />
    : <FilesList {...chrome} />;
}
