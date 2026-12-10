import { useState } from 'react';
import { Check, Forward, X } from 'lucide-react';
import { chatApi } from '../api/chatApi';
import { useChatStore } from '../store/chatStore';
import { Message } from '../types';
import { Avatar } from './Avatar';

interface ForwardModalProps {
  message: Message | null;
  onClose: () => void;
}

export function ForwardModal({ message, onClose }: ForwardModalProps) {
  const chats = useChatStore((s) => s.chats);
  const [selectedIds, setSelectedIds] = useState<string[]>([]);
  const [sending, setSending] = useState(false);

  if (!message) return null;

  function toggleChat(chatId: string) {
    setSelectedIds((prev) =>
      prev.includes(chatId) ? prev.filter((id) => id !== chatId) : [...prev, chatId]
    );
  }

  async function handleForward() {
    if (!message || selectedIds.length === 0) return;
    setSending(true);
    try {
      await chatApi.forwardMessage(message.id, selectedIds);
      setSelectedIds([]);
      onClose();
    } finally {
      setSending(false);
    }
  }

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/75 p-4 backdrop-blur-sm">
      <div className="w-full max-w-md rounded-2xl border border-slate-800 bg-slate-900 p-5 shadow-2xl">
        <div className="flex items-center justify-between mb-3">
          <div className="flex items-center gap-2">
            <Forward className="h-5 w-5 text-emerald-400" />
            <h2 className="text-base font-semibold text-slate-100">Forward Message</h2>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="rounded-lg p-1 text-slate-400 hover:bg-slate-800"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <p className="mb-3 rounded-xl border border-slate-800 bg-slate-950 px-3 py-2 text-xs text-slate-300 truncate">
          {message.content}
        </p>

        <div className="max-h-60 overflow-y-auto space-y-1">
          {chats.map((chat) => {
            const isSelected = selectedIds.includes(chat.id);
            return (
              <button
                key={chat.id}
                type="button"
                onClick={() => toggleChat(chat.id)}
                className="flex w-full items-center gap-3 rounded-xl px-3 py-2 text-left hover:bg-slate-800"
              >
                <Avatar name={chat.name} avatarUrl={chat.avatar} size="sm" />
                <span className="flex-1 text-sm text-slate-100 truncate">{chat.name}</span>
                {isSelected && <Check className="h-4 w-4 text-emerald-400" />}
              </button>
            );
          })}
        </div>

        <div className="mt-4 flex justify-end gap-2">
          <button
            type="button"
            onClick={onClose}
            className="rounded-xl border border-slate-700 px-4 py-2 text-xs text-slate-300 hover:bg-slate-800"
          >
            Cancel
          </button>
          <button
            type="button"
            disabled={sending || selectedIds.length === 0}
            onClick={handleForward}
            className="rounded-xl bg-emerald-600 px-4 py-2 text-xs font-medium text-white hover:bg-emerald-500 disabled:opacity-50"
          >
            {sending ? 'Forwarding...' : `Forward (${selectedIds.length})`}
          </button>
        </div>
      </div>
    </div>
  );
}
