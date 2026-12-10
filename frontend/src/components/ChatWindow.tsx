import { DragEvent, lazy, Suspense, useState } from 'react';
import {
  ArrowLeft,
  Ban,
  BarChart2,
  Bell,
  BellOff,
  Flag,
  FolderOpen,
  Info,
  KeyRound,
  Lock,
  LockOpen,
  Phone,
  Sparkles,
  Video,
  Wifi,
  WifiOff,
  X,
} from 'lucide-react';
import { chatApi } from '../api/chatApi';
import { mediaApi } from '../api/mediaApi';
import { phase5Api } from '../api/phase5Api';
import { userApi } from '../api/userApi';
import { useAuthStore } from '../store/authStore';
import { useCallStore } from '../store/callStore';
import { useChatStore } from '../store/chatStore';
import { Attachment, Message } from '../types';
import { encryptForPeer } from '../utils/e2eeCrypto';
import { formatChatTimestamp } from '../utils/formatters';
import { Avatar } from './Avatar';
import { MessageComposer } from './MessageComposer';
import { MessageList } from './MessageList';

const CreatePollModal = lazy(() =>
  import('./CreatePollModal').then((m) => ({ default: m.CreatePollModal }))
);
const E2eeBackupModal = lazy(() =>
  import('./E2eeBackupModal').then((m) => ({ default: m.E2eeBackupModal }))
);
const ForwardModal = lazy(() =>
  import('./ForwardModal').then((m) => ({ default: m.ForwardModal }))
);
const GroupInfoModal = lazy(() =>
  import('./GroupInfoModal').then((m) => ({ default: m.GroupInfoModal }))
);
const MediaPreviewModal = lazy(() =>
  import('./MediaPreviewModal').then((m) => ({ default: m.MediaPreviewModal }))
);
const ReportModal = lazy(() =>
  import('./ReportModal').then((m) => ({ default: m.ReportModal }))
);
const SharedMediaModal = lazy(() =>
  import('./SharedMediaModal').then((m) => ({ default: m.SharedMediaModal }))
);

interface ChatWindowProps {
  onBackMobile?: () => void;
}

export function ChatWindow({ onBackMobile }: ChatWindowProps) {
  const user = useAuthStore((s) => s.user);
  const setUser = useAuthStore((s) => s.setUser);

  const chats = useChatStore((s) => s.chats);
  const activeChatId = useChatStore((s) => s.activeChatId);
  const messagesByChatId = useChatStore((s) => s.messagesByChatId);
  const pollsById = useChatStore((s) => s.pollsById);
  const hasMoreByChatId = useChatStore((s) => s.hasMoreByChatId);
  const presenceByUserId = useChatStore((s) => s.presenceByUserId);
  const typingByChatId = useChatStore((s) => s.typingByChatId);
  const replyingTo = useChatStore((s) => s.replyingTo);
  const editingMessage = useChatStore((s) => s.editingMessage);
  const mentionNotice = useChatStore((s) => s.mentionNotice);
  const loadingMessages = useChatStore((s) => s.loadingMessages);
  const loadingOlder = useChatStore((s) => s.loadingOlder);
  const wsStatus = useChatStore((s) => s.wsStatus);
  const stompError = useChatStore((s) => s.stompError);

  const sendMessage = useChatStore((s) => s.sendMessage);
  const sendTyping = useChatStore((s) => s.sendTyping);
  const loadOlderMessages = useChatStore((s) => s.loadOlderMessages);
  const setReplyingTo = useChatStore((s) => s.setReplyingTo);
  const setEditingMessage = useChatStore((s) => s.setEditingMessage);
  const editMessage = useChatStore((s) => s.editMessage);
  const deleteMessageForMe = useChatStore((s) => s.deleteMessageForMe);
  const deleteMessageForEveryone = useChatStore((s) => s.deleteMessageForEveryone);
  const toggleReaction = useChatStore((s) => s.toggleReaction);
  const votePoll = useChatStore((s) => s.votePoll);
  const upsertChat = useChatStore((s) => s.upsertChat);
  const selectChat = useChatStore((s) => s.selectChat);
  const dismissMentionNotice = useChatStore((s) => s.dismissMentionNotice);
  const startOutgoingCall = useCallStore((s) => s.startOutgoingCall);

  const [groupInfoOpen, setGroupInfoOpen] = useState(false);
  const [galleryOpen, setGalleryOpen] = useState(false);
  const [pollModalOpen, setPollModalOpen] = useState(false);
  const [e2eeEnabled, setE2eeEnabled] = useState(false);
  const [e2eeModalMode, setE2eeModalMode] = useState<'backup' | 'restore' | null>(null);
  const [aiBanner, setAiBanner] = useState<string | null>(null);
  const [smartReplies, setSmartReplies] = useState<string[]>([]);
  const [previewAttachment, setPreviewAttachment] = useState<Attachment | null>(null);
  const [forwardMsg, setForwardMsg] = useState<Message | null>(null);
  const [draggingOver, setDraggingOver] = useState(false);
  const [dropProgress, setDropProgress] = useState<number | null>(null);
  const [reportTarget, setReportTarget] = useState<{
    userId: string;
    userName: string;
    chatId?: string;
    messageId?: string;
  } | null>(null);

  const activeChat = chats.find((c) => c.id === activeChatId) ?? null;

  if (!activeChat || !user) {
    return (
      <div className="hidden md:flex flex-1 flex-col items-center justify-center bg-slate-950 p-8 text-center">
        <div className="rounded-2xl border border-slate-800 bg-slate-900/60 px-8 py-10 max-w-md">
          <h2 className="text-xl font-semibold text-slate-100">Welcome to PulseMeet</h2>
          <p className="mt-2 text-sm text-slate-400">
            Select a conversation from the sidebar, search people, or create a group chat.
          </p>
        </div>
      </div>
    );
  }

  const peerMember =
    activeChat.type === 'DIRECT'
      ? activeChat.members.find((m) => m.userId !== user.id)
      : undefined;
  const peer = peerMember?.user;
  const peerPresence = peerMember ? presenceByUserId[peerMember.userId] : undefined;
  const myMembership = activeChat.members.find((m) => m.userId === user.id);
  const isMuted = Boolean(myMembership?.muted);
  const isBlocked = Boolean(
    peerMember && (user.blockedUserIds ?? []).includes(peerMember.userId)
  );

  const messages = messagesByChatId[activeChat.id] ?? [];
  const hasMore = hasMoreByChatId[activeChat.id] ?? false;
  const typingUsers = (typingByChatId[activeChat.id] ?? []).filter(
    (t) => t.userId !== user.id
  );

  let subtitle = `${activeChat.members.length} members`;
  if (activeChat.type === 'DIRECT') {
    if (peerPresence?.status === 'ONLINE') subtitle = 'Online';
    else if (peerPresence?.status === 'AWAY') subtitle = 'Away';
    else if (peerPresence?.status === 'IN_CALL') subtitle = 'In a call';
    else if (peerPresence?.lastSeen)
      subtitle = `Last seen ${formatChatTimestamp(peerPresence.lastSeen)}`;
    else subtitle = peer?.about ?? peer?.email ?? 'Direct chat';
  }

  async function handleToggleMute() {
    if (!activeChat) return;
    const updated = await chatApi.muteChat(activeChat.id, !isMuted);
    upsertChat(updated);
  }

  async function handleToggleBlock() {
    if (!peerMember) return;
    const updatedUser = isBlocked
      ? await userApi.unblockUser(peerMember.userId)
      : await userApi.blockUser(peerMember.userId);
    setUser(updatedUser);
  }

  async function handleTogglePin(msg: Message, isPinned: boolean) {
    if (!activeChat) return;
    const updated = isPinned
      ? await chatApi.unpinMessage(activeChat.id, msg.id)
      : await chatApi.pinMessage(activeChat.id, msg.id);
    upsertChat(updated);
  }

  async function handleAiSummarize() {
    if (!activeChat) return;
    setAiBanner('Generating AI summary & smart replies...');
    try {
      const [sum, rep] = await Promise.all([
        phase5Api.summarizeChat(activeChat.id),
        phase5Api.getSmartReplies(activeChat.id),
      ]);
      setAiBanner(sum.result);
      setSmartReplies(rep.suggestions);
    } catch {
      setAiBanner('AI service unavailable or daily quota exceeded.');
    }
  }

  async function handleTranslateMessage(msg: Message) {
    try {
      const res = await phase5Api.translateMessage(msg.content, 'Spanish');
      setAiBanner(`Translation: ${res.result}`);
    } catch {
      setAiBanner('Translation unavailable');
    }
  }

  async function handleSendWithOptionalE2ee(
    content: string,
    mentions?: string[],
    attachments?: Attachment[],
    type?: Message['type']
  ) {
    if (!activeChat || !user) return;
    if (
      e2eeEnabled &&
      activeChat.type === 'DIRECT' &&
      peerMember &&
      content.trim() &&
      (!attachments || attachments.length === 0)
    ) {
      const peerKey =
        peer?.publicKeyJwk ?? (await phase5Api.getPeerE2eePublicKey(peerMember.userId));
      if (!peerKey) {
        setAiBanner('Peer has not published an E2EE public key yet.');
        return;
      }
      const { ciphertextB64, ivB64 } = await encryptForPeer(user.id, peerKey, content);
      sendMessage(activeChat.id, ciphertextB64, {
        replyToId: replyingTo?.id ?? null,
        mentions,
        encrypted: true,
        encryptionIv: ivB64,
      });
      return;
    }

    sendMessage(activeChat.id, content, {
      replyToId: replyingTo?.id ?? null,
      mentions,
      attachments,
      type,
    });
  }

  function handleDragOver(e: DragEvent) {
    e.preventDefault();
    if (!isBlocked) setDraggingOver(true);
  }

  function handleDragLeave() {
    setDraggingOver(false);
  }

  async function handleDrop(e: DragEvent) {
    e.preventDefault();
    setDraggingOver(false);
    if (isBlocked || !activeChat) return;
    const file = e.dataTransfer.files?.[0];
    if (!file) return;

    setDropProgress(0);
    try {
      const att = await mediaApi.uploadFile(file, file.name, setDropProgress);
      sendMessage(activeChat.id, '', { attachments: [att] });
    } finally {
      setDropProgress(null);
    }
  }

  return (
    <section
      onDragOver={handleDragOver}
      onDragLeave={handleDragLeave}
      onDrop={handleDrop}
      className="relative flex flex-1 flex-col bg-slate-950 min-w-0"
    >
      {draggingOver && (
        <div className="pointer-events-none absolute inset-0 z-30 flex items-center justify-center bg-emerald-950/75 border-2 border-dashed border-emerald-400 backdrop-blur-sm">
          <p className="text-lg font-semibold text-emerald-200">
            Drop file to upload &amp; send (max 25 MB)
          </p>
        </div>
      )}

      <header className="flex items-center justify-between border-b border-slate-800 bg-slate-900/90 px-4 py-3">
        <div className="flex items-center gap-3 min-w-0">
          {onBackMobile && (
            <button
              type="button"
              onClick={onBackMobile}
              className="md:hidden rounded-lg p-1.5 text-slate-400 hover:bg-slate-800 hover:text-slate-100"
              aria-label="Back to chats"
            >
              <ArrowLeft className="h-5 w-5" />
            </button>
          )}
          <Avatar name={activeChat.name} avatarUrl={activeChat.avatar} size="md" />
          <div className="min-w-0">
            <h2 className="text-sm font-semibold text-slate-100 truncate">{activeChat.name}</h2>
            <p
              className={`text-xs truncate ${
                peerPresence?.status === 'ONLINE' ? 'text-emerald-400' : 'text-slate-400'
              }`}
            >
              {typingUsers.length > 0
                ? `${typingUsers.map((t) => t.userName).join(', ')} typing...`
                : subtitle}
            </p>
          </div>
        </div>

        <div className="flex items-center gap-1 shrink-0">
          <button
            type="button"
            onClick={() => void handleAiSummarize()}
            title="AI summary & smart replies"
            className="rounded-lg p-2 text-slate-400 hover:bg-slate-800 hover:text-purple-300"
          >
            <Sparkles className="h-4 w-4" />
          </button>

          {activeChat.type === 'GROUP' && (
            <button
              type="button"
              onClick={() => setPollModalOpen(true)}
              title="Create group poll"
              className="rounded-lg p-2 text-slate-400 hover:bg-slate-800 hover:text-emerald-300"
            >
              <BarChart2 className="h-4 w-4" />
            </button>
          )}

          {activeChat.type === 'DIRECT' && (
            <>
              <button
                type="button"
                onClick={() => setE2eeEnabled((v) => !v)}
                title={e2eeEnabled ? 'E2EE Enabled (ECDH + AES-GCM)' : 'Enable E2EE for direct messages'}
                className={`rounded-lg p-2 hover:bg-slate-800 ${
                  e2eeEnabled ? 'text-emerald-400' : 'text-slate-400 hover:text-emerald-300'
                }`}
              >
                {e2eeEnabled ? <Lock className="h-4 w-4" /> : <LockOpen className="h-4 w-4" />}
              </button>
              <button
                type="button"
                onClick={() => setE2eeModalMode(user.hasE2eeKeyBackup ? 'restore' : 'backup')}
                title="E2EE Key Backup & Multi-Device Restore"
                className="rounded-lg p-2 text-slate-400 hover:bg-slate-800 hover:text-emerald-300"
              >
                <KeyRound className="h-4 w-4" />
              </button>
            </>
          )}

          <button
            type="button"
            onClick={() => setGalleryOpen(true)}
            title="Shared media gallery"
            className="rounded-lg p-2 text-slate-400 hover:bg-slate-800 hover:text-emerald-300"
          >
            <FolderOpen className="h-4 w-4" />
          </button>

          <button
            type="button"
            onClick={handleToggleMute}
            title={isMuted ? 'Unmute chat' : 'Mute chat'}
            className="rounded-lg p-2 text-slate-400 hover:bg-slate-800 hover:text-slate-100"
          >
            {isMuted ? <BellOff className="h-4 w-4 text-amber-400" /> : <Bell className="h-4 w-4" />}
          </button>

          {activeChat.type === 'GROUP' && (
            <button
              type="button"
              onClick={() => setGroupInfoOpen(true)}
              title="Group settings & members"
              className="rounded-lg p-2 text-slate-400 hover:bg-slate-800 hover:text-emerald-300"
            >
              <Info className="h-4 w-4" />
            </button>
          )}

          {activeChat.type === 'DIRECT' && peerMember && (
            <>
              <button
                type="button"
                disabled={isBlocked}
                onClick={() =>
                  void startOutgoingCall(
                    peerMember.userId,
                    peer?.name ?? activeChat.name,
                    'AUDIO',
                    activeChat.id,
                    peer?.avatarUrl
                  )
                }
                title="Voice call"
                aria-label="Voice call"
                className="rounded-lg p-2 text-slate-400 hover:bg-slate-800 hover:text-emerald-300 disabled:opacity-40"
              >
                <Phone className="h-4 w-4" />
              </button>
              <button
                type="button"
                disabled={isBlocked}
                onClick={() =>
                  void startOutgoingCall(
                    peerMember.userId,
                    peer?.name ?? activeChat.name,
                    'VIDEO',
                    activeChat.id,
                    peer?.avatarUrl
                  )
                }
                title="Video call"
                aria-label="Video call"
                className="rounded-lg p-2 text-slate-400 hover:bg-slate-800 hover:text-emerald-300 disabled:opacity-40"
              >
                <Video className="h-4 w-4" />
              </button>
              <button
                type="button"
                onClick={handleToggleBlock}
                title={isBlocked ? 'Unblock user' : 'Block user'}
                className={`rounded-lg p-2 hover:bg-slate-800 ${
                  isBlocked ? 'text-red-400' : 'text-slate-400 hover:text-red-300'
                }`}
              >
                <Ban className="h-4 w-4" />
              </button>
              <button
                type="button"
                onClick={() =>
                  setReportTarget({
                    userId: peerMember.userId,
                    userName: peer?.name ?? activeChat.name,
                    chatId: activeChat.id,
                  })
                }
                title="Report user"
                className="rounded-lg p-2 text-slate-400 hover:bg-slate-800 hover:text-amber-300"
              >
                <Flag className="h-4 w-4" />
              </button>
            </>
          )}

          {wsStatus === 'connected' ? (
            <span className="inline-flex items-center gap-1.5 rounded-full bg-emerald-500/10 border border-emerald-500/30 px-2.5 py-1 text-xs text-emerald-300">
              <Wifi className="h-3.5 w-3.5" />
              Live
            </span>
          ) : (
            <span className="inline-flex items-center gap-1.5 rounded-full bg-amber-500/10 border border-amber-500/30 px-2.5 py-1 text-xs text-amber-300">
              <WifiOff className="h-3.5 w-3.5" />
              Offline queue
            </span>
          )}
        </div>
      </header>

      {aiBanner && (
        <div className="flex items-start justify-between gap-2 bg-purple-950/50 border-b border-purple-500/30 px-4 py-2 text-xs text-purple-100">
          <div className="whitespace-pre-wrap">{aiBanner}</div>
          <button
            type="button"
            onClick={() => {
              setAiBanner(null);
              setSmartReplies([]);
            }}
            className="text-purple-300 hover:text-white shrink-0"
          >
            <X className="h-3.5 w-3.5" />
          </button>
        </div>
      )}

      {dropProgress !== null && (
        <div className="bg-slate-900 border-b border-slate-800 px-4 py-1.5 text-xs text-emerald-300">
          Uploading dropped file: {dropProgress}%
        </div>
      )}

      {mentionNotice && (
        <div className="flex items-center justify-between bg-emerald-600/15 border-b border-emerald-500/30 px-4 py-2 text-xs text-emerald-200">
          <button
            type="button"
            onClick={() => {
              void selectChat(mentionNotice.chatId);
              dismissMentionNotice();
            }}
            className="text-left truncate"
          >
            <strong>{mentionNotice.senderName}</strong> mentioned you: {mentionNotice.preview}
          </button>
          <button
            type="button"
            onClick={dismissMentionNotice}
            className="ml-2 text-emerald-300 hover:text-white"
          >
            <X className="h-3.5 w-3.5" />
          </button>
        </div>
      )}

      {messages.some(
        (m) => m.encrypted && m.decryptedContent?.includes('key unavailable on this device')
      ) && (
        <div className="flex items-center justify-between gap-2 border-b border-amber-500/30 bg-amber-500/10 px-4 py-2 text-xs text-amber-200">
          <span>Some encrypted messages need your E2EE key backup to decrypt on this device.</span>
          <button
            type="button"
            onClick={() => setE2eeModalMode('restore')}
            className="shrink-0 rounded-lg border border-amber-400/50 bg-amber-500/20 px-2.5 py-1 font-medium text-amber-100 hover:bg-amber-500/30"
          >
            Restore Key Backup
          </button>
        </div>
      )}

      {stompError && (
        <div className="bg-red-500/10 border-b border-red-500/30 px-4 py-2 text-xs text-red-300">
          {stompError}
        </div>
      )}

      {isBlocked && (
        <div className="bg-amber-500/10 border-b border-amber-500/30 px-4 py-2 text-xs text-amber-200">
          You have blocked this user. Unblock them to send messages.
        </div>
      )}

      <MessageList
        chatId={activeChat.id}
        chat={activeChat}
        currentUserId={user.id}
        messages={messages}
        pollsById={pollsById}
        hasMore={hasMore}
        loading={loadingMessages}
        loadingOlder={loadingOlder}
        onLoadOlder={loadOlderMessages}
        onReply={setReplyingTo}
        onEdit={setEditingMessage}
        onDeleteForMe={(msg) => void deleteMessageForMe(activeChat.id, msg.id)}
        onDeleteForEveryone={(msg) => void deleteMessageForEveryone(msg.id)}
        onReact={(msg, emoji) => void toggleReaction(msg.id, emoji)}
        onForward={setForwardMsg}
        onTogglePin={(msg, isPinned) => void handleTogglePin(msg, isPinned)}
        onReport={(msg) =>
          setReportTarget({
            userId: msg.senderId,
            userName: msg.senderName,
            chatId: activeChat.id,
            messageId: msg.id,
          })
        }
        onPreviewAttachment={setPreviewAttachment}
        onVotePoll={(pollId, optionId) => void votePoll(pollId, optionId)}
        onTranslate={(msg) => void handleTranslateMessage(msg)}
      />

      {smartReplies.length > 0 && (
        <div className="flex flex-wrap gap-1.5 border-t border-slate-800 bg-slate-900/70 px-4 py-2">
          {smartReplies.map((reply) => (
            <button
              key={reply}
              type="button"
              onClick={() => {
                void handleSendWithOptionalE2ee(reply);
                setSmartReplies([]);
              }}
              className="rounded-full border border-purple-500/40 bg-purple-600/15 px-3 py-1 text-xs text-purple-200 hover:bg-purple-600/30"
            >
              {reply}
            </button>
          ))}
        </div>
      )}

      <MessageComposer
        disabled={isBlocked}
        members={activeChat.members}
        currentUserId={user.id}
        replyingTo={replyingTo}
        editingMessage={editingMessage}
        onCancelReply={() => setReplyingTo(null)}
        onCancelEdit={() => setEditingMessage(null)}
        onTyping={(typing) => sendTyping(activeChat.id, typing)}
        onSend={(content, mentions, attachments, type) =>
          void handleSendWithOptionalE2ee(content, mentions, attachments, type)
        }
        onSaveEdit={(msgId, content) => void editMessage(msgId, content)}
      />

      <Suspense fallback={null}>
        {activeChat.type === 'GROUP' && groupInfoOpen && (
          <GroupInfoModal
            open={groupInfoOpen}
            chat={activeChat}
            onClose={() => setGroupInfoOpen(false)}
          />
        )}

        {pollModalOpen && (
          <CreatePollModal
            open={pollModalOpen}
            chatId={activeChat.id}
            onClose={() => setPollModalOpen(false)}
          />
        )}

        {galleryOpen && (
          <SharedMediaModal
            open={galleryOpen}
            chatId={activeChat.id}
            onClose={() => setGalleryOpen(false)}
            onPreviewAttachment={setPreviewAttachment}
          />
        )}

        {previewAttachment && (
          <MediaPreviewModal
            attachment={previewAttachment}
            onClose={() => setPreviewAttachment(null)}
          />
        )}

        {forwardMsg && <ForwardModal message={forwardMsg} onClose={() => setForwardMsg(null)} />}
        {reportTarget && <ReportModal target={reportTarget} onClose={() => setReportTarget(null)} />}
        {e2eeModalMode && (
          <E2eeBackupModal
            open={Boolean(e2eeModalMode)}
            initialMode={e2eeModalMode}
            onClose={() => setE2eeModalMode(null)}
          />
        )}
      </Suspense>
    </section>
  );
}
