import { FormEvent, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Calendar, Film, PhoneCall, Plus, Video, X } from 'lucide-react';
import { resolveApiAssetUrl } from '../api/httpClient';
import { rtcApi } from '../api/rtcApi';
import { CallRecord, Meeting } from '../types';
import { formatChatTimestamp } from '../utils/formatters';

interface MeetingsModalProps {
  open: boolean;
  onClose: () => void;
}

export function MeetingsModal({ open, onClose }: MeetingsModalProps) {
  const navigate = useNavigate();

  const [tab, setTab] = useState<'meetings' | 'calls'>('meetings');
  const [meetings, setMeetings] = useState<Meeting[]>([]);
  const [calls, setCalls] = useState<CallRecord[]>([]);
  const [joinCode, setJoinCode] = useState('');
  const [title, setTitle] = useState('');
  const [scheduledAt, setScheduledAt] = useState('');
  const [invitedEmails, setInvitedEmails] = useState('');
  const [waitingRoom, setWaitingRoom] = useState(false);
  const [muteOnJoin, setMuteOnJoin] = useState(false);
  const [creating, setCreating] = useState(false);
  const [playingRecordingUrl, setPlayingRecordingUrl] = useState<string | null>(null);

  useEffect(() => {
    if (!open) return;
    void rtcApi.listMeetings().then(setMeetings).catch(() => {});
    void rtcApi.getCallHistory().then(setCalls).catch(() => {});
  }, [open]);

  if (!open) return null;

  async function handleCreateMeeting(e: FormEvent) {
    e.preventDefault();
    setCreating(true);
    try {
      const emails = invitedEmails
        .split(',')
        .map((s) => s.trim())
        .filter(Boolean);
      const created = await rtcApi.createMeeting({
        title: title.trim(),
        scheduledAt: scheduledAt ? new Date(scheduledAt).toISOString() : null,
        waitingRoom,
        muteOnJoin,
        invitedEmails: emails,
      });
      setMeetings((prev) => [created, ...prev]);
      setTitle('');
      setScheduledAt('');
      setInvitedEmails('');
      if (!scheduledAt) {
        onClose();
        navigate(`/meet/${created.code}`);
      }
    } finally {
      setCreating(false);
    }
  }

  function handleJoinByCode(e: FormEvent) {
    e.preventDefault();
    const raw = joinCode.trim();
    if (!raw) return;
    const code = raw.includes('/meet/') ? raw.split('/meet/').pop() ?? raw : raw;
    onClose();
    navigate(`/meet/${code.trim()}`);
  }

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/80 p-4 backdrop-blur-sm">
      <div className="flex max-h-[90vh] w-full max-w-2xl flex-col rounded-2xl border border-slate-800 bg-slate-900 p-6 shadow-2xl">
        <div className="flex items-center justify-between mb-4">
          <div className="flex items-center gap-2">
            <Video className="h-5 w-5 text-emerald-400" />
            <h2 className="text-lg font-semibold text-slate-100">Video Meetings &amp; Calls</h2>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-800 hover:text-white"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <div className="mb-4 flex gap-2 border-b border-slate-800 pb-3 text-xs font-medium">
          <button
            type="button"
            onClick={() => setTab('meetings')}
            className={`inline-flex items-center gap-1.5 rounded-xl px-3 py-1.5 ${
              tab === 'meetings' ? 'bg-emerald-600 text-white' : 'bg-slate-950 text-slate-300'
            }`}
          >
            <Video className="h-3.5 w-3.5" /> Meetings
          </button>
          <button
            type="button"
            onClick={() => setTab('calls')}
            className={`inline-flex items-center gap-1.5 rounded-xl px-3 py-1.5 ${
              tab === 'calls' ? 'bg-emerald-600 text-white' : 'bg-slate-950 text-slate-300'
            }`}
          >
            <PhoneCall className="h-3.5 w-3.5" /> Call History
          </button>
        </div>

        <div className="flex-1 overflow-y-auto space-y-5">
          {tab === 'meetings' ? (
            <>
              <form onSubmit={handleJoinByCode} className="flex gap-2">
                <input
                  type="text"
                  value={joinCode}
                  onChange={(e) => setJoinCode(e.target.value)}
                  placeholder="Enter meeting code or link (e.g. abc-defg-hij)"
                  className="flex-1 rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-sm text-slate-100 focus:border-emerald-500 focus:outline-none"
                />
                <button
                  type="submit"
                  className="rounded-xl border border-emerald-500/40 bg-emerald-600/20 px-4 py-2 text-sm font-medium text-emerald-300 hover:bg-emerald-600/30"
                >
                  Join
                </button>
              </form>

              <form
                onSubmit={handleCreateMeeting}
                className="rounded-xl border border-slate-800 bg-slate-950/60 p-4 space-y-3"
              >
                <p className="text-xs font-semibold uppercase tracking-wider text-slate-400">
                  Start or Schedule a Meeting
                </p>
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                  <input
                    type="text"
                    required
                    minLength={2}
                    value={title}
                    onChange={(e) => setTitle(e.target.value)}
                    placeholder="Meeting title (e.g. Sprint Sync)"
                    className="rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-sm text-slate-100 focus:border-emerald-500 focus:outline-none"
                  />
                  <input
                    type="datetime-local"
                    value={scheduledAt}
                    onChange={(e) => setScheduledAt(e.target.value)}
                    className="rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-sm text-slate-100 focus:border-emerald-500 focus:outline-none"
                  />
                </div>
                <input
                  type="text"
                  value={invitedEmails}
                  onChange={(e) => setInvitedEmails(e.target.value)}
                  placeholder="Invite emails comma-separated (sends .ics calendar invite)"
                  className="w-full rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-slate-100 focus:border-emerald-500 focus:outline-none"
                />
                <div className="flex flex-wrap items-center justify-between gap-3">
                  <div className="flex items-center gap-4 text-xs text-slate-300">
                    <label className="inline-flex items-center gap-1.5">
                      <input
                        type="checkbox"
                        checked={waitingRoom}
                        onChange={(e) => setWaitingRoom(e.target.checked)}
                      />
                      Waiting room
                    </label>
                    <label className="inline-flex items-center gap-1.5">
                      <input
                        type="checkbox"
                        checked={muteOnJoin}
                        onChange={(e) => setMuteOnJoin(e.target.checked)}
                      />
                      Mute on join
                    </label>
                  </div>
                  <button
                    type="submit"
                    disabled={creating}
                    className="inline-flex items-center gap-1.5 rounded-xl bg-emerald-600 px-4 py-2 text-xs font-semibold text-white hover:bg-emerald-500 disabled:opacity-50"
                  >
                    <Plus className="h-3.5 w-3.5" />
                    {scheduledAt ? 'Schedule Meeting' : 'Start Instant Meeting'}
                  </button>
                </div>
              </form>

              {playingRecordingUrl && (
                <div className="rounded-xl border border-slate-700 bg-slate-950 p-3">
                  <div className="flex items-center justify-between mb-2">
                    <span className="text-xs font-medium text-emerald-300">Meeting Recording</span>
                    <button
                      type="button"
                      onClick={() => setPlayingRecordingUrl(null)}
                      className="text-xs text-slate-400 hover:text-white"
                    >
                      Close
                    </button>
                  </div>
                  <video
                    src={resolveApiAssetUrl(playingRecordingUrl)}
                    controls
                    className="w-full rounded-lg max-h-64"
                  />
                </div>
              )}

              <div className="space-y-2">
                {meetings.map((m) => (
                  <div
                    key={m.id}
                    className="flex items-center justify-between rounded-xl border border-slate-800 bg-slate-950/60 px-4 py-3"
                  >
                    <div className="min-w-0">
                      <p className="text-sm font-medium text-slate-100 truncate">{m.title}</p>
                      <p className="text-xs text-slate-400">
                        Code: <span className="font-mono text-emerald-300">{m.code}</span> •{' '}
                        {m.status}
                        {m.scheduledAt ? ` • ${formatChatTimestamp(m.scheduledAt)}` : ''}
                      </p>
                    </div>
                    <div className="flex items-center gap-2 shrink-0">
                      <a
                        href={resolveApiAssetUrl(`/api/meetings/${m.code}/ics`)}
                        title="Download .ics calendar invite"
                        className="rounded-lg border border-slate-700 p-1.5 text-slate-300 hover:bg-slate-800"
                      >
                        <Calendar className="h-4 w-4" />
                      </a>
                      {m.recordingUrl && (
                        <button
                          type="button"
                          onClick={() => setPlayingRecordingUrl(m.recordingUrl)}
                          title="Play recording"
                          className="rounded-lg border border-slate-700 p-1.5 text-emerald-300 hover:bg-slate-800"
                        >
                          <Film className="h-4 w-4" />
                        </button>
                      )}
                      {m.status !== 'ENDED' && (
                        <button
                          type="button"
                          onClick={() => {
                            onClose();
                            navigate(`/meet/${m.code}`);
                          }}
                          className="rounded-lg bg-emerald-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-emerald-500"
                        >
                          Join
                        </button>
                      )}
                    </div>
                  </div>
                ))}
              </div>
            </>
          ) : (
            <div className="space-y-2">
              {calls.length === 0 ? (
                <p className="py-8 text-center text-sm text-slate-500">No 1-to-1 calls yet.</p>
              ) : (
                calls.map((c) => (
                  <div
                    key={c.id}
                    className="flex items-center justify-between rounded-xl border border-slate-800 bg-slate-950/60 px-4 py-3 text-xs"
                  >
                    <div>
                      <p className="text-sm font-medium text-slate-100">
                        {c.peer?.name ?? 'Unknown'}
                      </p>
                      <p className="text-slate-400">
                        {c.callType} • {c.status}
                        {c.durationSeconds > 0 ? ` • ${c.durationSeconds}s` : ''}
                      </p>
                    </div>
                    <span className="text-slate-500">{formatChatTimestamp(c.startedAt)}</span>
                  </div>
                ))
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
