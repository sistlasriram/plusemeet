import { useEffect, useLayoutEffect, useRef, useState } from 'react';
import {
  Check,
  CheckCheck,
  Clock,
  Download,
  Edit2,
  ExternalLink,
  Eye,
  FileText,
  Flag,
  Forward,
  Languages,
  Lock,
  Pin,
  Reply,
  SmilePlus,
  Trash2,
} from 'lucide-react';
import { resolveApiAssetUrl } from '../api/httpClient';
import { Attachment, Chat, Message, Poll } from '../types';
import { formatTime } from '../utils/formatters';
import { PollCard } from './PollCard';
import { VoiceMessagePlayer } from './VoiceMessagePlayer';

const QUICK_EMOJIS = ['👍', '❤️', '😂', '😮', '😢', '🙏'];

interface MessageListProps {
  chatId: string;
  chat?: Chat | null;
  currentUserId: string;
  messages: Message[];
  pollsById?: Record<string, Poll>;
  hasMore: boolean;
  loading: boolean;
  loadingOlder: boolean;
  onLoadOlder: (chatId: string) => void;
  onReply?: (msg: Message) => void;
  onEdit?: (msg: Message) => void;
  onDeleteForMe?: (msg: Message) => void;
  onDeleteForEveryone?: (msg: Message) => void;
  onReact?: (msg: Message, emoji: string) => void;
  onForward?: (msg: Message) => void;
  onTogglePin?: (msg: Message, isPinned: boolean) => void;
  onReport?: (msg: Message) => void;
  onPreviewAttachment?: (att: Attachment) => void;
  onVotePoll?: (pollId: string, optionId: string) => void;
  onTranslate?: (msg: Message) => void;
}

export function MessageList({
  chatId,
  chat,
  currentUserId,
  messages,
  pollsById = {},
  hasMore,
  loading,
  loadingOlder,
  onLoadOlder,
  onReply,
  onEdit,
  onDeleteForMe,
  onDeleteForEveryone,
  onReact,
  onForward,
  onTogglePin,
  onReport,
  onPreviewAttachment,
  onVotePoll,
  onTranslate,
}: MessageListProps) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const prevScrollHeightRef = useRef<number>(0);
  const wasLoadingOlderRef = useRef<boolean>(false);
  const lastNewestIdRef = useRef<string | null>(null);
  const [openMenuId, setOpenMenuId] = useState<string | null>(null);
  const [readReceiptMsgId, setReadReceiptMsgId] = useState<string | null>(null);

  useLayoutEffect(() => {
    const el = containerRef.current;
    if (!el) return;

    const newestId = messages.length > 0 ? messages[messages.length - 1].id : null;

    if (wasLoadingOlderRef.current && !loadingOlder) {
      const diff = el.scrollHeight - prevScrollHeightRef.current;
      if (diff > 0) {
        el.scrollTop = diff;
      }
      wasLoadingOlderRef.current = false;
    } else if (newestId && newestId !== lastNewestIdRef.current) {
      el.scrollTop = el.scrollHeight;
    }

    lastNewestIdRef.current = newestId;
  }, [messages, loadingOlder, chatId]);

  useEffect(() => {
    lastNewestIdRef.current = null;
    setOpenMenuId(null);
    setReadReceiptMsgId(null);
  }, [chatId]);

  function handleScroll() {
    const el = containerRef.current;
    if (!el || !hasMore || loadingOlder) return;
    if (el.scrollTop < 60) {
      prevScrollHeightRef.current = el.scrollHeight;
      wasLoadingOlderRef.current = true;
      onLoadOlder(chatId);
    }
  }

  function handleManualLoadOlder() {
    const el = containerRef.current;
    if (el) {
      prevScrollHeightRef.current = el.scrollHeight;
      wasLoadingOlderRef.current = true;
    }
    onLoadOlder(chatId);
  }

  if (loading) {
    return (
      <div className="flex flex-1 items-center justify-center text-sm text-slate-400">
        Loading messages...
      </div>
    );
  }

  const pinnedIds = new Set(chat?.pinnedMessageIds ?? []);
  const pinnedMessages = messages.filter((m) => pinnedIds.has(m.id));
  const myRole = chat?.members.find((m) => m.userId === currentUserId)?.role;
  const memberNameMap = new Map(
    (chat?.members ?? []).map((m) => [m.userId, m.user?.name ?? m.userId])
  );

  return (
    <div className="flex flex-1 flex-col min-h-0">
      {pinnedMessages.length > 0 && (
        <div className="flex items-center justify-between gap-2 border-b border-slate-800 bg-slate-900/70 px-4 py-2 text-xs">
          <div className="flex items-center gap-2 min-w-0">
            <Pin className="h-3.5 w-3.5 text-amber-400 shrink-0" />
            <span className="font-medium text-amber-300 shrink-0">
              Pinned ({pinnedMessages.length}):
            </span>
            <span className="truncate text-slate-300">
              {pinnedMessages[pinnedMessages.length - 1].content || '[Attachment]'}
            </span>
          </div>
        </div>
      )}

      <div
        ref={containerRef}
        onScroll={handleScroll}
        data-testid="message-list"
        className="flex-1 overflow-y-auto px-4 py-4 space-y-3"
      >
        {hasMore && (
          <div className="flex justify-center pb-2">
            <button
              type="button"
              onClick={handleManualLoadOlder}
              disabled={loadingOlder}
              className="rounded-full border border-slate-700 bg-slate-900 px-3 py-1 text-xs text-slate-300 hover:bg-slate-800 disabled:opacity-50"
            >
              {loadingOlder ? 'Loading older messages...' : 'Load older messages'}
            </button>
          </div>
        )}

        {messages.length === 0 ? (
          <div className="flex h-full items-center justify-center text-center">
            <p className="text-sm text-slate-500">No messages yet. Send the first message below.</p>
          </div>
        ) : (
          messages.map((msg) => {
            const isMine = msg.senderId === currentUserId;
            const isPinned = pinnedIds.has(msg.id);
            const otherReaders = (msg.seenBy ?? []).filter((uid) => uid !== msg.senderId);
            const otherDelivered = (msg.deliveredTo ?? []).filter((uid) => uid !== msg.senderId);
            const canDeleteForEveryone =
              !msg.deletedForEveryone &&
              !msg.pending &&
              (isMine || (chat?.type === 'GROUP' && myRole === 'ADMIN'));

            return (
              <div
                key={msg.id}
                className={`group flex flex-col ${isMine ? 'items-end' : 'items-start'}`}
              >
                <div className="relative max-w-[78%]">
                  <div
                    className={`rounded-2xl px-4 py-2.5 shadow-sm ${
                      isMine
                        ? 'bg-emerald-600 text-white rounded-br-sm'
                        : 'bg-slate-800 text-slate-100 rounded-bl-sm'
                    }`}
                  >
                    {chat?.type === 'GROUP' && !isMine && (
                      <p className="mb-0.5 text-[11px] font-semibold text-emerald-300">
                        {msg.senderName}
                      </p>
                    )}

                    {msg.forwardedFrom && !msg.deletedForEveryone && (
                      <p className="mb-1 flex items-center gap-1 text-[10px] italic opacity-80">
                        <Forward className="h-3 w-3" /> Forwarded
                      </p>
                    )}

                    {msg.replyTo && !msg.deletedForEveryone && (
                      <div
                        className={`mb-2 rounded-lg border-l-2 px-2.5 py-1 text-xs ${
                          isMine
                            ? 'border-emerald-200 bg-emerald-700/60 text-emerald-50'
                            : 'border-emerald-400 bg-slate-900/70 text-slate-300'
                        }`}
                      >
                        <p className="font-semibold text-[11px]">{msg.replyTo.senderName}</p>
                        <p className="truncate opacity-85">{msg.replyTo.contentPreview}</p>
                      </div>
                    )}

                    {!msg.deletedForEveryone &&
                      msg.attachments &&
                      msg.attachments.length > 0 && (
                        <div className="mb-2 space-y-2">
                          {msg.attachments.map((att, idx) => {
                            if (att.mimeType.startsWith('image/')) {
                              return (
                                <button
                                  key={idx}
                                  type="button"
                                  onClick={() => onPreviewAttachment?.(att)}
                                  className="block overflow-hidden rounded-xl border border-black/20"
                                >
                                  <img
                                    src={resolveApiAssetUrl(att.url)}
                                    alt={att.fileName}
                                    className="max-h-64 max-w-full object-cover"
                                  />
                                </button>
                              );
                            }
                            if (att.mimeType.startsWith('video/')) {
                              return (
                                <video
                                  key={idx}
                                  src={resolveApiAssetUrl(att.url)}
                                  controls
                                  className="max-h-64 max-w-full rounded-xl"
                                />
                              );
                            }
                            if (
                              msg.type === 'VOICE' ||
                              att.mimeType.startsWith('audio/')
                            ) {
                              return (
                                <VoiceMessagePlayer
                                  key={idx}
                                  src={resolveApiAssetUrl(att.url)}
                                  durationSeconds={att.durationSeconds}
                                  isMine={isMine}
                                />
                              );
                            }
                            const isPdf = att.mimeType === 'application/pdf';
                            return (
                              <div
                                key={idx}
                                className={`flex items-center justify-between gap-3 rounded-xl px-3 py-2 text-xs ${
                                  isMine ? 'bg-emerald-700/70' : 'bg-slate-900/80'
                                }`}
                              >
                                <div className="flex items-center gap-2 min-w-0">
                                  <FileText className="h-4 w-4 shrink-0" />
                                  <div className="min-w-0">
                                    <p className="font-medium truncate">{att.fileName}</p>
                                    <p className="text-[10px] opacity-80">
                                      {Math.max(1, Math.round(att.sizeBytes / 1024))} KB
                                    </p>
                                  </div>
                                </div>
                                <div className="flex items-center gap-1.5 shrink-0">
                                  {isPdf && onPreviewAttachment && (
                                    <button
                                      type="button"
                                      onClick={() => onPreviewAttachment(att)}
                                      className="rounded-lg bg-black/20 px-2 py-1 text-[11px] hover:bg-black/35"
                                    >
                                      Preview
                                    </button>
                                  )}
                                  <a
                                    href={resolveApiAssetUrl(att.url)}
                                    download={att.fileName}
                                    aria-label={`Download ${att.fileName}`}
                                    className="rounded-lg bg-black/20 p-1 hover:bg-black/35"
                                  >
                                    <Download className="h-3.5 w-3.5" />
                                  </a>
                                </div>
                              </div>
                            );
                          })}
                        </div>
                      )}

                    {msg.deletedForEveryone ? (
                      <p className="italic text-sm opacity-75">This message was deleted</p>
                    ) : msg.type === 'POLL' && msg.pollId && pollsById[msg.pollId] ? (
                      <PollCard
                        poll={pollsById[msg.pollId]}
                        currentUserId={currentUserId}
                        onVote={(pid, oid) => onVotePoll?.(pid, oid)}
                      />
                    ) : (
                      (msg.decryptedContent ?? msg.content) && (
                        <p className="whitespace-pre-wrap break-words text-sm leading-relaxed">
                          {msg.decryptedContent ?? msg.content}
                        </p>
                      )
                    )}

                    {!msg.deletedForEveryone && msg.linkPreview && (
                      <a
                        href={msg.linkPreview.url}
                        target="_blank"
                        rel="noreferrer"
                        className={`mt-2 block overflow-hidden rounded-xl border text-left ${
                          isMine
                            ? 'border-emerald-400/30 bg-emerald-700/50'
                            : 'border-slate-700 bg-slate-900/80'
                        }`}
                      >
                        {msg.linkPreview.imageUrl && (
                          <img
                            src={msg.linkPreview.imageUrl}
                            alt={msg.linkPreview.title ?? 'Link preview'}
                            className="h-32 w-full object-cover"
                          />
                        )}
                        <div className="p-2.5 text-xs">
                          <div className="flex items-center justify-between gap-2">
                            <p className="font-semibold truncate">
                              {msg.linkPreview.title ?? msg.linkPreview.url}
                            </p>
                            <ExternalLink className="h-3 w-3 shrink-0 opacity-75" />
                          </div>
                          {msg.linkPreview.description && (
                            <p className="mt-0.5 text-[11px] opacity-80 line-clamp-2">
                              {msg.linkPreview.description}
                            </p>
                          )}
                        </div>
                      </a>
                    )}

                    <div
                      className={`mt-1 flex items-center justify-end gap-1.5 text-[10px] ${
                        isMine ? 'text-emerald-100/80' : 'text-slate-400'
                      }`}
                    >
                      {msg.encrypted && <Lock className="h-2.5 w-2.5 text-emerald-200" aria-label="Encrypted" />}
                      {isPinned && <Pin className="h-2.5 w-2.5 text-amber-300" />}
                      {msg.editedAt && !msg.deletedForEveryone && <span>edited</span>}
                      <span>{formatTime(msg.createdAt)}</span>
                      {isMine &&
                        (msg.pending ? (
                          <Clock className="h-3 w-3 opacity-80" aria-label="Queued offline" />
                        ) : otherReaders.length > 0 ? (
                          <CheckCheck className="h-3.5 w-3.5 text-sky-200" aria-label="Seen" />
                        ) : otherDelivered.length > 0 ? (
                          <CheckCheck className="h-3.5 w-3.5 opacity-80" aria-label="Delivered" />
                        ) : (
                          <Check className="h-3.5 w-3.5 opacity-80" aria-label="Sent" />
                        ))}
                    </div>
                  </div>

                  {!msg.pending && !msg.deletedForEveryone && (
                    <div
                      className={`mt-1 flex items-center gap-1 opacity-0 group-hover:opacity-100 transition ${
                        isMine ? 'justify-end' : 'justify-start'
                      }`}
                    >
                      <button
                        type="button"
                        onClick={() =>
                          setOpenMenuId(openMenuId === msg.id ? null : msg.id)
                        }
                        title="React & actions"
                        className="rounded-lg bg-slate-900/90 border border-slate-700 p-1 text-slate-300 hover:text-white"
                      >
                        <SmilePlus className="h-3.5 w-3.5" />
                      </button>
                      {onReply && (
                        <button
                          type="button"
                          onClick={() => onReply(msg)}
                          title="Reply"
                          className="rounded-lg bg-slate-900/90 border border-slate-700 p-1 text-slate-300 hover:text-white"
                        >
                          <Reply className="h-3.5 w-3.5" />
                        </button>
                      )}
                      {chat?.type === 'GROUP' && isMine && otherReaders.length > 0 && (
                        <button
                          type="button"
                          onClick={() =>
                            setReadReceiptMsgId(readReceiptMsgId === msg.id ? null : msg.id)
                          }
                          title="Read receipts"
                          className="rounded-lg bg-slate-900/90 border border-slate-700 p-1 text-slate-300 hover:text-white"
                        >
                          <Eye className="h-3.5 w-3.5" />
                        </button>
                      )}
                    </div>
                  )}

                  {openMenuId === msg.id && (
                    <div
                      className={`mt-1 z-20 rounded-xl border border-slate-700 bg-slate-900 p-2 shadow-xl ${
                        isMine ? 'ml-auto' : ''
                      }`}
                    >
                      {onReact && (
                        <div className="flex items-center gap-1 border-b border-slate-800 pb-2 mb-1.5">
                          {QUICK_EMOJIS.map((emoji) => (
                            <button
                              key={emoji}
                              type="button"
                              onClick={() => {
                                onReact(msg, emoji);
                                setOpenMenuId(null);
                              }}
                              className="rounded-lg px-1.5 py-0.5 text-base hover:bg-slate-800"
                            >
                              {emoji}
                            </button>
                          ))}
                        </div>
                      )}
                      <div className="flex flex-wrap gap-1 text-xs">
                        {isMine && onEdit && (
                          <button
                            type="button"
                            onClick={() => {
                              onEdit(msg);
                              setOpenMenuId(null);
                            }}
                            className="inline-flex items-center gap-1 rounded-lg px-2 py-1 text-slate-200 hover:bg-slate-800"
                          >
                            <Edit2 className="h-3 w-3" /> Edit
                          </button>
                        )}
                        {onForward && (
                          <button
                            type="button"
                            onClick={() => {
                              onForward(msg);
                              setOpenMenuId(null);
                            }}
                            className="inline-flex items-center gap-1 rounded-lg px-2 py-1 text-slate-200 hover:bg-slate-800"
                          >
                            <Forward className="h-3 w-3" /> Forward
                          </button>
                        )}
                        {onTogglePin && (
                          <button
                            type="button"
                            onClick={() => {
                              onTogglePin(msg, isPinned);
                              setOpenMenuId(null);
                            }}
                            className="inline-flex items-center gap-1 rounded-lg px-2 py-1 text-slate-200 hover:bg-slate-800"
                          >
                            <Pin className="h-3 w-3" /> {isPinned ? 'Unpin' : 'Pin'}
                          </button>
                        )}
                        {onTranslate && !msg.encrypted && msg.content && (
                          <button
                            type="button"
                            onClick={() => {
                              onTranslate(msg);
                              setOpenMenuId(null);
                            }}
                            className="inline-flex items-center gap-1 rounded-lg px-2 py-1 text-sky-300 hover:bg-slate-800"
                          >
                            <Languages className="h-3 w-3" /> Translate
                          </button>
                        )}
                        {onDeleteForMe && (
                          <button
                            type="button"
                            onClick={() => {
                              onDeleteForMe(msg);
                              setOpenMenuId(null);
                            }}
                            className="inline-flex items-center gap-1 rounded-lg px-2 py-1 text-slate-300 hover:bg-slate-800"
                          >
                            <Trash2 className="h-3 w-3" /> Delete for me
                          </button>
                        )}
                        {canDeleteForEveryone && onDeleteForEveryone && (
                          <button
                            type="button"
                            onClick={() => {
                              onDeleteForEveryone(msg);
                              setOpenMenuId(null);
                            }}
                            className="inline-flex items-center gap-1 rounded-lg px-2 py-1 text-red-300 hover:bg-red-500/10"
                          >
                            <Trash2 className="h-3 w-3" /> Delete for all
                          </button>
                        )}
                        {!isMine && onReport && (
                          <button
                            type="button"
                            onClick={() => {
                              onReport(msg);
                              setOpenMenuId(null);
                            }}
                            className="inline-flex items-center gap-1 rounded-lg px-2 py-1 text-amber-300 hover:bg-amber-500/10"
                          >
                            <Flag className="h-3 w-3" /> Report
                          </button>
                        )}
                      </div>
                    </div>
                  )}

                  {readReceiptMsgId === msg.id && (
                    <div className="mt-1 rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-slate-200 shadow-lg">
                      <p className="font-semibold text-emerald-300 mb-1">Read by</p>
                      <p className="text-slate-300">
                        {otherReaders.map((uid) => memberNameMap.get(uid) ?? uid).join(', ')}
                      </p>
                    </div>
                  )}

                  {msg.reactions && msg.reactions.length > 0 && !msg.deletedForEveryone && (
                    <div
                      className={`mt-1 flex flex-wrap gap-1 ${
                        isMine ? 'justify-end' : 'justify-start'
                      }`}
                    >
                      {msg.reactions.map((r) => {
                        const mine = r.userIds.includes(currentUserId);
                        return (
                          <button
                            key={r.emoji}
                            type="button"
                            onClick={() => onReact?.(msg, r.emoji)}
                            className={`inline-flex items-center gap-1 rounded-full border px-2 py-0.5 text-xs ${
                              mine
                                ? 'border-emerald-500/60 bg-emerald-600/20 text-emerald-200'
                                : 'border-slate-700 bg-slate-900 text-slate-300'
                            }`}
                          >
                            <span>{r.emoji}</span>
                            <span>{r.userIds.length}</span>
                          </button>
                        );
                      })}
                    </div>
                  )}
                </div>
              </div>
            );
          })
        )}
      </div>
    </div>
  );
}
