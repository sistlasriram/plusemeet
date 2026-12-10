import { API_BASE_URL, httpClient } from './httpClient';
import { AuthResponse } from '../types';

export const authApi = {
  async getProviders(): Promise<{ google: boolean }> {
    const res = await httpClient.get<{ google: boolean }>('/auth/providers');
    return res.data;
  },

  async register(payload: {
    name: string;
    email: string;
    password: string;
  }): Promise<{ message: string; devOtp?: string | null }> {
    const res = await httpClient.post<{ message: string; devOtp?: string | null }>(
      '/auth/register',
      payload
    );
    return res.data;
  },

  async verifyOtp(payload: { email: string; otp: string }): Promise<AuthResponse> {
    const res = await httpClient.post<AuthResponse>('/auth/verify-otp', payload);
    return res.data;
  },

  async resendOtp(email: string): Promise<{ message: string; devOtp?: string | null }> {
    const res = await httpClient.post<{ message: string; devOtp?: string | null }>(
      '/auth/resend-otp',
      { email }
    );
    return res.data;
  },

  async login(payload: { email: string; password: string }): Promise<AuthResponse> {
    const res = await httpClient.post<AuthResponse>('/auth/login', payload);
    return res.data;
  },

  async logout(refreshToken: string | null): Promise<void> {
    if (!refreshToken) return;
    await httpClient.post('/auth/logout', { refreshToken });
  },

  getGoogleLoginUrl(): string {
    const backendOrigin = API_BASE_URL.replace(/\/api\/?$/, '');
    return `${backendOrigin}/oauth2/authorization/google`;
  },
};
