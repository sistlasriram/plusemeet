import { httpClient } from './httpClient';
import { CallRecord, IceServerConfig, Meeting, MeetingJoinResponse } from '../types';

export const rtcApi = {
  async getIceServers(): Promise<IceServerConfig[]> {
    const res = await httpClient.get<IceServerConfig[]>('/calls/ice-servers');
    return res.data;
  },

  async getCallHistory(limit = 30): Promise<CallRecord[]> {
    const res = await httpClient.get<CallRecord[]>('/calls/history', { params: { limit } });
    return res.data;
  },

  async createMeeting(payload: {
    title: string;
    scheduledAt?: string | null;
    waitingRoom: boolean;
    muteOnJoin: boolean;
    invitedEmails?: string[];
  }): Promise<Meeting> {
    const res = await httpClient.post<Meeting>('/meetings', payload);
    return res.data;
  },

  async listMeetings(): Promise<Meeting[]> {
    const res = await httpClient.get<Meeting[]>('/meetings');
    return res.data;
  },

  async getMeeting(code: string): Promise<Meeting> {
    const res = await httpClient.get<Meeting>(`/meetings/${code}`);
    return res.data;
  },

  async joinMeeting(code: string): Promise<MeetingJoinResponse> {
    const res = await httpClient.post<MeetingJoinResponse>(`/meetings/${code}/join`);
    return res.data;
  },

  async leaveMeeting(code: string): Promise<void> {
    await httpClient.post(`/meetings/${code}/leave`);
  },

  async admitParticipant(code: string, userId: string): Promise<Meeting> {
    const res = await httpClient.post<Meeting>(`/meetings/${code}/admit/${userId}`);
    return res.data;
  },

  async rejectParticipant(code: string, userId: string): Promise<Meeting> {
    const res = await httpClient.post<Meeting>(`/meetings/${code}/reject/${userId}`);
    return res.data;
  },

  async removeParticipant(code: string, userId: string): Promise<Meeting> {
    const res = await httpClient.post<Meeting>(`/meetings/${code}/remove/${userId}`);
    return res.data;
  },

  async muteAll(code: string): Promise<Meeting> {
    const res = await httpClient.post<Meeting>(`/meetings/${code}/mute-all`);
    return res.data;
  },

  async setLocked(code: string, enabled: boolean): Promise<Meeting> {
    const res = await httpClient.post<Meeting>(`/meetings/${code}/lock`, { enabled });
    return res.data;
  },

  async setWaitingRoom(code: string, enabled: boolean): Promise<Meeting> {
    const res = await httpClient.post<Meeting>(`/meetings/${code}/waiting-room`, { enabled });
    return res.data;
  },

  async transferHost(code: string, newHostId: string): Promise<Meeting> {
    const res = await httpClient.post<Meeting>(`/meetings/${code}/transfer-host/${newHostId}`);
    return res.data;
  },

  async endMeeting(code: string): Promise<Meeting> {
    const res = await httpClient.post<Meeting>(`/meetings/${code}/end`);
    return res.data;
  },

  async attachRecording(code: string, recordingUrl: string): Promise<Meeting> {
    const res = await httpClient.post<Meeting>(`/meetings/${code}/recording`, { recordingUrl });
    return res.data;
  },
};
