import { lazy, Suspense, useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { ChatSidebar } from '../components/ChatSidebar';
import { ChatWindow } from '../components/ChatWindow';
import { userApi } from '../api/userApi';
import { useAuthStore } from '../store/authStore';
import { useChatStore } from '../store/chatStore';
import { ensureE2eeKeyPair } from '../utils/e2eeCrypto';

const AdminDashboardModal = lazy(() =>
  import('../components/AdminDashboardModal').then((m) => ({ default: m.AdminDashboardModal }))
);
const CreateGroupModal = lazy(() =>
  import('../components/CreateGroupModal').then((m) => ({ default: m.CreateGroupModal }))
);
const E2eeBackupModal = lazy(() =>
  import('../components/E2eeBackupModal').then((m) => ({ default: m.E2eeBackupModal }))
);
const MeetingsModal = lazy(() =>
  import('../components/MeetingsModal').then((m) => ({ default: m.MeetingsModal }))
);
const ProfileModal = lazy(() =>
  import('../components/ProfileModal').then((m) => ({ default: m.ProfileModal }))
);

export function ChatPage() {
  const accessToken = useAuthStore((s) => s.accessToken);
  const setUser = useAuthStore((s) => s.setUser);

  const activeChatId = useChatStore((s) => s.activeChatId);
  const loadChats = useChatStore((s) => s.loadChats);
  const selectChat = useChatStore((s) => s.selectChat);
  const connectStomp = useChatStore((s) => s.connectStomp);
  const disconnectStomp = useChatStore((s) => s.disconnectStomp);

  const [searchParams] = useSearchParams();
  const [profileOpen, setProfileOpen] = useState(false);
  const [createGroupOpen, setCreateGroupOpen] = useState(false);
  const [meetingsOpen, setMeetingsOpen] = useState(false);
  const [adminOpen, setAdminOpen] = useState(false);
  const [e2eeBackupOpen, setE2eeBackupOpen] = useState(false);

  useEffect(() => {
    if (!accessToken) return;
    void userApi
      .getMe()
      .then((me) => {
        setUser(me);
        void ensureE2eeKeyPair(me.id);
      })
      .catch(() => {});
    const targetChatId = searchParams.get('chatId');
    void loadChats()
      .then(() => {
        if (targetChatId) {
          void selectChat(targetChatId);
        }
      })
      .catch(() => {});
    connectStomp();
    return () => {
      disconnectStomp();
    };
  }, [accessToken, connectStomp, disconnectStomp, loadChats, searchParams, selectChat, setUser]);

  return (
    <div className="flex h-screen w-screen overflow-hidden bg-slate-950">
      <div className={`${activeChatId ? 'hidden md:flex' : 'flex'} w-full md:w-auto h-full`}>
        <ChatSidebar
          onOpenProfile={() => setProfileOpen(true)}
          onOpenCreateGroup={() => setCreateGroupOpen(true)}
          onOpenMeetings={() => setMeetingsOpen(true)}
          onOpenAdmin={() => setAdminOpen(true)}
        />
      </div>

      <div className={`${activeChatId ? 'flex' : 'hidden md:flex'} flex-1 h-full min-w-0`}>
        <ChatWindow onBackMobile={() => useChatStore.setState({ activeChatId: null })} />
      </div>

      <Suspense fallback={null}>
        {profileOpen && (
          <ProfileModal
            open={profileOpen}
            onClose={() => setProfileOpen(false)}
            onOpenE2eeBackup={() => setE2eeBackupOpen(true)}
          />
        )}
        {createGroupOpen && (
          <CreateGroupModal open={createGroupOpen} onClose={() => setCreateGroupOpen(false)} />
        )}
        {meetingsOpen && (
          <MeetingsModal open={meetingsOpen} onClose={() => setMeetingsOpen(false)} />
        )}
        {adminOpen && (
          <AdminDashboardModal open={adminOpen} onClose={() => setAdminOpen(false)} />
        )}
        {e2eeBackupOpen && (
          <E2eeBackupModal open={e2eeBackupOpen} onClose={() => setE2eeBackupOpen(false)} />
        )}
      </Suspense>
    </div>
  );
}
