import { useEffect, useState } from 'react';
import { Moon, Sun } from 'lucide-react';
import { applyAppTheme, AppTheme, getStoredTheme } from '../utils/theme';

export function ThemeTogglePill() {
  const [theme, setTheme] = useState<AppTheme>(() => getStoredTheme());

  useEffect(() => {
    applyAppTheme(theme);
  }, [theme]);

  function handleToggle() {
    const next: AppTheme = theme === 'ink' ? 'paper' : 'ink';
    setTheme(next);
    applyAppTheme(next);
  }

  return (
    <button
      id="theme-toggle"
      type="button"
      onClick={handleToggle}
      aria-label="Toggle Ink and Paper theme"
      className="inline-flex items-center gap-xs px-md py-xs rounded-full bg-light-surface/80 dark:bg-dark-surface/80 backdrop-blur-md border border-black/10 dark:border-white/[0.08] text-light-muted dark:text-dark-muted hover:text-light-on-surface dark:hover:text-dark-on-surface transition duration-state-change ease-state-change"
    >
      {theme === 'paper' ? (
        <Sun className="w-3.5 h-3.5 text-ember" aria-hidden="true" />
      ) : (
        <Moon className="w-3.5 h-3.5" aria-hidden="true" />
      )}
      <span className="font-label text-label-sm">
        {theme === 'ink' ? 'Ink' : 'Paper'}
      </span>
    </button>
  );
}
