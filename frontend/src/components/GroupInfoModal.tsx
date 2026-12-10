import { FormEvent, useEffect, useState } from 'react';
import { LogOut, Shield, ShieldOff, Trash2, UserPlus, X } from 'lucide-react';
import { chatApi } from '../api/chatApi';
import { userApi } from '../api/userApi';
import { useAuthStore } from '../store/authStore';
import { useChatStore } from '../store/chatStore';
import { Chat, UserSummary } from '../types';
import { Avatar } from './Avatar';

interface GroupInfoModalProps {
  open: boolean;
  chat: Chat;
  onClose: () => void;
}

export function GroupInfoModal({ open, chat, onClose }: GroupInfoModalProps) {
  const currentUser = useAuthStore((s) => s.user);
  const upsertChat = useChatStore((s) => s.upsertChat);
  const removeChatLocally = useChatStore((s) => s.removeChatLocally);
  const presenceByUserId = useChatStore((s) => s.presenceByUserId);

  const [name, setName] = useState(chat.name);
  const [avatar, setAvatar] = useState(chat.avatar ?? '');
  const [searchQuery, setSearchQuery] = useState('');
  const [searchResults, setSearchResults] = useState<UserSummary[]>([]);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    setName(chat.name);
    setAvatar(chat.avatar ?? '');
  }, [chat]);

  useEffect(() => {
    if (!open || !searchQuery.trim()) {
      setSearchResults([]);
      return;
    }
    const timer = setTimeout(async () => {
      try {
        const users = await userApi.searchUsers(searchQuery.trim());
        const memberIds = new Set(chat.members.map((m) => m.userId));
        setSearchResults(users.filter((u) => !memberIds.has(u.id)));
      } catch {
        setSearchResults([]);
      }
    }, 250);
    return () => clearTimeout(timer);
  }, [searchQuery, open, chat.members]);

  if (!open || !currentUser) return null;

  const myMembership = chat.members.find((m) => m.userId === currentUser.id);
  const isAdmin = myMembership?.role === 'ADMIN';

  async function handleSaveDetails(e: FormEvent) {
    e.preventDefault();
    setSaving(true);
    setError(null);
    try {
      const updated = await chatApi.updateGroupChat(chat.id, {
        name: name.trim(),
        avatar: avatar.trim(),
      });
      upsertChat(updated);
    } catch (err: unknown) {
      setError(
        (err as { response?: { data?: { message?: string } } })?.response?.data?.message ??
          'Failed to update group'
      );
    } finally {
      setSaving(false);
    }
  }

  async function handleAddMember(userId: string) {
    setError(null);
    try {
      const updated = await chatApi.addGroupMembers(chat.id, [userId]);
      upsertChat(updated);
      setSearchQuery('');
      setSearchResults([]);
    } catch (err: unknown) {
      setError(
        (err as { response?: { data?: { message?: string } } })?.response?.data?.message ??
          'Failed to add member'
      );
    }
  }

  async function handleToggleRole(userId: string, currentRole: 'ADMIN' | 'MEMBER') {
    setError(null);
    try {
      const nextRole = currentRole === 'ADMIN' ? 'MEMBER' : 'ADMIN';
      const updated = await chatApi.updateMemberRole(chat.id, userId, nextRole);
      upsertChat(updated);
    } catch (err: unknown) {
      setError(
        (err as { response?: { data?: { message?: string } } })?.response?.data?.message ??
          'Failed to update role'
      );
    }
  }

  async function handleRemoveMember(userId: string) {
    setError(null);
    try {
      const updated = await chatApi.removeGroupMember(chat.id, userId);
      upsertChat(updated);
    } catch (err: unknown) {
      setError(
        (err as { response?: { data?: { message?: string } } })?.response?.data?.message ??
          'Failed to remove member'
      );
    }
  }

  async function handleLeave() {
    setError(null);
    try {
      await chatApi.leaveGroup(chat.id);
      removeChatLocally(chat.id);
      onClose();
    } catch (err: unknown) {
      setError(
        (err as { response?: { data?: { message?: string } } })?.response?.data?.message ??
          'Failed to leave group'
      );
    }
  }

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/75 p-4 backdrop-blur-sm">
      <div className="max-h-[90vh] w-full max-w-lg overflow-y-auto rounded-2xl border border-slate-800 bg-slate-900 p-6 shadow-2xl">
        <div className="flex items-center justify-between mb-4">
          <h2 className="text-lg font-semibold text-slate-100">Group Details</h2>
          <button
            type="button"
            onClick={onClose}
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-800 hover:text-slate-200"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        {isAdmin ? (
          <form onSubmit={handleSaveDetails} className="mb-5 space-y-3 border-b border-slate-800 pb-5">
            <div>
              <label className="block text-xs font-medium text-slate-400 mb-1">Group Name</label>
              <input
                type="text"
                required
                minLength={2}
                maxLength={80}
                value={name}
                onChange={(e) => setName(e.target.value)}
                className="w-full rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-sm text-slate-100 focus:border-emerald-500 focus:outline-none"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-400 mb-1">Avatar URL</label>
              <input
                type="url"
                value={avatar}
                onChange={(e) => setAvatar(e.target.value)}
                className="w-full rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-sm text-slate-100 focus:border-emerald-500 focus:outline-none"
              />
            </div>
            <button
              type="submit"
              disabled={saving}
              className="rounded-xl bg-emerald-600 px-3.5 py-1.5 text-xs font-medium text-white hover:bg-emerald-500 disabled:opacity-50"
            >
              {saving ? 'Saving...' : 'Update Group Info'}
            </button>
          </form>
        ) : (
          <div className="mb-5 flex items-center gap-3 border-b border-slate-800 pb-4">
            <Avatar name={chat.name} avatarUrl={chat.avatar} size="lg" />
            <div>
              <h3 className="text-base font-semibold text-slate-100">{chat.name}</h3>
              <p className="text-xs text-slate-400">{chat.members.length} members</p>
            </div>
          </div>
        )}

        {isAdmin && (
          <div className="mb-5">
            <label className="block text-xs font-medium text-slate-400 mb-1">Add Member</label>
            <input
              type="text"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder="Search users to add..."
              className="w-full rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-sm text-slate-100 focus:border-emerald-500 focus:outline-none"
            />
            {searchResults.length > 0 && (
              <div className="mt-2 max-h-36 overflow-y-auto rounded-xl border border-slate-800 bg-slate-950 p-1">
                {searchResults.map((u) => (
                  <button
                    key={u.id}
                    type="button"
                    onClick={() => handleAddMember(u.id)}
                    className="flex w-full items-center justify-between rounded-lg px-2.5 py-2 text-left hover:bg-slate-800"
                  >
                    <div className="flex items-center gap-2.5 min-w-0">
                      <Avatar name={u.name} avatarUrl={u.avatarUrl} size="sm" />
                      <span className="text-sm text-slate-100 truncate">{u.name}</span>
                    </div>
                    <UserPlus className="h-4 w-4 text-emerald-400 shrink-0" />
                  </button>
                ))}
              </div>
            )}
          </div>
        )}

        <div>
          <p className="mb-2 text-xs font-semibold uppercase tracking-wider text-slate-400">
            Members ({chat.members.length})
          </p>
          <div className="space-y-1.5">
            {chat.members.map((m) => {
              const presence = presenceByUserId[m.userId];
              const isSelf = m.userId === currentUser.id;
              return (
                <div
                  key={m.userId}
                  className="flex items-center justify-between rounded-xl border border-slate-800/80 bg-slate-950/60 px-3 py-2"
                >
                  <div className="flex items-center gap-2.5 min-w-0">
                    <Avatar name={m.user?.name} avatarUrl={m.user?.avatarUrl} size="sm" />
                    <div className="min-w-0">
                      <div className="flex items-center gap-2">
                        <span className="text-sm font-medium text-slate-100 truncate">
                          {m.user?.name ?? m.userId} {isSelf && '(You)'}
                        </span>
                        {m.role === 'ADMIN' && (
                          <span className="rounded bg-emerald-500/20 px-1.5 py-0.5 text-[10px] font-semibold text-emerald-300">
                            ADMIN
                          </span>
                        )}
                      </div>
                      <p className="text-[11px] text-slate-400">
                        {presence?.status === 'ONLINE'
                          ? 'Online'
                          : presence?.status === 'AWAY'
                          ? 'Away'
                          : 'Offline'}
                      </p>
                    </div>
                  </div>

                  {isAdmin && !isSelf && (
                    <div className="flex items-center gap-1">
                      <button
                        type="button"
                        onClick={() => handleToggleRole(m.userId, m.role)}
                        title={m.role === 'ADMIN' ? 'Demote to Member' : 'Promote to Admin'}
                        className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-800 hover:text-emerald-300"
                      >
                        {m.role === 'ADMIN' ? (
                          <ShieldOff className="h-4 w-4" />
                        ) : (
                          <Shield className="h-4 w-4" />
                        )}
                      </button>
                      <button
                        type="button"
                        onClick={() => handleRemoveMember(m.userId)}
                        title="Remove member"
                        className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-800 hover:text-red-300"
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    </div>
                  )}
                </div>
              );
            })}
          </div>
        </div>

        {error && (
          <p className="mt-4 rounded-lg border border-red-500/30 bg-red-500/10 px-3 py-2 text-sm text-red-300">
            {error}
          </p>
        )}

        <div className="mt-6 flex justify-between border-t border-slate-800 pt-4">
          <button
            type="button"
            onClick={handleLeave}
            className="inline-flex items-center gap-1.5 rounded-xl border border-red-500/30 bg-red-500/10 px-3.5 py-2 text-xs font-medium text-red-300 hover:bg-red-500/20"
          >
            <LogOut className="h-4 w-4" />
            Leave Group
          </button>
          <button
            type="button"
            onClick={onClose}
            className="rounded-xl border border-slate-700 px-4 py-2 text-xs text-slate-300 hover:bg-slate-800"
          >
            Close
          </button>
        </div>
      </div>
    </div>
  );
}
