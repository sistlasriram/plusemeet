export interface UserSummary {
  id: string;
  name: string;
  email: string;
  avatarUrl: string | null;
  about: string | null;
  emailVerified: boolean;
  roles: string[];
  blockedUserIds: string[];
  publicKeyJwk?: string | null;
  hasE2eeKeyBackup?: boolean;
  createdAt: string;
}

export type PresenceStatus = 'ONLINE' | 'AWAY' | 'OFFLINE' | 'IN_CALL';

export interface UserPresence {
  userId: string;
  status: PresenceStatus;
  lastSeen: string | null;
}

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  expiresInMs: number;
  user: UserSummary;
}

export interface ApiErrorResponse {
  timestamp: string;
  status: number;
  error: string;
  code: string;
  message: string;
  path: string;
  fieldErrors?: Record<string, string> | null;
}

export type ChatType = 'DIRECT' | 'GROUP';
export type ChatRole = 'ADMIN' | 'MEMBER';
export type MessageType = 'TEXT' | 'IMAGE' | 'VIDEO' | 'FILE' | 'VOICE' | 'POLL' | 'SYSTEM';
export type MediaGalleryTab = 'IMAGES' | 'FILES' | 'LINKS';

export interface ChatMember {
  userId: string;
  role: ChatRole;
  joinedAt: string;
  lastReadMessageId: string | null;
  muted: boolean;
  user: UserSummary | null;
}

export interface LastMessageSnapshot {
  messageId: string;
  senderId: string;
  senderName: string;
  type: MessageType;
  contentPreview: string;
  createdAt: string;
}

export interface Chat {
  id: string;
  type: ChatType;
  name: string;
  avatar: string | null;
  members: ChatMember[];
  pinnedMessageIds: string[];
  unreadCount: number;
  lastMessage: LastMessageSnapshot | null;
  updatedAt: string;
  createdAt: string;
}

export interface Attachment {
  url: string;
  fileName: string;
  mimeType: string;
  sizeBytes: number;
  durationSeconds?: number | null;
}

export interface LinkPreview {
  url: string;
  title: string | null;
  description: string | null;
  imageUrl: string | null;
}

export interface PresignUploadResponse {
  fileId: string;
  provider: string;
  uploadUrl: string;
  method: string;
  fileUrl: string;
  formFields: Record<string, string>;
  expiresAt: string;
}

export interface Reaction {
  emoji: string;
  userIds: string[];
}

export interface ReplySnapshot {
  id: string;
  senderId: string;
  senderName: string;
  type: MessageType;
  contentPreview: string;
  deletedForEveryone: boolean;
}

export interface Message {
  id: string;
  chatId: string;
  senderId: string;
  senderName: string;
  senderAvatarUrl: string | null;
  clientMessageId: string | null;
  type: MessageType;
  content: string;
  attachments?: Attachment[];
  linkPreview?: LinkPreview | null;
  encrypted?: boolean;
  encryptionIv?: string | null;
  decryptedContent?: string;
  pollId?: string | null;
  replyToId: string | null;
  replyTo: ReplySnapshot | null;
  forwardedFrom: string | null;
  mentions: string[];
  reactions: Reaction[];
  deliveredTo: string[];
  seenBy: string[];
  editedAt: string | null;
  deletedForEveryone: boolean;
  createdAt: string;
  pending?: boolean;
}

export interface MessagePage {
  items: Message[];
  nextCursor: string | null;
  hasMore: boolean;
}

export type CallType = 'AUDIO' | 'VIDEO';
export type CallStatus = 'RINGING' | 'ACTIVE' | 'DECLINED' | 'MISSED' | 'ENDED';

export interface IceServerConfig {
  urls: string[];
  username?: string | null;
  credential?: string | null;
}

export interface CallRecord {
  id: string;
  callerId: string;
  calleeId: string;
  peer: UserSummary | null;
  chatId: string | null;
  callType: CallType;
  status: CallStatus;
  startedAt: string;
  answeredAt: string | null;
  endedAt: string | null;
  durationSeconds: number;
}

export type MeetingStatus = 'SCHEDULED' | 'ACTIVE' | 'ENDED';
export type ParticipantState = 'WAITING' | 'ADMITTED' | 'REMOVED';

export interface MeetingParticipant {
  userId: string;
  name: string;
  avatarUrl: string | null;
  state: ParticipantState;
  muted: boolean;
  videoOff: boolean;
  handRaised: boolean;
  joinedAt: string;
}

export interface Meeting {
  id: string;
  code: string;
  title: string;
  hostId: string;
  scheduledAt: string | null;
  status: MeetingStatus;
  waitingRoom: boolean;
  locked: boolean;
  recordingUrl: string | null;
  allowChat: boolean;
  allowScreenShare: boolean;
  muteOnJoin: boolean;
  participants: MeetingParticipant[];
  invitedEmails: string[];
  createdAt: string;
}

export interface MeetingJoinResponse {
  meeting: Meeting;
  participantState: ParticipantState;
  sfuMode: 'livekit' | 'mesh' | 'waiting';
  livekitUrl: string | null;
  livekitToken: string | null;
  iceServers: IceServerConfig[];
}

export interface MeetingChatMessage {
  id: string;
  meetingCode: string;
  senderId: string;
  senderName: string;
  content: string;
  createdAt: string;
}

export type WsEventType =
  | 'MESSAGE_CREATED'
  | 'MESSAGE_UPDATED'
  | 'MESSAGE_DELETED'
  | 'MESSAGE_REACTION'
  | 'MESSAGE_DELIVERED'
  | 'MESSAGE_SEEN'
  | 'TYPING'
  | 'PRESENCE'
  | 'CHAT_UPDATED'
  | 'MENTION_NOTIFICATION'
  | 'CALL_SIGNAL'
  | 'MEETING_UPDATED'
  | 'MEETING_WAITING_ROOM'
  | 'MEETING_SIGNAL'
  | 'MEETING_HAND_RAISE'
  | 'MEETING_REACTION'
  | 'MEETING_CHAT'
  | 'MEETING_MUTE_ALL'
  | 'MEETING_REMOVED'
  | 'MEETING_ENDED'
  | 'POLL_UPDATED'
  | 'WHITEBOARD_EVENT';

export interface PollOption {
  id: string;
  text: string;
  voterIds: string[];
}

export interface Poll {
  id: string;
  chatId: string;
  createdBy: string;
  question: string;
  allowMultiple: boolean;
  closed: boolean;
  options: PollOption[];
  createdAt: string;
}

export interface AiResponse {
  result: string;
  suggestions: string[];
  cached: boolean;
  remainingQuota: number;
}

export interface AdminAnalytics {
  totalUsers: number;
  totalMessages: number;
  totalMeetings: number;
  dailyActiveUsers: number;
  totalCallMinutes: number;
  messagesPerDay: Array<{ date: string; count: number }>;
  topGroups: Array<{ chatId: string; name: string; messageCount: number }>;
}

export interface WsEvent<T = unknown> {
  type: WsEventType;
  chatId: string | null;
  payload: T;
  timestamp: string;
}

export interface OutboxMessage {
  chatId: string;
  content: string;
  type?: MessageType;
  attachments?: Attachment[];
  clientMessageId: string;
  replyToId?: string | null;
  mentions?: string[];
  createdAt: string;
}
