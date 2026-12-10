import { create } from 'zustand';
import { AuthResponse, UserSummary } from '../types';

const STORAGE_KEY = 'pulsemeet_auth_v1';

interface PersistedAuth {
  accessToken: string | null;
  refreshToken: string | null;
  user: UserSummary | null;
}

function loadInitialState(): PersistedAuth {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) {
      return { accessToken: null, refreshToken: null, user: null };
    }
    const parsed = JSON.parse(raw) as PersistedAuth;
    return {
      accessToken: parsed.accessToken ?? null,
      refreshToken: parsed.refreshToken ?? null,
      user: parsed.user ?? null,
    };
  } catch {
    return { accessToken: null, refreshToken: null, user: null };
  }
}

function persistState(state: PersistedAuth) {
  try {
    if (!state.accessToken && !state.refreshToken && !state.user) {
      localStorage.removeItem(STORAGE_KEY);
      return;
    }
    localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
  } catch {
    // Ignore storage quota errors in restricted environments
  }
}

interface AuthState extends PersistedAuth {
  setAuth: (auth: AuthResponse) => void;
  setTokens: (accessToken: string, refreshToken: string) => void;
  setUser: (user: UserSummary) => void;
  clearAuth: () => void;
}

const initial = loadInitialState();

export const useAuthStore = create<AuthState>((set, get) => ({
  accessToken: initial.accessToken,
  refreshToken: initial.refreshToken,
  user: initial.user,

  setAuth: (auth: AuthResponse) => {
    const next: PersistedAuth = {
      accessToken: auth.accessToken,
      refreshToken: auth.refreshToken,
      user: auth.user,
    };
    persistState(next);
    set(next);
  },

  setTokens: (accessToken: string, refreshToken: string) => {
    const next: PersistedAuth = {
      accessToken,
      refreshToken,
      user: get().user,
    };
    persistState(next);
    set({ accessToken, refreshToken });
  },

  setUser: (user: UserSummary) => {
    const next: PersistedAuth = {
      accessToken: get().accessToken,
      refreshToken: get().refreshToken,
      user,
    };
    persistState(next);
    set({ user });
  },

  clearAuth: () => {
    const empty: PersistedAuth = { accessToken: null, refreshToken: null, user: null };
    persistState(empty);
    set(empty);
  },
}));
