import { ChangeEvent, FormEvent, KeyboardEvent, useEffect, useRef, useState } from 'react';
import { Mic, Paperclip, Send, Square, Trash2, X } from 'lucide-react';
import { mediaApi } from '../api/mediaApi';
import { Attachment, ChatMember, Message, MessageType } from '../types';

interface MessageComposerProps {
  disabled?: boolean;
  members?: ChatMember[];
  currentUserId?: string;
  replyingTo?: Message | null;
  editingMessage?: Message | null;
  onCancelReply?: () => void;
  onCancelEdit?: () => void;
  onTyping?: (typing: boolean) => void;
  onSend: (
    content: string,
    mentions?: string[],
    attachments?: Attachment[],
    type?: MessageType
  ) => void;
  onSaveEdit?: (messageId: string, content: string) => void;
}

export function MessageComposer({
  disabled = false,
  members = [],
  currentUserId,
  replyingTo = null,
  editingMessage = null,
  onCancelReply,
  onCancelEdit,
  onTyping,
  onSend,
  onSaveEdit,
}: MessageComposerProps) {
  const [text, setText] = useState('');
  const [mentions, setMentions] = useState<string[]>([]);
  const [mentionQuery, setMentionQuery] = useState<string | null>(null);
  const [uploadProgress, setUploadProgress] = useState<number | null>(null);
  const [uploadError, setUploadError] = useState<string | null>(null);

  const [recording, setRecording] = useState(false);
  const [recordSeconds, setRecordSeconds] = useState(0);
  const mediaRecorderRef = useRef<MediaRecorder | null>(null);
  const recordChunksRef = useRef<Blob[]>([]);
  const recordTimerRef = useRef<ReturnType<typeof setInterval> | null>(null);
  const recordSecondsRef = useRef(0);
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const typingTimeoutRef = useRef<ReturnType<typeof setTimeout> | null>(null);
  const isTypingRef = useRef(false);

  useEffect(() => {
    if (editingMessage) {
      setText(editingMessage.content);
    }
  }, [editingMessage]);

  useEffect(() => {
    return () => {
      if (typingTimeoutRef.current) clearTimeout(typingTimeoutRef.current);
      if (recordTimerRef.current) clearInterval(recordTimerRef.current);
    };
  }, []);

  function notifyTyping(active: boolean) {
    if (!onTyping) return;
    if (active && !isTypingRef.current) {
      isTypingRef.current = true;
      onTyping(true);
    }
    if (typingTimeoutRef.current) clearTimeout(typingTimeoutRef.current);
    if (active) {
      typingTimeoutRef.current = setTimeout(() => {
        isTypingRef.current = false;
        onTyping(false);
      }, 2500);
    } else if (isTypingRef.current) {
      isTypingRef.current = false;
      onTyping(false);
    }
  }

  function handleTextChange(value: string) {
    setText(value);
    if (value.trim().length > 0 && !editingMessage) {
      notifyTyping(true);
    } else {
      notifyTyping(false);
    }

    const match = value.match(/(?:^|\s)@([^\s@]*)$/);
    if (match && members.length > 0) {
      setMentionQuery(match[1].toLowerCase());
    } else {
      setMentionQuery(null);
    }
  }

  function insertMention(member: ChatMember) {
    const displayName = member.user?.name ?? member.userId;
    const replaced = text.replace(/(?:^|\s)@([^\s@]*)$/, (full) => {
      const leadingSpace = full.startsWith(' ') ? ' ' : '';
      return `${leadingSpace}@${displayName} `;
    });
    setText(replaced);
    setMentions((prev) => (prev.includes(member.userId) ? prev : [...prev, member.userId]));
    setMentionQuery(null);
  }

  async function handleFileSelect(e: ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    setUploadError(null);
    setUploadProgress(0);
    try {
      const attachment = await mediaApi.uploadFile(file, file.name, setUploadProgress);
      onSend(text.trim(), mentions.length > 0 ? mentions : undefined, [attachment]);
      setText('');
      setMentions([]);
    } catch (err: unknown) {
      const msg =
        (err as { response?: { data?: { message?: string } }; message?: string })?.response?.data
          ?.message ??
        (err as Error)?.message ??
        'Upload failed';
      setUploadError(msg);
    } finally {
      setUploadProgress(null);
    }
  }

  async function startVoiceRecording() {
    if (!navigator.mediaDevices?.getUserMedia || typeof MediaRecorder === 'undefined') {
      setUploadError('Voice recording is not supported in this browser');
      return;
    }
    setUploadError(null);
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      const recorder = new MediaRecorder(stream);
      recordChunksRef.current = [];
      recordSecondsRef.current = 0;
      setRecordSeconds(0);

      recorder.ondataavailable = (ev) => {
        if (ev.data.size > 0) {
          recordChunksRef.current.push(ev.data);
        }
      };

      recorder.onstop = async () => {
        stream.getTracks().forEach((t) => t.stop());
        if (recordTimerRef.current) {
          clearInterval(recordTimerRef.current);
          recordTimerRef.current = null;
        }
        const chunks = recordChunksRef.current;
        recordChunksRef.current = [];
        if (chunks.length === 0) return;

        const blob = new Blob(chunks, { type: recorder.mimeType || 'audio/webm' });
        setUploadProgress(0);
        try {
          const att = await mediaApi.uploadFile(
            blob,
            `voice-${Date.now()}.webm`,
            setUploadProgress,
            Math.max(1, recordSecondsRef.current)
          );
          onSend('', undefined, [att], 'VOICE');
        } catch (err: unknown) {
          setUploadError((err as Error)?.message ?? 'Failed to upload voice note');
        } finally {
          setUploadProgress(null);
        }
      };

      mediaRecorderRef.current = recorder;
      recorder.start();
      setRecording(true);
      recordTimerRef.current = setInterval(() => {
        recordSecondsRef.current += 1;
        setRecordSeconds(recordSecondsRef.current);
      }, 1000);
    } catch {
      setUploadError('Microphone permission denied');
    }
  }

  function stopAndSendVoice() {
    setRecording(false);
    mediaRecorderRef.current?.stop();
  }

  function cancelVoiceRecording() {
    recordChunksRef.current = [];
    setRecording(false);
    if (recordTimerRef.current) {
      clearInterval(recordTimerRef.current);
      recordTimerRef.current = null;
    }
    if (mediaRecorderRef.current && mediaRecorderRef.current.state !== 'inactive') {
      mediaRecorderRef.current.onstop = () => {
        mediaRecorderRef.current?.stream.getTracks().forEach((t) => t.stop());
      };
      mediaRecorderRef.current.stop();
    }
  }

  function submitMessage() {
    const trimmed = text.trim();
    if (!trimmed || disabled) return;

    notifyTyping(false);
    if (editingMessage && onSaveEdit) {
      onSaveEdit(editingMessage.id, trimmed);
    } else if (mentions.length > 0) {
      onSend(trimmed, mentions);
    } else {
      onSend(trimmed);
    }
    setText('');
    setMentions([]);
    setMentionQuery(null);
  }

  function handleSubmit(e: FormEvent) {
    e.preventDefault();
    submitMessage();
  }

  function handleKeyDown(e: KeyboardEvent<HTMLTextAreaElement>) {
    if (e.key === 'Enter' && !e.shiftKey) {
      e.preventDefault();
      submitMessage();
    }
  }

  const mentionCandidates =
    mentionQuery === null
      ? []
      : members.filter(
          (m) =>
            m.userId !== currentUserId &&
            (m.user?.name ?? '').toLowerCase().includes(mentionQuery)
        );

  return (
    <div className="border-t border-slate-800 bg-slate-900/90">
      {uploadProgress !== null && (
        <div className="px-4 pt-2">
          <div className="flex items-center justify-between text-[11px] text-slate-300 mb-1">
            <span>Uploading media...</span>
            <span>{uploadProgress}%</span>
          </div>
          <div className="h-1.5 w-full overflow-hidden rounded-full bg-slate-800">
            <div
              className="h-full bg-emerald-500 transition-all"
              style={{ width: `${uploadProgress}%` }}
            />
          </div>
        </div>
      )}

      {uploadError && (
        <div className="flex items-center justify-between bg-red-500/10 px-4 py-1.5 text-xs text-red-300">
          <span>{uploadError}</span>
          <button type="button" onClick={() => setUploadError(null)}>
            <X className="h-3.5 w-3.5" />
          </button>
        </div>
      )}

      {replyingTo && (
        <div className="flex items-center justify-between border-b border-slate-800 px-4 py-2 text-xs bg-slate-950/60">
          <div className="min-w-0">
            <span className="font-semibold text-emerald-400">
              Replying to {replyingTo.senderName}
            </span>
            <p className="truncate text-slate-400">{replyingTo.content || '[Attachment]'}</p>
          </div>
          <button
            type="button"
            onClick={onCancelReply}
            className="rounded p-1 text-slate-400 hover:text-slate-200"
          >
            <X className="h-4 w-4" />
          </button>
        </div>
      )}

      {editingMessage && (
        <div className="flex items-center justify-between border-b border-slate-800 px-4 py-2 text-xs bg-slate-950/60">
          <div className="min-w-0">
            <span className="font-semibold text-amber-300">Editing message</span>
            <p className="truncate text-slate-400">{editingMessage.content}</p>
          </div>
          <button
            type="button"
            onClick={() => {
              setText('');
              onCancelEdit?.();
            }}
            className="rounded p-1 text-slate-400 hover:text-slate-200"
          >
            <X className="h-4 w-4" />
          </button>
        </div>
      )}

      {mentionCandidates.length > 0 && (
        <div className="mx-4 mt-2 max-h-32 overflow-y-auto rounded-xl border border-slate-700 bg-slate-950 p-1">
          {mentionCandidates.map((m) => (
            <button
              key={m.userId}
              type="button"
              onClick={() => insertMention(m)}
              className="flex w-full items-center gap-2 rounded-lg px-3 py-1.5 text-left text-xs text-slate-200 hover:bg-slate-800"
            >
              <span className="font-semibold text-emerald-300">@</span>
              <span>{m.user?.name ?? m.userId}</span>
            </button>
          ))}
        </div>
      )}

      {recording ? (
        <div className="px-4 py-3 flex items-center justify-between gap-3">
          <div className="flex items-center gap-2.5 text-sm text-red-300">
            <span className="h-2.5 w-2.5 rounded-full bg-red-500 animate-pulse" />
            <span>Recording voice note... {recordSeconds}s</span>
          </div>
          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={cancelVoiceRecording}
              className="rounded-xl border border-slate-700 p-2 text-slate-300 hover:bg-slate-800"
              aria-label="Cancel voice note"
            >
              <Trash2 className="h-4 w-4" />
            </button>
            <button
              type="button"
              onClick={stopAndSendVoice}
              className="inline-flex items-center gap-1.5 rounded-xl bg-emerald-600 px-3 py-2 text-xs font-medium text-white hover:bg-emerald-500"
            >
              <Square className="h-3.5 w-3.5" /> Send Voice
            </button>
          </div>
        </div>
      ) : (
        <form onSubmit={handleSubmit} className="px-4 py-3 flex items-end gap-2">
          <input
            ref={fileInputRef}
            type="file"
            className="hidden"
            onChange={handleFileSelect}
          />
          <button
            type="button"
            disabled={disabled || uploadProgress !== null}
            onClick={() => fileInputRef.current?.click()}
            title="Attach image, video, PDF, or file (max 25 MB)"
            aria-label="Attach file"
            className="flex h-10 w-10 items-center justify-center rounded-xl border border-slate-700 bg-slate-950 text-slate-300 hover:bg-slate-800 disabled:opacity-40 shrink-0"
          >
            <Paperclip className="h-4 w-4" />
          </button>

          <textarea
            rows={1}
            value={text}
            onChange={(e) => handleTextChange(e.target.value)}
            onKeyDown={handleKeyDown}
            disabled={disabled}
            placeholder={
              disabled ? 'Messaging is disabled...' : 'Type a message... (@ to mention, or drop files)'
            }
            aria-label="Message input"
            className="flex-1 resize-none rounded-xl border border-slate-700 bg-slate-950 px-4 py-2.5 text-sm text-slate-100 placeholder-slate-500 focus:border-emerald-500 focus:outline-none disabled:opacity-50"
          />

          <button
            type="button"
            disabled={disabled || uploadProgress !== null}
            onClick={startVoiceRecording}
            title="Record voice note"
            aria-label="Record voice note"
            className="flex h-10 w-10 items-center justify-center rounded-xl bg-slate-800 text-slate-200 hover:bg-slate-700 disabled:opacity-40 shrink-0"
          >
            <Mic className="h-4 w-4" />
          </button>
          <button
            type="submit"
            disabled={disabled || text.trim().length === 0}
            aria-label="Send message"
            className="flex h-10 w-10 items-center justify-center rounded-xl bg-emerald-600 text-white hover:bg-emerald-500 disabled:opacity-40 transition shrink-0"
          >
            <Send className="h-4 w-4" />
          </button>
        </form>
      )}
    </div>
  );
}
