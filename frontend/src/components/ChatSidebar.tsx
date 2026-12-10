import { useEffect, useState } from 'react';
import {
  BarChart3,
  BellOff,
  BellRing,
  LogOut,
  MessageSquarePlus,
  Search,
  Settings,
  Users,
  Video,
  X,
} from 'lucide-react';
import { authApi } from '../api/authApi';
import { chatApi } from '../api/chatApi';
import { userApi } from '../api/userApi';
import { useAuthStore } from '../store/authStore';
import { useChatStore } from '../store/chatStore';
import { Message, UserSummary } from '../types';
import { formatChatTimestamp } from '../utils/formatters';
import { registerWebPushNotifications } from '../utils/pushNotifications';
import { Avatar } from './Avatar';

interface ChatSidebarProps {
  onOpenProfile: () => void;
  onOpenCreateGroup: () => void;
  onOpenMeetings: () => void;
  onOpenAdmin: () => void;
}

export function ChatSidebar({
  onOpenProfile,
  onOpenCreateGroup,
  onOpenMeetings,
  onOpenAdmin,
}: ChatSidebarProps) {
  const user = useAuthStore((s) => s.user);
  const refreshToken = useAuthStore((s) => s.refreshToken);
  const clearAuth = useAuthStore((s) => s.clearAuth);

  const chats = useChatStore((s) => s.chats);
  const activeChatId = useChatStore((s) => s.activeChatId);
  const presenceByUserId = useChatStore((s) => s.presenceByUserId);
  const loadingChats = useChatStore((s) => s.loadingChats);
  const selectChat = useChatStore((s) => s.selectChat);
  const startDirectChat = useChatStore((s) => s.startDirectChat);
  const resetChat = useChatStore((s) => s.reset);

  const [searchMode, setSearchMode] = useState<'people' | 'messages'>('people');
  const [query, setQuery] = useState('');
  const [userResults, setUserResults] = useState<UserSummary[]>([]);
  const [messageResults, setMessageResults] = useState<Message[]>([]);
  const [searching, setSearching] = useState(false);

  useEffect(() => {
    const trimmed = query.trim();
    if (!trimmed) {
      setUserResults([]);
      setMessageResults([]);
      setSearching(false);
      return;
    }

    const timer = setTimeout(async () => {
      setSearching(true);
      try {
        if (searchMode === 'people') {
          const users = await userApi.searchUsers(trimmed);
          setUserResults(users);
        } else {
          const msgs = await chatApi.searchMessages(trimmed);
          setMessageResults(msgs);
        }
      } catch {
        setUserResults([]);
        setMessageResults([]);
      } finally {
        setSearching(false);
      }
    }, 250);

    return () => clearTimeout(timer);
  }, [query, searchMode]);

  async function handleSelectUser(targetUser: UserSummary) {
    await startDirectChat(targetUser.id);
    setQuery('');
    setUserResults([]);
  }

  async function handleSelectMessageResult(msg: Message) {
    await selectChat(msg.chatId);
    setQuery('');
    setMessageResults([]);
  }

  async function handleLogout() {
    try {
      await authApi.logout(refreshToken);
    } catch {
      // Proceed with local sign-out regardless
    }
    resetChat();
    clearAuth();
  }

  const showingSearch = query.trim().length > 0;

  return (
    <aside className="flex h-full w-full flex-col border-r border-slate-800 bg-slate-900 md:w-80 lg:w-96 shrink-0">
      <div className="flex items-center justify-between border-b border-slate-800 px-4 py-3">
        <div className="flex items-center gap-3 min-w-0">
          <Avatar name={user?.name} avatarUrl={user?.avatarUrl} size="md" />
          <div className="min-w-0">
            <h1 className="text-sm font-semibold text-slate-100 truncate">
              {user?.name ?? 'PulseMeet'}
            </h1>
            <p className="text-xs text-slate-400 truncate">{user?.about ?? 'Available'}</p>
          </div>
        </div>
        <div className="flex items-center gap-1">
          {user?.roles?.includes('ROLE_ADMIN') && (
            <button
              type="button"
              onClick={onOpenAdmin}
              title="Admin analytics"
              aria-label="Admin analytics"
              className="rounded-lg p-2 text-slate-400 hover:bg-slate-800 hover:text-amber-300"
            >
              <BarChart3 className="h-4 w-4" />
            </button>
          )}
          <button
            type="button"
            onClick={onOpenMeetings}
            title="Video meetings & call history"
            aria-label="Video meetings"
            className="rounded-lg p-2 text-slate-400 hover:bg-slate-800 hover:text-emerald-300"
          >
            <Video className="h-4 w-4" />
          </button>
          <button
            type="button"
            onClick={() => void registerWebPushNotifications()}
            title="Enable push notifications"
            className="rounded-lg p-2 text-slate-400 hover:bg-slate-800 hover:text-sky-300"
          >
            <BellRing className="h-4 w-4" />
          </button>
          <button
            type="button"
            onClick={onOpenCreateGroup}
            title="New group chat"
            className="rounded-lg p-2 text-slate-400 hover:bg-slate-800 hover:text-emerald-300"
          >
            <Users className="h-4 w-4" />
          </button>
          <button
            type="button"
            onClick={onOpenProfile}
            title="Profile settings"
            className="rounded-lg p-2 text-slate-400 hover:bg-slate-800 hover:text-slate-100"
          >
            <Settings className="h-4 w-4" />
          </button>
          <button
            type="button"
            onClick={handleLogout}
            title="Sign out"
            className="rounded-lg p-2 text-slate-400 hover:bg-slate-800 hover:text-red-300"
          >
            <LogOut className="h-4 w-4" />
          </button>
        </div>
      </div>

      <div className="p-3 border-b border-slate-800/80 space-y-2">
        <div className="relative">
          <Search className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
          <input
            type="text"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder={
              searchMode === 'people'
                ? 'Search people by name or email...'
                : 'Search message history...'
            }
            className="w-full rounded-xl border border-slate-800 bg-slate-950 py-2 pl-9 pr-8 text-sm text-slate-100 placeholder-slate-500 focus:border-emerald-500 focus:outline-none"
          />
          {query && (
            <button
              type="button"
              onClick={() => setQuery('')}
              className="absolute right-2.5 top-2.5 text-slate-400 hover:text-slate-200"
              aria-label="Clear search"
            >
              <X className="h-4 w-4" />
            </button>
          )}
        </div>

        <div className="flex gap-1 text-xs">
          <button
            type="button"
            onClick={() => setSearchMode('people')}
            className={`flex-1 rounded-lg py-1 font-medium transition ${
              searchMode === 'people'
                ? 'bg-slate-800 text-slate-100'
                : 'text-slate-400 hover:text-slate-200'
            }`}
          >
            People
          </button>
          <button
            type="button"
            onClick={() => setSearchMode('messages')}
            className={`flex-1 rounded-lg py-1 font-medium transition ${
              searchMode === 'messages'
                ? 'bg-slate-800 text-slate-100'
                : 'text-slate-400 hover:text-slate-200'
            }`}
          >
            Messages
          </button>
        </div>
      </div>

      <div className="flex-1 overflow-y-auto">
        {showingSearch ? (
          <div className="p-2">
            <p className="px-2 py-1 text-xs font-medium uppercase tracking-wider text-slate-500">
              {searching
                ? 'Searching...'
                : searchMode === 'people'
                ? 'People'
                : 'Message Matches'}
            </p>
            {searchMode === 'people' ? (
              <>
                {!searching && userResults.length === 0 && (
                  <p className="px-3 py-6 text-center text-sm text-slate-400">
                    No users matched &ldquo;{query.trim()}&rdquo;
                  </p>
                )}
                {userResults.map((person) => (
                  <button
                    key={person.id}
                    type="button"
                    onClick={() => handleSelectUser(person)}
                    className="flex w-full items-center gap-3 rounded-xl px-3 py-2.5 text-left hover:bg-slate-800/70 transition"
                  >
                    <Avatar name={person.name} avatarUrl={person.avatarUrl} size="md" />
                    <div className="min-w-0 flex-1">
                      <p className="text-sm font-medium text-slate-100 truncate">{person.name}</p>
                      <p className="text-xs text-slate-400 truncate">{person.email}</p>
                    </div>
                    <MessageSquarePlus className="h-4 w-4 text-emerald-400 shrink-0" />
                  </button>
                ))}
              </>
            ) : (
              <>
                {!searching && messageResults.length === 0 && (
                  <p className="px-3 py-6 text-center text-sm text-slate-400">
                    No messages matched &ldquo;{query.trim()}&rdquo;
                  </p>
                )}
                {messageResults.map((msg) => (
                  <button
                    key={msg.id}
                    type="button"
                    onClick={() => handleSelectMessageResult(msg)}
                    className="flex w-full flex-col rounded-xl px-3 py-2.5 text-left hover:bg-slate-800/70 transition"
                  >
                    <div className="flex items-center justify-between gap-2">
                      <span className="text-xs font-semibold text-emerald-300">
                        {msg.senderName}
                      </span>
                      <span className="text-[10px] text-slate-500">
                        {formatChatTimestamp(msg.createdAt)}
                      </span>
                    </div>
                    <p className="mt-0.5 text-xs text-slate-300 line-clamp-2">{msg.content}</p>
                  </button>
                ))}
              </>
            )}
          </div>
        ) : (
          <div className="p-2 space-y-1">
            {loadingChats && chats.length === 0 && (
              <p className="px-3 py-8 text-center text-sm text-slate-400">Loading chats...</p>
            )}
            {!loadingChats && chats.length === 0 && (
              <div className="px-4 py-10 text-center">
                <p className="text-sm font-medium text-slate-300">No conversations yet</p>
                <p className="mt-1 text-xs text-slate-500">
                  Search for a teammate above or create a group chat.
                </p>
              </div>
            )}
            {chats.map((chat) => {
              const isActive = chat.id === activeChatId;
              const myMembership = chat.members.find((m) => m.userId === user?.id);
              const peer =
                chat.type === 'DIRECT'
                  ? chat.members.find((m) => m.userId !== user?.id)
                  : undefined;
              const peerPresence = peer ? presenceByUserId[peer.userId]?.status : undefined;

              return (
                <button
                  key={chat.id}
                  type="button"
                  onClick={() => selectChat(chat.id)}
                  className={`flex w-full items-center gap-3 rounded-xl px-3 py-2.5 text-left transition ${
                    isActive
                      ? 'bg-emerald-600/15 border border-emerald-500/30'
                      : 'hover:bg-slate-800/70 border border-transparent'
                  }`}
                >
                  <div className="relative shrink-0">
                    <Avatar name={chat.name} avatarUrl={chat.avatar} size="md" />
                    {peerPresence === 'ONLINE' && (
                      <span
                        title="Online"
                        className="absolute bottom-0 right-0 h-3 w-3 rounded-full border-2 border-slate-900 bg-emerald-400"
                      />
                    )}
                    {peerPresence === 'AWAY' && (
                      <span
                        title="Away"
                        className="absolute bottom-0 right-0 h-3 w-3 rounded-full border-2 border-slate-900 bg-amber-400"
                      />
                    )}
                  </div>
                  <div className="min-w-0 flex-1">
                    <div className="flex items-center justify-between gap-2">
                      <div className="flex items-center gap-1.5 min-w-0">
                        <p className="text-sm font-medium text-slate-100 truncate">{chat.name}</p>
                        {chat.type === 'GROUP' && (
                          <span className="rounded bg-slate-800 px-1 py-0.5 text-[10px] text-slate-400">
                            GRP
                          </span>
                        )}
                        {myMembership?.muted && (
                          <BellOff className="h-3 w-3 text-slate-500 shrink-0" />
                        )}
                      </div>
                      <span className="text-[11px] text-slate-500 shrink-0">
                        {formatChatTimestamp(chat.lastMessage?.createdAt ?? chat.updatedAt)}
                      </span>
                    </div>
                    <div className="mt-0.5 flex items-center justify-between gap-2">
                      <p className="text-xs text-slate-400 truncate">
                        {chat.lastMessage
                          ? chat.lastMessage.contentPreview
                          : 'Say hello to start chatting'}
                      </p>
                      {chat.unreadCount > 0 && (
                        <span className="inline-flex min-w-5 items-center justify-center rounded-full bg-emerald-500 px-1.5 py-0.5 text-[10px] font-bold text-slate-950">
                          {chat.unreadCount > 99 ? '99+' : chat.unreadCount}
                        </span>
                      )}
                    </div>
                  </div>
                </button>
              );
            })}
          </div>
        )}
      </div>
    </aside>
  );
}
