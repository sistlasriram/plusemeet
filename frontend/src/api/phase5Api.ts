import { httpClient } from './httpClient';
import { AdminAnalytics, AiResponse, Poll, UserSummary } from '../types';

export const phase5Api = {
  async uploadE2eePublicKey(publicKeyJwk: string): Promise<UserSummary> {
    const res = await httpClient.put<UserSummary>('/users/me/e2ee-key', { publicKeyJwk });
    return res.data;
  },

  async getPeerE2eePublicKey(userId: string): Promise<string | null> {
    const res = await httpClient.get<{ publicKeyJwk?: string }>(`/users/${userId}/e2ee-key`);
    return res.data.publicKeyJwk ?? null;
  },

  async saveE2eeKeyBackup(encryptedBackup: string, publicKeyJwk: string): Promise<UserSummary> {
    const res = await httpClient.put<UserSummary>('/users/me/e2ee-backup', {
      encryptedBackup,
      publicKeyJwk,
    });
    return res.data;
  },

  async getE2eeKeyBackup(): Promise<{
    encryptedBackup: string;
    publicKeyJwk: string;
    updatedAt: string;
  }> {
    const res = await httpClient.get<{
      encryptedBackup: string;
      publicKeyJwk: string;
      updatedAt: string;
    }>('/users/me/e2ee-backup');
    return res.data;
  },

  async createPoll(
    chatId: string,
    payload: { question: string; options: string[]; allowMultiple: boolean }
  ): Promise<Poll> {
    const res = await httpClient.post<Poll>(`/chats/${chatId}/polls`, payload);
    return res.data;
  },

  async listChatPolls(chatId: string): Promise<Poll[]> {
    const res = await httpClient.get<Poll[]>(`/chats/${chatId}/polls`);
    return res.data;
  },

  async votePoll(pollId: string, optionId: string): Promise<Poll> {
    const res = await httpClient.post<Poll>(`/polls/${pollId}/vote`, { optionId });
    return res.data;
  },

  async summarizeChat(chatId: string, messageLimit = 25): Promise<AiResponse> {
    const res = await httpClient.post<AiResponse>('/ai/summarize', { chatId, messageLimit });
    return res.data;
  },

  async getSmartReplies(chatId: string): Promise<AiResponse> {
    const res = await httpClient.post<AiResponse>('/ai/smart-replies', { chatId });
    return res.data;
  },

  async translateMessage(text: string, targetLanguage: string): Promise<AiResponse> {
    const res = await httpClient.post<AiResponse>('/ai/translate', { text, targetLanguage });
    return res.data;
  },

  async generateMeetingNotes(meetingCode: string, transcript: string): Promise<AiResponse> {
    const res = await httpClient.post<AiResponse>('/ai/meeting-notes', {
      meetingCode,
      transcript,
    });
    return res.data;
  },

  async getAdminAnalytics(): Promise<AdminAnalytics> {
    const res = await httpClient.get<AdminAnalytics>('/admin/analytics');
    return res.data;
  },
};
