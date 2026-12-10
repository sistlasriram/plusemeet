export type AppTheme = 'ink' | 'paper';

const THEME_STORAGE_KEY = 'murmur_theme';
const ONBOARDED_KEY = 'murmur_onboarded';

export function getStoredTheme(): AppTheme {
  try {
    const val = localStorage.getItem(THEME_STORAGE_KEY);
    return val === 'paper' ? 'paper' : 'ink';
  } catch {
    return 'ink';
  }
}

export function applyAppTheme(theme: AppTheme): void {
  if (typeof document !== 'undefined') {
    document.documentElement.classList.toggle('dark', theme === 'ink');
  }
  try {
    localStorage.setItem(THEME_STORAGE_KEY, theme);
  } catch {
    // Ignore storage quota errors
  }
}

export function hasCompletedOnboarding(): boolean {
  try {
    return localStorage.getItem(ONBOARDED_KEY) === '1';
  } catch {
    return false;
  }
}

export function markOnboardingCompleted(): void {
  try {
    localStorage.setItem(ONBOARDED_KEY, '1');
  } catch {
    // Ignore storage quota errors
  }
}
