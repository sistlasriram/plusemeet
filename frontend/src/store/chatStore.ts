import { Client, IMessage } from '@stomp/stompjs';
import SockJS from 'sockjs-client';
import { create } from 'zustand';
import { chatApi } from '../api/chatApi';
import { refreshSessionSilently, WS_URL } from '../api/httpClient';
import { userApi } from '../api/userApi';
import { useAuthStore } from './authStore';
import { phase5Api } from '../api/phase5Api';
import { decryptFromPeer } from '../utils/e2eeCrypto';
import {
  Attachment,
  Chat,
  Message,
  MessageType,
  OutboxMessage,
  Poll,
  PresenceStatus,
  UserPresence,
  WsEvent,
} from '../types';

export type WsConnectionStatus = 'disconnected' | 'connecting' | 'connected' | 'error';

interface TypingEntry {
  userId: string;
  userName: string;
  expiresAt: number;
}

interface MentionNotice {
  chatId: string;
  messageId: string;
  senderName: string;
  preview: string;
}

function outboxKey(userId: string | undefined): string {
  return `pulsemeet_outbox_${userId ?? 'anon'}`;
}

function loadOutbox(userId: string | undefined): OutboxMessage[] {
  try {
    const raw = localStorage.getItem(outboxKey(userId));
    return raw ? (JSON.parse(raw) as OutboxMessage[]) : [];
  } catch {
    return [];
  }
}

function saveOutbox(userId: string | undefined, items: OutboxMessage[]) {
  try {
    if (items.length === 0) {
      localStorage.removeItem(outboxKey(userId));
    } else {
      localStorage.setItem(outboxKey(userId), JSON.stringify(items));
    }
  } catch {
    // Ignore storage issues
  }
}

let heartbeatTimer: ReturnType<typeof setInterval> | null = null;
let visibilityHandler: (() => void) | null = null;
let typingCleanupTimer: ReturnType<typeof setInterval> | null = null;

interface ChatState {
  chats: Chat[];
  activeChatId: string | null;
  messagesByChatId: Record<string, Message[]>;
  nextCursorByChatId: Record<string, string | null>;
  hasMoreByChatId: Record<string, boolean>;
  presenceByUserId: Record<string, UserPresence>;
  typingByChatId: Record<string, TypingEntry[]>;
  pollsById: Record<string, Poll>;
  replyingTo: Message | null;
  editingMessage: Message | null;
  mentionNotice: MentionNotice | null;
  loadingChats: boolean;
  loadingMessages: boolean;
  loadingOlder: boolean;
  wsStatus: WsConnectionStatus;
  stompError: string | null;
  stompClient: Client | null;

  loadChats: () => Promise<void>;
  refreshPresences: (chats: Chat[]) => Promise<void>;
  selectChat: (chatId: string) => Promise<void>;
  startDirectChat: (recipientId: string) => Promise<Chat>;
  createGroupChat: (name: string, memberIds: string[], avatar?: string) => Promise<Chat>;
  upsertChat: (chat: Chat) => void;
  removeChatLocally: (chatId: string) => void;
  loadOlderMessages: (chatId: string) => Promise<void>;
  connectStomp: () => void;
  disconnectStomp: () => void;
  sendMessage: (
    chatId: string,
    content: string,
    options?: {
      replyToId?: string | null;
      mentions?: string[];
      attachments?: Attachment[];
      type?: MessageType;
      encrypted?: boolean;
      encryptionIv?: string | null;
    }
  ) => void;
  votePoll: (pollId: string, optionId: string) => Promise<void>;
  sendTyping: (chatId: string, typing: boolean) => void;
  markChatRead: (chatId: string, lastMessageId: string) => void;
  setReplyingTo: (msg: Message | null) => void;
  setEditingMessage: (msg: Message | null) => void;
  dismissMentionNotice: () => void;
  editMessage: (messageId: string, content: string) => Promise<void>;
  deleteMessageForMe: (chatId: string, messageId: string) => Promise<void>;
  deleteMessageForEveryone: (messageId: string) => Promise<void>;
  toggleReaction: (messageId: string, emoji: string) => Promise<void>;
  handleIncomingMessage: (msg: Message) => void;
  handleWsEvent: (evt: WsEvent) => void;
  redecryptActiveChat: () => Promise<void>;
  reset: () => void;
}

export const useChatStore = create<ChatState>((set, get) => ({
  chats: [],
  activeChatId: null,
  messagesByChatId: {},
  nextCursorByChatId: {},
  hasMoreByChatId: {},
  presenceByUserId: {},
  typingByChatId: {},
  pollsById: {},
  replyingTo: null,
  editingMessage: null,
  mentionNotice: null,
  loadingChats: false,
  loadingMessages: false,
  loadingOlder: false,
  wsStatus: 'disconnected',
  stompError: null,
  stompClient: null,

  loadChats: async () => {
    set({ loadingChats: true });
    try {
      const chats = await chatApi.listChats();
      set({ chats, loadingChats: false });
      void get().refreshPresences(chats);
    } catch (err) {
      set({ loadingChats: false });
      throw err;
    }
  },

  refreshPresences: async (chats: Chat[]) => {
    const ids = new Set<string>();
    chats.forEach((c) => c.members.forEach((m) => ids.add(m.userId)));
    if (ids.size === 0) return;
    try {
      const map = await userApi.getPresences(Array.from(ids));
      set((state) => ({
        presenceByUserId: { ...state.presenceByUserId, ...map },
      }));
    } catch {
      // Non-critical presence fetch failure
    }
  },

  selectChat: async (chatId: string) => {
    set({ activeChatId: chatId, replyingTo: null, editingMessage: null });
    const existing = get().messagesByChatId[chatId];
    if (existing !== undefined) {
      const nonPending = existing.filter((m) => !m.pending);
      const last = nonPending[nonPending.length - 1];
      if (last) {
        get().markChatRead(chatId, last.id);
      }
      return;
    }

    set({ loadingMessages: true });
    try {
      const [page, polls] = await Promise.all([
        chatApi.getMessages(chatId, null, 30),
        phase5Api.listChatPolls(chatId).catch(() => [] as Poll[]),
      ]);
      const pollMap: Record<string, Poll> = {};
      polls.forEach((p) => {
        pollMap[p.id] = p;
      });
      const userId = useAuthStore.getState().user?.id;
      const chatObj = get().chats.find((c) => c.id === chatId);
      const peerJwk = chatObj?.members.find((m) => m.userId !== userId)?.user?.publicKeyJwk;

      const decryptedItems = await Promise.all(
        page.items.map(async (m) => {
          if (m.encrypted && m.encryptionIv && userId && peerJwk) {
            const plain = await decryptFromPeer(userId, peerJwk, m.content, m.encryptionIv);
            return { ...m, decryptedContent: plain };
          }
          return m;
        })
      );
      const queued = loadOutbox(userId)
        .filter((o) => o.chatId === chatId)
        .map<Message>((o) => ({
          id: o.clientMessageId,
          chatId: o.chatId,
          senderId: userId ?? '',
          senderName: useAuthStore.getState().user?.name ?? 'You',
          senderAvatarUrl: useAuthStore.getState().user?.avatarUrl ?? null,
          clientMessageId: o.clientMessageId,
          type: o.type ?? 'TEXT',
          content: o.content,
          attachments: o.attachments ?? [],
          replyToId: o.replyToId ?? null,
          replyTo: null,
          forwardedFrom: null,
          mentions: o.mentions ?? [],
          reactions: [],
          deliveredTo: [],
          seenBy: [],
          editedAt: null,
          deletedForEveryone: false,
          createdAt: o.createdAt,
          pending: true,
        }));

      set((state) => ({
        pollsById: { ...state.pollsById, ...pollMap },
        messagesByChatId: {
          ...state.messagesByChatId,
          [chatId]: [...decryptedItems, ...queued],
        },
        nextCursorByChatId: { ...state.nextCursorByChatId, [chatId]: page.nextCursor },
        hasMoreByChatId: { ...state.hasMoreByChatId, [chatId]: page.hasMore },
        loadingMessages: false,
      }));

      const last = page.items[page.items.length - 1];
      if (last) {
        get().markChatRead(chatId, last.id);
      }
    } catch (err) {
      set({ loadingMessages: false });
      throw err;
    }
  },

  startDirectChat: async (recipientId: string) => {
    const chat = await chatApi.createOrGetDirectChat(recipientId);
    get().upsertChat(chat);
    await get().selectChat(chat.id);
    return chat;
  },

  createGroupChat: async (name: string, memberIds: string[], avatar?: string) => {
    const chat = await chatApi.createGroupChat({ name, memberIds, avatar });
    get().upsertChat(chat);
    await get().selectChat(chat.id);
    return chat;
  },

  upsertChat: (chat: Chat) => {
    set((state) => {
      const exists = state.chats.some((c) => c.id === chat.id);
      const updated = exists
        ? state.chats.map((c) => (c.id === chat.id ? chat : c))
        : [chat, ...state.chats];
      return {
        chats: updated.sort(
          (a, b) => new Date(b.updatedAt).getTime() - new Date(a.updatedAt).getTime()
        ),
      };
    });
  },

  removeChatLocally: (chatId: string) => {
    set((state) => ({
      chats: state.chats.filter((c) => c.id !== chatId),
      activeChatId: state.activeChatId === chatId ? null : state.activeChatId,
    }));
  },

  loadOlderMessages: async (chatId: string) => {
    const { hasMoreByChatId, nextCursorByChatId, loadingOlder } = get();
    if (loadingOlder || !hasMoreByChatId[chatId]) {
      return;
    }
    const cursor = nextCursorByChatId[chatId];
    if (!cursor) return;

    set({ loadingOlder: true });
    try {
      const page = await chatApi.getMessages(chatId, cursor, 30);
      set((state) => {
        const current = state.messagesByChatId[chatId] ?? [];
        const existingIds = new Set(current.map((m) => m.id));
        const olderUnique = page.items.filter((m) => !existingIds.has(m.id));
        return {
          messagesByChatId: {
            ...state.messagesByChatId,
            [chatId]: [...olderUnique, ...current],
          },
          nextCursorByChatId: {
            ...state.nextCursorByChatId,
            [chatId]: page.nextCursor,
          },
          hasMoreByChatId: {
            ...state.hasMoreByChatId,
            [chatId]: page.hasMore,
          },
          loadingOlder: false,
        };
      });
    } catch (err) {
      set({ loadingOlder: false });
      throw err;
    }
  },

  connectStomp: () => {
    const existing = get().stompClient;
    if (existing && (existing.active || existing.connected)) {
      return;
    }

    set({ wsStatus: 'connecting', stompError: null });

    const client = new Client({
      webSocketFactory: () => new SockJS(WS_URL),
      reconnectDelay: 3000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      beforeConnect: async () => {
        const token = useAuthStore.getState().accessToken;
        client.connectHeaders = token ? { Authorization: `Bearer ${token}` } : {};
      },
      onConnect: () => {
        set({ wsStatus: 'connected', stompError: null });

        client.subscribe('/user/queue/messages', (frame: IMessage) => {
          try {
            const msg = JSON.parse(frame.body) as Message;
            get().handleIncomingMessage(msg);
          } catch {
            // Ignore malformed frame
          }
        });

        client.subscribe('/user/queue/events', (frame: IMessage) => {
          try {
            const evt = JSON.parse(frame.body) as WsEvent;
            get().handleWsEvent(evt);
          } catch {
            // Ignore malformed event
          }
        });

        client.subscribe('/user/queue/errors', (frame: IMessage) => {
          try {
            const err = JSON.parse(frame.body) as { message?: string };
            set({ stompError: err.message ?? 'WebSocket error' });
          } catch {
            set({ stompError: 'WebSocket error' });
          }
        });

        // Flush offline outbox idempotently
        const userId = useAuthStore.getState().user?.id;
        const queued = loadOutbox(userId);
        if (queued.length > 0) {
          for (const item of queued) {
            client.publish({
              destination: '/app/chat.send',
              body: JSON.stringify({
                chatId: item.chatId,
                content: item.content,
                type: item.type ?? 'TEXT',
                attachments: item.attachments ?? [],
                clientMessageId: item.clientMessageId,
                replyToId: item.replyToId ?? null,
                mentions: item.mentions ?? [],
              }),
            });
          }
          saveOutbox(userId, []);
        }

        // Sync missed messages for any loaded chats
        const loadedChatIds = Object.keys(get().messagesByChatId);
        for (const cid of loadedChatIds) {
          const msgs = (get().messagesByChatId[cid] ?? []).filter((m) => !m.pending);
          const lastId = msgs.length > 0 ? msgs[msgs.length - 1].id : undefined;
          if (lastId) {
            void chatApi
              .syncMissed(cid, lastId)
              .then((missed) => {
                missed.forEach((m) => get().handleIncomingMessage(m));
              })
              .catch(() => {});
          }
        }

        // Presence heartbeat every 20s + visibility listener
        const sendHeartbeat = (status: PresenceStatus) => {
          if (client.connected) {
            client.publish({
              destination: '/app/presence.heartbeat',
              body: JSON.stringify({ status }),
            });
          }
        };
        sendHeartbeat(document.visibilityState === 'hidden' ? 'AWAY' : 'ONLINE');

        if (heartbeatTimer) clearInterval(heartbeatTimer);
        heartbeatTimer = setInterval(() => {
          sendHeartbeat(document.visibilityState === 'hidden' ? 'AWAY' : 'ONLINE');
        }, 20000);

        if (visibilityHandler) {
          document.removeEventListener('visibilitychange', visibilityHandler);
        }
        visibilityHandler = () => {
          sendHeartbeat(document.visibilityState === 'hidden' ? 'AWAY' : 'ONLINE');
        };
        document.addEventListener('visibilitychange', visibilityHandler);

        if (typingCleanupTimer) clearInterval(typingCleanupTimer);
        typingCleanupTimer = setInterval(() => {
          const now = Date.now();
          set((state) => {
            const next: Record<string, TypingEntry[]> = {};
            let changed = false;
            for (const [cid, list] of Object.entries(state.typingByChatId)) {
              const filtered = list.filter((t) => t.expiresAt > now);
              if (filtered.length !== list.length) changed = true;
              if (filtered.length > 0) next[cid] = filtered;
            }
            return changed ? { typingByChatId: next } : state;
          });
        }, 2000);
      },
      onStompError: async () => {
        set({
          wsStatus: 'error',
          stompError: 'Realtime authentication failed, refreshing session...',
        });
        try {
          await refreshSessionSilently();
        } catch {
          set({ stompError: 'Realtime connection unauthorized' });
        }
      },
      onWebSocketClose: () => {
        const currentClient = get().stompClient;
        if (currentClient && currentClient.active) {
          set({ wsStatus: 'connecting' });
        } else {
          set({ wsStatus: 'disconnected' });
        }
      },
    });

    client.activate();
    set({ stompClient: client });
  },

  disconnectStomp: () => {
    if (heartbeatTimer) {
      clearInterval(heartbeatTimer);
      heartbeatTimer = null;
    }
    if (typingCleanupTimer) {
      clearInterval(typingCleanupTimer);
      typingCleanupTimer = null;
    }
    if (visibilityHandler) {
      document.removeEventListener('visibilitychange', visibilityHandler);
      visibilityHandler = null;
    }
    const client = get().stompClient;
    if (client) {
      client.deactivate();
    }
    set({ stompClient: null, wsStatus: 'disconnected' });
  },

  sendMessage: (chatId, content, options) => {
    const trimmed = content.trim();
    const attachments = options?.attachments ?? [];
    if (!trimmed && attachments.length === 0) return;

    const clientMessageId =
      typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function'
        ? crypto.randomUUID()
        : `${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;

    const client = get().stompClient;
    const user = useAuthStore.getState().user;
    const msgType = options?.type ?? (attachments.length === 0 ? 'TEXT' : undefined);

    if (!client || !client.connected) {
      const item: OutboxMessage = {
        chatId,
        content: trimmed,
        type: msgType,
        attachments,
        clientMessageId,
        replyToId: options?.replyToId ?? null,
        mentions: options?.mentions ?? [],
        createdAt: new Date().toISOString(),
      };
      const existing = loadOutbox(user?.id);
      saveOutbox(user?.id, [...existing, item]);

      const pendingMsg: Message = {
        id: clientMessageId,
        chatId,
        senderId: user?.id ?? '',
        senderName: user?.name ?? 'You',
        senderAvatarUrl: user?.avatarUrl ?? null,
        clientMessageId,
        type: msgType ?? 'FILE',
        content: trimmed,
        attachments,
        replyToId: options?.replyToId ?? null,
        replyTo: null,
        forwardedFrom: null,
        mentions: options?.mentions ?? [],
        reactions: [],
        deliveredTo: [],
        seenBy: [],
        editedAt: null,
        deletedForEveryone: false,
        createdAt: item.createdAt,
        pending: true,
      };
      set((state) => ({
        messagesByChatId: {
          ...state.messagesByChatId,
          [chatId]: [...(state.messagesByChatId[chatId] ?? []), pendingMsg],
        },
        replyingTo: null,
      }));
      return;
    }

    client.publish({
      destination: '/app/chat.send',
      body: JSON.stringify({
        chatId,
        content: trimmed,
        type: msgType,
        attachments,
        clientMessageId,
        replyToId: options?.replyToId ?? null,
        mentions: options?.mentions ?? [],
        encrypted: Boolean(options?.encrypted),
        encryptionIv: options?.encryptionIv ?? null,
      }),
    });
    set({ replyingTo: null });
  },

  votePoll: async (pollId, optionId) => {
    const updated = await phase5Api.votePoll(pollId, optionId);
    set((state) => ({
      pollsById: { ...state.pollsById, [updated.id]: updated },
    }));
  },

  sendTyping: (chatId: string, typing: boolean) => {
    const client = get().stompClient;
    if (!client || !client.connected) return;
    client.publish({
      destination: '/app/chat.typing',
      body: JSON.stringify({ chatId, typing }),
    });
  },

  markChatRead: (chatId: string, lastMessageId: string) => {
    set((state) => ({
      chats: state.chats.map((c) => (c.id === chatId ? { ...c, unreadCount: 0 } : c)),
    }));
    const client = get().stompClient;
    if (client && client.connected) {
      client.publish({
        destination: '/app/chat.seen',
        body: JSON.stringify({ chatId, messageId: lastMessageId }),
      });
    } else {
      void chatApi.markRead(chatId, lastMessageId).catch(() => {});
    }
  },

  setReplyingTo: (msg) => set({ replyingTo: msg, editingMessage: null }),
  setEditingMessage: (msg) => set({ editingMessage: msg, replyingTo: null }),
  dismissMentionNotice: () => set({ mentionNotice: null }),

  editMessage: async (messageId, content) => {
    const updated = await chatApi.editMessage(messageId, content);
    set((state) => ({
      editingMessage: null,
      messagesByChatId: {
        ...state.messagesByChatId,
        [updated.chatId]: (state.messagesByChatId[updated.chatId] ?? []).map((m) =>
          m.id === updated.id ? updated : m
        ),
      },
    }));
  },

  deleteMessageForMe: async (chatId, messageId) => {
    await chatApi.deleteForMe(messageId);
    set((state) => ({
      messagesByChatId: {
        ...state.messagesByChatId,
        [chatId]: (state.messagesByChatId[chatId] ?? []).filter((m) => m.id !== messageId),
      },
    }));
  },

  deleteMessageForEveryone: async (messageId) => {
    const updated = await chatApi.deleteForEveryone(messageId);
    set((state) => ({
      messagesByChatId: {
        ...state.messagesByChatId,
        [updated.chatId]: (state.messagesByChatId[updated.chatId] ?? []).map((m) =>
          m.id === updated.id ? updated : m
        ),
      },
    }));
  },

  toggleReaction: async (messageId, emoji) => {
    const updated = await chatApi.toggleReaction(messageId, emoji);
    set((state) => ({
      messagesByChatId: {
        ...state.messagesByChatId,
        [updated.chatId]: (state.messagesByChatId[updated.chatId] ?? []).map((m) =>
          m.id === updated.id ? updated : m
        ),
      },
    }));
  },

  handleIncomingMessage: (msg: Message) => {
    const currentUserId = useAuthStore.getState().user?.id;
    const isActive = get().activeChatId === msg.chatId;
    const chatObj = get().chats.find((c) => c.id === msg.chatId);
    const chatExists = Boolean(chatObj);

    if (msg.encrypted && msg.encryptionIv && currentUserId) {
      const peerJwk = chatObj?.members.find((m) => m.userId !== currentUserId)?.user?.publicKeyJwk;
      if (peerJwk) {
        void decryptFromPeer(currentUserId, peerJwk, msg.content, msg.encryptionIv).then(
          (plain) => {
            set((state) => ({
              messagesByChatId: {
                ...state.messagesByChatId,
                [msg.chatId]: (state.messagesByChatId[msg.chatId] ?? []).map((m) =>
                  m.id === msg.id ? { ...m, decryptedContent: plain } : m
                ),
              },
            }));
          }
        );
      }
    }

    if (msg.type === 'POLL') {
      void phase5Api
        .listChatPolls(msg.chatId)
        .then((polls) => {
          set((state) => {
            const next = { ...state.pollsById };
            polls.forEach((p) => {
              next[p.id] = p;
            });
            return { pollsById: next };
          });
        })
        .catch(() => {});
    }

    set((state) => {
      const existingList = state.messagesByChatId[msg.chatId] ?? [];
      let replacedPending = false;
      const mapped = existingList.map((m) => {
        if (
          m.id === msg.id ||
          (msg.clientMessageId && m.clientMessageId === msg.clientMessageId)
        ) {
          replacedPending = true;
          return msg;
        }
        return m;
      });

      const updatedMessages = replacedPending ? mapped : [...mapped, msg];

      const updatedChats = state.chats
        .map((c) => {
          if (c.id !== msg.chatId) return c;
          const incUnread =
            msg.senderId !== currentUserId && !isActive && !replacedPending ? 1 : 0;
          return {
            ...c,
            unreadCount: isActive ? 0 : (c.unreadCount ?? 0) + incUnread,
            updatedAt: msg.createdAt,
            lastMessage: {
              messageId: msg.id,
              senderId: msg.senderId,
              senderName: msg.senderName,
              type: msg.type,
              contentPreview: msg.deletedForEveryone
                ? 'This message was deleted'
                : msg.content.length > 120
                ? msg.content.slice(0, 120) + '...'
                : msg.content,
              createdAt: msg.createdAt,
            },
          };
        })
        .sort((a, b) => new Date(b.updatedAt).getTime() - new Date(a.updatedAt).getTime());

      return {
        messagesByChatId: {
          ...state.messagesByChatId,
          [msg.chatId]: updatedMessages,
        },
        chats: updatedChats,
      };
    });

    if (!chatExists) {
      void get().loadChats();
    }

    // Send delivered or seen receipt when message is from a peer
    if (msg.senderId !== currentUserId) {
      const client = get().stompClient;
      if (isActive && document.visibilityState === 'visible') {
        get().markChatRead(msg.chatId, msg.id);
      } else if (client && client.connected) {
        client.publish({
          destination: '/app/chat.delivered',
          body: JSON.stringify({ chatId: msg.chatId, messageId: msg.id }),
        });
      }
    }
  },

  handleWsEvent: (evt: WsEvent) => {
    switch (evt.type) {
      case 'MESSAGE_UPDATED':
      case 'MESSAGE_DELETED':
      case 'MESSAGE_REACTION': {
        const msg = evt.payload as Message;
        set((state) => ({
          messagesByChatId: {
            ...state.messagesByChatId,
            [msg.chatId]: (state.messagesByChatId[msg.chatId] ?? []).map((m) =>
              m.id === msg.id ? msg : m
            ),
          },
        }));
        break;
      }
      case 'MESSAGE_DELIVERED': {
        const p = evt.payload as { chatId: string; messageId: string; userId: string };
        set((state) => ({
          messagesByChatId: {
            ...state.messagesByChatId,
            [p.chatId]: (state.messagesByChatId[p.chatId] ?? []).map((m) =>
              m.deliveredTo.includes(p.userId)
                ? m
                : { ...m, deliveredTo: [...m.deliveredTo, p.userId] }
            ),
          },
        }));
        break;
      }
      case 'MESSAGE_SEEN': {
        const p = evt.payload as { chatId: string; lastReadMessageId: string; userId: string };
        set((state) => {
          const list = state.messagesByChatId[p.chatId] ?? [];
          const targetIdx = list.findIndex((m) => m.id === p.lastReadMessageId);
          return {
            messagesByChatId: {
              ...state.messagesByChatId,
              [p.chatId]: list.map((m, idx) => {
                if (targetIdx !== -1 && idx > targetIdx) return m;
                const delivered = m.deliveredTo.includes(p.userId)
                  ? m.deliveredTo
                  : [...m.deliveredTo, p.userId];
                const seen = m.seenBy.includes(p.userId) ? m.seenBy : [...m.seenBy, p.userId];
                return { ...m, deliveredTo: delivered, seenBy: seen };
              }),
            },
          };
        });
        break;
      }
      case 'TYPING': {
        const p = evt.payload as {
          chatId: string;
          userId: string;
          userName: string;
          typing: boolean;
        };
        set((state) => {
          const current = state.typingByChatId[p.chatId] ?? [];
          const withoutUser = current.filter((t) => t.userId !== p.userId);
          const nextList = p.typing
            ? [...withoutUser, { userId: p.userId, userName: p.userName, expiresAt: Date.now() + 5500 }]
            : withoutUser;
          return {
            typingByChatId: {
              ...state.typingByChatId,
              [p.chatId]: nextList,
            },
          };
        });
        break;
      }
      case 'PRESENCE': {
        const p = evt.payload as UserPresence;
        set((state) => ({
          presenceByUserId: {
            ...state.presenceByUserId,
            [p.userId]: p,
          },
        }));
        break;
      }
      case 'CHAT_UPDATED': {
        void get().loadChats();
        break;
      }
      case 'MENTION_NOTIFICATION': {
        const p = evt.payload as MentionNotice;
        set({ mentionNotice: p });
        break;
      }
      case 'CALL_SIGNAL': {
        window.dispatchEvent(new CustomEvent('pulsemeet:call-signal', { detail: evt.payload }));
        break;
      }
      case 'POLL_UPDATED': {
        const poll = evt.payload as Poll;
        set((state) => ({
          pollsById: { ...state.pollsById, [poll.id]: poll },
        }));
        break;
      }
      case 'MEETING_UPDATED':
      case 'MEETING_WAITING_ROOM':
      case 'MEETING_SIGNAL':
      case 'MEETING_HAND_RAISE':
      case 'MEETING_REACTION':
      case 'MEETING_CHAT':
      case 'MEETING_MUTE_ALL':
      case 'MEETING_REMOVED':
      case 'MEETING_ENDED':
      case 'WHITEBOARD_EVENT': {
        window.dispatchEvent(new CustomEvent('pulsemeet:ws-event', { detail: evt }));
        break;
      }
      default:
        break;
    }
  },

  redecryptActiveChat: async () => {
    const activeChatId = get().activeChatId;
    const userId = useAuthStore.getState().user?.id;
    if (!activeChatId || !userId) return;
    const chatObj = get().chats.find((c) => c.id === activeChatId);
    const peerMember = chatObj?.members.find((m) => m.userId !== userId);
    let peerJwk = peerMember?.user?.publicKeyJwk ?? null;
    if (!peerJwk && peerMember) {
      peerJwk = await phase5Api.getPeerE2eePublicKey(peerMember.userId).catch(() => null);
    }
    if (!peerJwk) return;

    const current = get().messagesByChatId[activeChatId] ?? [];
    const updated = await Promise.all(
      current.map(async (m) => {
        if (m.encrypted && m.encryptionIv) {
          const plain = await decryptFromPeer(userId, peerJwk, m.content, m.encryptionIv);
          return { ...m, decryptedContent: plain };
        }
        return m;
      })
    );
    set((state) => ({
      messagesByChatId: {
        ...state.messagesByChatId,
        [activeChatId]: updated,
      },
    }));
  },

  reset: () => {
    get().disconnectStomp();
    set({
      chats: [],
      activeChatId: null,
      messagesByChatId: {},
      nextCursorByChatId: {},
      hasMoreByChatId: {},
      presenceByUserId: {},
      typingByChatId: {},
      replyingTo: null,
      editingMessage: null,
      mentionNotice: null,
      loadingChats: false,
      loadingMessages: false,
      loadingOlder: false,
      wsStatus: 'disconnected',
      stompError: null,
      stompClient: null,
    });
  },
}));
