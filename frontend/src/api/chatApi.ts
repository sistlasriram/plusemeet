import { httpClient } from './httpClient';
import { Chat, ChatRole, MediaGalleryTab, Message, MessagePage } from '../types';

export const chatApi = {
  async listChats(): Promise<Chat[]> {
    const res = await httpClient.get<Chat[]>('/chats');
    return res.data;
  },

  async createOrGetDirectChat(recipientId: string): Promise<Chat> {
    const res = await httpClient.post<Chat>('/chats/direct', { recipientId });
    return res.data;
  },

  async createGroupChat(payload: {
    name: string;
    avatar?: string;
    memberIds: string[];
  }): Promise<Chat> {
    const res = await httpClient.post<Chat>('/chats/group', payload);
    return res.data;
  },

  async updateGroupChat(
    chatId: string,
    payload: { name?: string; avatar?: string }
  ): Promise<Chat> {
    const res = await httpClient.patch<Chat>(`/chats/${chatId}`, payload);
    return res.data;
  },

  async addGroupMembers(chatId: string, memberIds: string[]): Promise<Chat> {
    const res = await httpClient.post<Chat>(`/chats/${chatId}/members`, { memberIds });
    return res.data;
  },

  async removeGroupMember(chatId: string, userId: string): Promise<Chat> {
    const res = await httpClient.delete<Chat>(`/chats/${chatId}/members/${userId}`);
    return res.data;
  },

  async updateMemberRole(chatId: string, userId: string, role: ChatRole): Promise<Chat> {
    const res = await httpClient.patch<Chat>(`/chats/${chatId}/members/${userId}/role`, {
      role,
    });
    return res.data;
  },

  async leaveGroup(chatId: string): Promise<void> {
    await httpClient.post(`/chats/${chatId}/leave`);
  },

  async muteChat(chatId: string, muted: boolean): Promise<Chat> {
    const res = await httpClient.patch<Chat>(`/chats/${chatId}/mute`, { muted });
    return res.data;
  },

  async markRead(chatId: string, lastReadMessageId: string): Promise<void> {
    await httpClient.post(`/chats/${chatId}/read`, { lastReadMessageId });
  },

  async pinMessage(chatId: string, messageId: string): Promise<Chat> {
    const res = await httpClient.post<Chat>(`/chats/${chatId}/pin/${messageId}`);
    return res.data;
  },

  async unpinMessage(chatId: string, messageId: string): Promise<Chat> {
    const res = await httpClient.delete<Chat>(`/chats/${chatId}/pin/${messageId}`);
    return res.data;
  },

  async getMessages(chatId: string, cursor?: string | null, limit = 30): Promise<MessagePage> {
    const res = await httpClient.get<MessagePage>(`/chats/${chatId}/messages`, {
      params: {
        ...(cursor ? { cursor } : {}),
        limit,
      },
    });
    return res.data;
  },

  async syncMissed(chatId: string, afterMessageId?: string | null): Promise<Message[]> {
    const res = await httpClient.get<Message[]>(`/chats/${chatId}/messages/sync`, {
      params: afterMessageId ? { afterMessageId } : undefined,
    });
    return res.data;
  },

  async searchMessages(query: string, chatId?: string): Promise<Message[]> {
    const res = await httpClient.get<Message[]>('/messages/search', {
      params: { q: query, ...(chatId ? { chatId } : {}) },
    });
    return res.data;
  },

  async editMessage(messageId: string, content: string): Promise<Message> {
    const res = await httpClient.patch<Message>(`/messages/${messageId}`, { content });
    return res.data;
  },

  async deleteForMe(messageId: string): Promise<void> {
    await httpClient.delete(`/messages/${messageId}/for-me`);
  },

  async deleteForEveryone(messageId: string): Promise<Message> {
    const res = await httpClient.delete<Message>(`/messages/${messageId}/for-everyone`);
    return res.data;
  },

  async toggleReaction(messageId: string, emoji: string): Promise<Message> {
    const res = await httpClient.post<Message>(`/messages/${messageId}/reactions`, { emoji });
    return res.data;
  },

  async forwardMessage(messageId: string, targetChatIds: string[]): Promise<Message[]> {
    const res = await httpClient.post<Message[]>(`/messages/${messageId}/forward`, {
      targetChatIds,
    });
    return res.data;
  },

  async getSharedMedia(chatId: string, tab: MediaGalleryTab): Promise<Message[]> {
    const res = await httpClient.get<Message[]>(`/chats/${chatId}/media`, {
      params: { tab },
    });
    return res.data;
  },

  async registerFcmToken(token: string): Promise<void> {
    await httpClient.post('/notifications/fcm-token', { token });
  },
};
