import { httpClient } from './httpClient';
import { UserPresence, UserSummary } from '../types';

export const userApi = {
  async getMe(): Promise<UserSummary> {
    const res = await httpClient.get<UserSummary>('/users/me');
    return res.data;
  },

  async updateProfile(payload: {
    name?: string;
    about?: string;
    avatarUrl?: string;
  }): Promise<UserSummary> {
    const res = await httpClient.patch<UserSummary>('/users/me', payload);
    return res.data;
  },

  async searchUsers(query: string, limit = 15): Promise<UserSummary[]> {
    const res = await httpClient.get<UserSummary[]>('/users/search', {
      params: { q: query, limit },
    });
    return res.data;
  },

  async getPresences(ids: string[]): Promise<Record<string, UserPresence>> {
    if (ids.length === 0) return {};
    const res = await httpClient.get<Record<string, UserPresence>>('/users/presence', {
      params: { ids: ids.join(',') },
    });
    return res.data;
  },

  async blockUser(targetUserId: string): Promise<UserSummary> {
    const res = await httpClient.post<UserSummary>(`/users/${targetUserId}/block`);
    return res.data;
  },

  async unblockUser(targetUserId: string): Promise<UserSummary> {
    const res = await httpClient.delete<UserSummary>(`/users/${targetUserId}/block`);
    return res.data;
  },

  async reportUser(payload: {
    targetUserId: string;
    chatId?: string;
    messageId?: string;
    reason: string;
  }): Promise<{ message: string }> {
    const res = await httpClient.post<{ message: string }>('/reports', payload);
    return res.data;
  },
};
