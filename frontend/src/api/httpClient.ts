import axios, { AxiosError, InternalAxiosRequestConfig } from 'axios';
import { AuthResponse } from '../types';
import { useAuthStore } from '../store/authStore';

export const API_BASE_URL =
  import.meta.env.VITE_API_BASE_URL ?? 'https://murmur-backend-zso4.onrender.com/api';

export const BACKEND_ORIGIN = API_BASE_URL.replace(/\/api\/?$/, '');

export const WS_URL =
  import.meta.env.VITE_WS_URL ?? 'https://murmur-backend-zso4.onrender.com/ws';

export function resolveApiAssetUrl(url: string | null | undefined): string {
  if (!url) return '';
  if (url.startsWith('/api/') && BACKEND_ORIGIN) {
    return `${BACKEND_ORIGIN}${url}`;
  }
  return url;
}

export function extractApiErrorMessage(err: unknown, fallback: string): string {
  const axiosErr = err as AxiosError<{ message?: string; fieldErrors?: Record<string, string> }>;
  if (!axiosErr.response) {
    if (
      typeof window !== 'undefined' &&
      window.location.hostname.endsWith('vercel.app') &&
      !import.meta.env.VITE_API_BASE_URL
    ) {
      return 'Backend API is not connected to Vercel yet. Configure VITE_API_BASE_URL and VITE_WS_URL to point to your deployed Spring Boot backend.';
    }
    return 'Cannot reach the Murmur backend server (port 8080). Ensure the backend and databases are running.';
  }
  const data = axiosErr.response.data;
  if (data?.fieldErrors) {
    const first = Object.values(data.fieldErrors)[0];
    if (first) return first;
  }
  return data?.message ?? fallback;
}

export const httpClient = axios.create({
  baseURL: API_BASE_URL,
  headers: {
    'Content-Type': 'application/json',
  },
});

interface RetryableRequestConfig extends InternalAxiosRequestConfig {
  _retry?: boolean;
}

let isRefreshing = false;
let pendingQueue: Array<{
  resolve: (token: string) => void;
  reject: (err: unknown) => void;
}> = [];

function flushQueue(error: unknown, token: string | null) {
  pendingQueue.forEach((p) => {
    if (error || !token) {
      p.reject(error);
    } else {
      p.resolve(token);
    }
  });
  pendingQueue = [];
}

export async function refreshSessionSilently(): Promise<string> {
  const { refreshToken, setAuth, clearAuth } = useAuthStore.getState();
  if (!refreshToken) {
    clearAuth();
    throw new Error('No refresh token available');
  }

  const response = await axios.post<AuthResponse>(`${API_BASE_URL}/auth/refresh`, {
    refreshToken,
  });
  setAuth(response.data);
  return response.data.accessToken;
}

httpClient.interceptors.request.use((config) => {
  const token = useAuthStore.getState().accessToken;
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

httpClient.interceptors.response.use(
  (response) => response,
  async (error: AxiosError) => {
    const originalRequest = error.config as RetryableRequestConfig | undefined;
    if (!originalRequest || error.response?.status !== 401 || originalRequest._retry) {
      return Promise.reject(error);
    }

    const requestUrl = originalRequest.url ?? '';
    if (
      requestUrl.includes('/auth/login') ||
      requestUrl.includes('/auth/register') ||
      requestUrl.includes('/auth/refresh') ||
      requestUrl.includes('/auth/verify-otp')
    ) {
      return Promise.reject(error);
    }

    if (isRefreshing) {
      return new Promise<string>((resolve, reject) => {
        pendingQueue.push({ resolve, reject });
      }).then((newToken) => {
        originalRequest._retry = true;
        originalRequest.headers.Authorization = `Bearer ${newToken}`;
        return httpClient(originalRequest);
      });
    }

    originalRequest._retry = true;
    isRefreshing = true;

    try {
      const newToken = await refreshSessionSilently();
      flushQueue(null, newToken);
      originalRequest.headers.Authorization = `Bearer ${newToken}`;
      return httpClient(originalRequest);
    } catch (refreshError) {
      flushQueue(refreshError, null);
      useAuthStore.getState().clearAuth();
      return Promise.reject(refreshError);
    } finally {
      isRefreshing = false;
    }
  }
);
