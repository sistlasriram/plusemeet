import { FormEvent, lazy, Suspense, useCallback, useEffect, useRef, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { Room, RoomEvent, Track } from 'livekit-client';
import { Check, Copy, Hand, Lock, ShieldCheck, Unlock, UserCheck, UserX } from 'lucide-react';
import { resolveApiAssetUrl } from '../api/httpClient';
import { mediaApi } from '../api/mediaApi';
import { phase5Api } from '../api/phase5Api';
import { rtcApi } from '../api/rtcApi';
import { MeetingControlsBar } from '../components/MeetingControlsBar';
import { useAuthStore } from '../store/authStore';
import { useChatStore } from '../store/chatStore';
import { IceServerConfig, Meeting, MeetingChatMessage, WsEvent } from '../types';
import { createProcessedVideoTrack, VirtualBackgroundMode } from '../utils/virtualBackground';

const WhiteboardPanel = lazy(() =>
  import('../components/WhiteboardPanel').then((m) => ({ default: m.WhiteboardPanel }))
);

function VideoTile({
  stream,
  label,
  muted,
  handRaised,
  isActiveSpeaker,
  large,
}: {
  stream: MediaStream | null;
  label: string;
  muted?: boolean;
  handRaised?: boolean;
  isActiveSpeaker?: boolean;
  large?: boolean;
}) {
  const ref = useRef<HTMLVideoElement | null>(null);
  useEffect(() => {
    if (ref.current && stream) {
      ref.current.srcObject = stream;
    }
  }, [stream]);

  return (
    <div
      className={`relative overflow-hidden rounded-2xl border bg-slate-900 flex items-center justify-center ${
        isActiveSpeaker ? 'border-emerald-400 ring-2 ring-emerald-400/40' : 'border-slate-800'
      } ${large ? 'h-full min-h-[320px]' : 'aspect-video min-h-[180px]'}`}
    >
      {stream ? (
        <video
          ref={ref}
          autoPlay
          playsInline
          muted={muted}
          className="h-full w-full object-cover"
        />
      ) : (
        <div className="flex h-16 w-16 items-center justify-center rounded-full bg-slate-800 text-lg font-bold text-emerald-300">
          {label.slice(0, 2).toUpperCase()}
        </div>
      )}
      <div className="absolute bottom-2 left-2 flex items-center gap-1.5 rounded-lg bg-slate-950/75 px-2.5 py-1 text-xs text-slate-100">
        <span>{label}</span>
        {handRaised && <Hand className="h-3.5 w-3.5 text-amber-400" />}
      </div>
    </div>
  );
}

export function MeetingPage() {
  const { code = '' } = useParams<{ code: string }>();
  const navigate = useNavigate();
  const user = useAuthStore((s) => s.user);
  const stompClient = useChatStore((s) => s.stompClient);
  const connectStomp = useChatStore((s) => s.connectStomp);

  const [meeting, setMeeting] = useState<Meeting | null>(null);
  const [stage, setStage] = useState<'preview' | 'waiting' | 'active' | 'ended'>('preview');
  const [error, setError] = useState<string | null>(null);
  const [copied, setCopied] = useState(false);

  const [rawStream, setRawStream] = useState<MediaStream | null>(null);
  const [localStream, setLocalStream] = useState<MediaStream | null>(null);
  const [remoteStreams, setRemoteStreams] = useState<Record<string, MediaStream>>({});
  const [muted, setMuted] = useState(false);
  const [cameraOff, setCameraOff] = useState(false);
  const [screenSharing, setScreenSharing] = useState(false);
  const [handRaised, setHandRaised] = useState(false);
  const [bgMode, setBgMode] = useState<VirtualBackgroundMode>('none');
  const [layout, setLayout] = useState<'grid' | 'speaker'>('grid');
  const [activeSpeakerId, setActiveSpeakerId] = useState<string | null>(null);

  const [showChat, setShowChat] = useState(false);
  const [showHostPanel, setShowHostPanel] = useState(false);
  const [showWhiteboard, setShowWhiteboard] = useState(false);
  const [captionsOn, setCaptionsOn] = useState(false);
  const [captionLines, setCaptionLines] = useState<string[]>([]);
  const [aiNotes, setAiNotes] = useState<string | null>(null);
  const [chatMessages, setChatMessages] = useState<MeetingChatMessage[]>([]);
  const [chatInput, setChatInput] = useState('');
  const [floatingReaction, setFloatingReaction] = useState<string | null>(null);

  const [recording, setRecording] = useState(false);
  const [recordingStatus, setRecordingStatus] = useState<string | null>(null);

  const bgCleanupRef = useRef<() => void>(() => {});
  const peerConnsRef = useRef<Record<string, RTCPeerConnection>>({});
  const iceServersRef = useRef<IceServerConfig[]>([]);
  const livekitRoomRef = useRef<Room | null>(null);
  const recorderRef = useRef<MediaRecorder | null>(null);
  const recordedChunksRef = useRef<Blob[]>([]);
  const remoteStreamsRef = useRef<Record<string, MediaStream>>({});
  const recordingCanvasRef = useRef<HTMLCanvasElement | null>(null);
  const recordingContextRef = useRef<CanvasRenderingContext2D | null>(null);
  const recordingAnimationRef = useRef<number | null>(null);
  const recordingAudioContextRef = useRef<AudioContext | null>(null);
  const recordingVideosRef = useRef<Map<string, HTMLVideoElement>>(new Map());
  const previewVideoRef = useRef<HTMLVideoElement | null>(null);
  const speechRecRef = useRef<{ stop: () => void } | null>(null);

  useEffect(() => {
    remoteStreamsRef.current = remoteStreams;
  }, [remoteStreams]);

  useEffect(() => {
    connectStomp();
    void rtcApi
      .getMeeting(code)
      .then((m) => {
        setMeeting(m);
        if (m.status === 'ENDED') setStage('ended');
      })
      .catch(() => setError('Meeting not found'));

    navigator.mediaDevices
      ?.getUserMedia({ audio: true, video: true })
      .then((stream) => {
        setRawStream(stream);
        setLocalStream(stream);
      })
      .catch(() => setError('Allow camera/microphone permissions or join audio-only'));

    return () => {
      bgCleanupRef.current();
      if (recorderRef.current && recorderRef.current.state !== 'inactive') {
        recorderRef.current.stop();
      }
      if (recordingAnimationRef.current !== null) {
        cancelAnimationFrame(recordingAnimationRef.current);
        recordingAnimationRef.current = null;
      }
      void recordingAudioContextRef.current?.close();
      recordingAudioContextRef.current = null;
      livekitRoomRef.current?.disconnect();
      Object.values(peerConnsRef.current).forEach((pc) => pc.close());
    };
  }, [code, connectStomp]);

  useEffect(() => {
    if (previewVideoRef.current && localStream) {
      previewVideoRef.current.srcObject = localStream;
    }
  }, [localStream, stage]);

  const sendMeetingSignal = useCallback(
    (targetUserId: string, signalType: string, data: Record<string, unknown>) => {
      const client = useChatStore.getState().stompClient;
      if (!client || !client.connected) return;
      client.publish({
        destination: '/app/meeting.signal',
        body: JSON.stringify({ meetingCode: code, targetUserId, signalType, data }),
      });
    },
    [code]
  );

  const getOrCreateMeshPeer = useCallback(
    (peerUserId: string, stream: MediaStream | null): RTCPeerConnection => {
      const existing = peerConnsRef.current[peerUserId];
      if (existing) return existing;

      const pc = new RTCPeerConnection({
        iceServers: iceServersRef.current.map((s) => ({
          urls: s.urls,
          ...(s.username ? { username: s.username } : {}),
          ...(s.credential ? { credential: s.credential } : {}),
        })),
      });

      stream?.getTracks().forEach((t) => pc.addTrack(t, stream));
      pc.ontrack = (ev) => {
        const rem = ev.streams[0] ?? new MediaStream([ev.track]);
        setRemoteStreams((prev) => ({ ...prev, [peerUserId]: rem }));
      };
      pc.onicecandidate = (ev) => {
        if (ev.candidate) {
          sendMeetingSignal(peerUserId, 'ICE', { candidate: ev.candidate.toJSON() });
        }
      };
      peerConnsRef.current[peerUserId] = pc;
      return pc;
    },
    [sendMeetingSignal]
  );

  useEffect(() => {
    const onMeetingEvent = (ev: Event) => {
      const evt = (ev as CustomEvent<WsEvent>).detail;
      if (!evt || evt.chatId !== code) return;

      if (evt.type === 'MEETING_UPDATED' || evt.type === 'MEETING_WAITING_ROOM' || evt.type === 'MEETING_HAND_RAISE') {
        const updated = evt.payload as Meeting;
        setMeeting(updated);
        const me = updated.participants.find((p) => p.userId === user?.id);
        if (stage === 'waiting' && me?.state === 'ADMITTED') {
          void handleJoinMeeting();
        }
      } else if (evt.type === 'MEETING_REMOVED') {
        setError('You were removed from the meeting by the host.');
        setStage('ended');
      } else if (evt.type === 'MEETING_ENDED') {
        setStage('ended');
      } else if (evt.type === 'MEETING_MUTE_ALL') {
        localStream?.getAudioTracks().forEach((t) => {
          t.enabled = false;
        });
        setMuted(true);
      } else if (evt.type === 'MEETING_REACTION') {
        const p = evt.payload as { userName: string; emoji: string };
        setFloatingReaction(`${p.userName} ${p.emoji}`);
        setTimeout(() => setFloatingReaction(null), 2500);
      } else if (evt.type === 'MEETING_CHAT') {
        setChatMessages((prev) => [...prev, evt.payload as MeetingChatMessage]);
      } else if (evt.type === 'MEETING_SIGNAL') {
        const p = evt.payload as {
          fromUserId: string;
          signalType: string;
          data: Record<string, unknown>;
        };
        void (async () => {
          const pc = getOrCreateMeshPeer(p.fromUserId, localStream);
          if (p.signalType === 'OFFER' && p.data?.sdp) {
            await pc.setRemoteDescription(
              new RTCSessionDescription(p.data.sdp as RTCSessionDescriptionInit)
            );
            const ans = await pc.createAnswer();
            await pc.setLocalDescription(ans);
            sendMeetingSignal(p.fromUserId, 'ANSWER', { sdp: ans });
          } else if (p.signalType === 'ANSWER' && p.data?.sdp) {
            await pc.setRemoteDescription(
              new RTCSessionDescription(p.data.sdp as RTCSessionDescriptionInit)
            );
          } else if (p.signalType === 'ICE' && p.data?.candidate) {
            await pc.addIceCandidate(
              new RTCIceCandidate(p.data.candidate as RTCIceCandidateInit)
            ).catch(() => {});
          }
        })();
      }
    };

    window.addEventListener('pulsemeet:ws-event', onMeetingEvent);
    return () => window.removeEventListener('pulsemeet:ws-event', onMeetingEvent);
  }, [code, getOrCreateMeshPeer, localStream, sendMeetingSignal, stage, user?.id]);

  async function handleJoinMeeting() {
    setError(null);
    try {
      const resp = await rtcApi.joinMeeting(code);
      setMeeting(resp.meeting);
      iceServersRef.current = resp.iceServers ?? [];

      if (resp.participantState === 'WAITING') {
        setStage('waiting');
        return;
      }

      setStage('active');
      if (resp.meeting.muteOnJoin && resp.meeting.hostId !== user?.id) {
        localStream?.getAudioTracks().forEach((t) => {
          t.enabled = false;
        });
        setMuted(true);
      }

      if (resp.sfuMode === 'livekit' && resp.livekitUrl && resp.livekitToken) {
        const room = new Room();
        room.on(RoomEvent.TrackSubscribed, (track, _pub, participant) => {
          if (track.kind === Track.Kind.Video || track.kind === Track.Kind.Audio) {
            const mediaStream = new MediaStream([track.mediaStreamTrack]);
            setRemoteStreams((prev) => ({
              ...prev,
              [participant.identity]: mediaStream,
            }));
          }
        });
        room.on(RoomEvent.ActiveSpeakersChanged, (speakers) => {
          if (speakers.length > 0) {
            setActiveSpeakerId(speakers[0].identity);
          }
        });
        await room.connect(resp.livekitUrl, resp.livekitToken);
        if (localStream) {
          for (const track of localStream.getTracks()) {
            await room.localParticipant.publishTrack(track);
          }
        }
        livekitRoomRef.current = room;
      } else {
        // Mesh WebRTC fallback: initiate offers to already-admitted participants
        for (const p of resp.meeting.participants) {
          if (p.state === 'ADMITTED' && p.userId !== user?.id) {
            const pc = getOrCreateMeshPeer(p.userId, localStream);
            const offer = await pc.createOffer();
            await pc.setLocalDescription(offer);
            sendMeetingSignal(p.userId, 'OFFER', { sdp: offer });
          }
        }
      }
    } catch (err: unknown) {
      setError(
        (err as { response?: { data?: { message?: string } } })?.response?.data?.message ??
          'Unable to join meeting'
      );
    }
  }

  async function handleCycleBgMode() {
    if (!rawStream) return;
    const order: VirtualBackgroundMode[] = ['none', 'blur', 'studio'];
    const nextMode = order[(order.indexOf(bgMode) + 1) % order.length];
    bgCleanupRef.current();
    const processed = await createProcessedVideoTrack(rawStream, nextMode);
    bgCleanupRef.current = processed.stop;
    setLocalStream(processed.stream);
    setBgMode(nextMode);
  }

  function handleToggleMute() {
    const next = !muted;
    localStream?.getAudioTracks().forEach((t) => {
      t.enabled = !next;
    });
    setMuted(next);
  }

  function handleToggleCamera() {
    const next = !cameraOff;
    localStream?.getVideoTracks().forEach((t) => {
      t.enabled = !next;
    });
    setCameraOff(next);
  }

  async function handleToggleScreenShare() {
    if (screenSharing) {
      if (rawStream) setLocalStream(rawStream);
      setScreenSharing(false);
      return;
    }
    try {
      const screenStream = await navigator.mediaDevices.getDisplayMedia({ video: true });
      const screenTrack = screenStream.getVideoTracks()[0];
      screenTrack.onended = () => {
        if (rawStream) setLocalStream(rawStream);
        setScreenSharing(false);
      };
      setLocalStream(screenStream);
      setScreenSharing(true);
    } catch {
      // User cancelled screen share
    }
  }

  function handleToggleHand() {
    const next = !handRaised;
    setHandRaised(next);
    stompClient?.publish({
      destination: '/app/meeting.hand',
      body: JSON.stringify({ meetingCode: code, raised: next }),
    });
  }

  function handleSendReaction(emoji: string) {
    stompClient?.publish({
      destination: '/app/meeting.reaction',
      body: JSON.stringify({ meetingCode: code, emoji }),
    });
  }

  function handleToggleRecording() {
    if (recording) {
      recorderRef.current?.stop();
      setRecording(false);
      return;
    }
    if (!localStream || typeof MediaRecorder === 'undefined') {
      setRecordingStatus('Recording is not supported in this browser');
      return;
    }

    const canvas = document.createElement('canvas');
    canvas.width = 1280;
    canvas.height = 720;
    recordingCanvasRef.current = canvas;
    recordingContextRef.current = canvas.getContext('2d');
    if (!recordingContextRef.current) {
      setRecordingStatus('Unable to create meeting recording');
      return;
    }

    const drawFrame = () => {
      const ctx = recordingContextRef.current;
      if (!ctx) return;
      ctx.fillStyle = '#020617';
      ctx.fillRect(0, 0, canvas.width, canvas.height);

      const remoteEntries = Object.entries(remoteStreamsRef.current);
      const streams: Array<{ stream: MediaStream; label: string }> = [
        { stream: localStream, label: user?.name ?? 'You' },
        ...remoteEntries.map(([peerId, stream]) => ({
          stream,
          label: peerId,
        })),
      ];
      const columns = streams.length <= 1 ? 1 : streams.length <= 4 ? 2 : 3;
      const rows = Math.ceil(streams.length / columns);
      const gap = 10;
      const tileWidth = (canvas.width - gap * (columns + 1)) / columns;
      const tileHeight = (canvas.height - gap * (rows + 1)) / rows;

      streams.forEach(({ stream, label }, index) => {
        const column = index % columns;
        const row = Math.floor(index / columns);
        const x = gap + column * (tileWidth + gap);
        const y = gap + row * (tileHeight + gap);
        const videoKey = `${index}-${label}`;
        let video = recordingVideosRef.current.get(videoKey);
        if (!video) {
          video = document.createElement('video');
          video.muted = true;
          video.playsInline = true;
          recordingVideosRef.current.set(videoKey, video);
        }
        if (video.srcObject !== stream) {
          video.srcObject = stream;
          void video.play().catch(() => {});
        }

        ctx.save();
        ctx.beginPath();
        ctx.rect(x, y, tileWidth, tileHeight);
        ctx.clip();
        if (video.readyState >= 2) {
          ctx.drawImage(video, x, y, tileWidth, tileHeight);
        } else {
          ctx.fillStyle = '#0f172a';
          ctx.fillRect(x, y, tileWidth, tileHeight);
          ctx.fillStyle = '#6ee7b7';
          ctx.font = 'bold 48px sans-serif';
          ctx.textAlign = 'center';
          ctx.textBaseline = 'middle';
          ctx.fillText(label.slice(0, 2).toUpperCase(), x + tileWidth / 2, y + tileHeight / 2);
        }
        ctx.restore();
        ctx.fillStyle = 'rgba(2, 6, 23, 0.75)';
        ctx.fillRect(x + 12, y + tileHeight - 44, Math.min(220, tileWidth - 24), 32);
        ctx.fillStyle = '#f8fafc';
        ctx.font = '20px sans-serif';
        ctx.textAlign = 'left';
        ctx.textBaseline = 'middle';
        ctx.fillText(label, x + 24, y + tileHeight - 28);
      });

      recordingAnimationRef.current = requestAnimationFrame(drawFrame);
    };
    drawFrame();

    const canvasStream = canvas.captureStream(30);
    let audioContext: AudioContext | null = null;
    try {
      audioContext = new AudioContext();
      recordingAudioContextRef.current = audioContext;
      const destination = audioContext.createMediaStreamDestination();
      [localStream, ...Object.values(remoteStreamsRef.current)].forEach((stream) => {
        stream.getAudioTracks().forEach((track) => {
          if (track.readyState === 'ended') return;
          const sourceStream = new MediaStream([track]);
          const source = audioContext!.createMediaStreamSource(sourceStream);
          source.connect(destination);
        });
      });
      destination.stream.getAudioTracks().forEach((track) => canvasStream.addTrack(track));
    } catch {
      // Video-only recording remains available if Web Audio mixing fails.
    }

    const mimeType = [
      'video/webm;codecs=vp9,opus',
      'video/webm;codecs=vp8,opus',
      'video/webm',
    ].find((type) => MediaRecorder.isTypeSupported(type));
    const recorder = new MediaRecorder(canvasStream, mimeType ? { mimeType } : undefined);
    recordedChunksRef.current = [];
    recorder.ondataavailable = (ev) => {
      if (ev.data.size > 0) recordedChunksRef.current.push(ev.data);
    };
    recorder.onstop = async () => {
      if (recordingAnimationRef.current !== null) {
        cancelAnimationFrame(recordingAnimationRef.current);
        recordingAnimationRef.current = null;
      }
      void recordingAudioContextRef.current?.close();
      recordingAudioContextRef.current = null;
      recordingVideosRef.current.forEach((video) => {
        video.srcObject = null;
      });
      recordingVideosRef.current.clear();
      canvasStream.getTracks().forEach((track) => track.stop());
      const blob = new Blob(recordedChunksRef.current, { type: recorder.mimeType || 'video/webm' });
      if (blob.size === 0) return;
      setRecordingStatus('Uploading recording...');
      try {
        const att = await mediaApi.uploadFile(blob, `meeting-${code}-${Date.now()}.webm`);
        const updated = await rtcApi.attachRecording(code, att.url);
        setMeeting(updated);
        setRecordingStatus('Recording saved!');
      } catch {
        setRecordingStatus('Failed to upload recording');
      }
    };
    recorderRef.current = recorder;
    recorder.start();
    setRecording(true);
  }

  function handleSendChat(e: FormEvent) {
    e.preventDefault();
    if (!chatInput.trim()) return;
    stompClient?.publish({
      destination: '/app/meeting.chat',
      body: JSON.stringify({ meetingCode: code, content: chatInput.trim() }),
    });
    setChatInput('');
  }

  async function handleLeave() {
    speechRecRef.current?.stop();
    await rtcApi.leaveMeeting(code).catch(() => {});
    rawStream?.getTracks().forEach((t) => t.stop());
    localStream?.getTracks().forEach((t) => t.stop());
    livekitRoomRef.current?.disconnect();
    navigate('/');
  }

  function handleToggleCaptions() {
    if (captionsOn) {
      speechRecRef.current?.stop();
      speechRecRef.current = null;
      setCaptionsOn(false);
      return;
    }
    const win = window as unknown as {
      SpeechRecognition?: new () => {
        continuous: boolean;
        interimResults: boolean;
        onresult: ((e: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void) | null;
        start: () => void;
        stop: () => void;
      };
      webkitSpeechRecognition?: new () => {
        continuous: boolean;
        interimResults: boolean;
        onresult: ((e: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void) | null;
        start: () => void;
        stop: () => void;
      };
    };
    const Rec = win.SpeechRecognition ?? win.webkitSpeechRecognition;
    if (!Rec) {
      setCaptionLines((prev) => [...prev, 'Live SpeechRecognition not supported in this browser']);
      setCaptionsOn(true);
      return;
    }
    const rec = new Rec();
    rec.continuous = true;
    rec.interimResults = false;
    rec.onresult = (e) => {
      const lastIdx = e.results.length - 1;
      const text = e.results[lastIdx]?.[0]?.transcript?.trim();
      if (text) {
        setCaptionLines((prev) => [...prev.slice(-19), `${user?.name ?? 'Speaker'}: ${text}`]);
      }
    };
    try {
      rec.start();
      speechRecRef.current = rec;
      setCaptionsOn(true);
    } catch {
      setCaptionLines((prev) => [...prev, 'Unable to start live speech captions in this browser']);
    }
  }

  async function handleGenerateNotes() {
    const transcript =
      captionLines.join('\n') ||
      chatMessages.map((m) => `${m.senderName}: ${m.content}`).join('\n') ||
      `${meeting?.title ?? code} discussion`;
    const res = await phase5Api.generateMeetingNotes(code, transcript);
    setAiNotes(res.result);
  }

  const isHost = Boolean(meeting && user && meeting.hostId === user.id);
  const admittedParticipants = (meeting?.participants ?? []).filter(
    (p) => p.state === 'ADMITTED'
  );
  const waitingParticipants = (meeting?.participants ?? []).filter(
    (p) => p.state === 'WAITING'
  );

  if (stage === 'ended') {
    return (
      <div className="flex min-h-screen flex-col items-center justify-center bg-slate-950 p-6 text-center">
        <div className="max-w-md rounded-2xl border border-slate-800 bg-slate-900 p-8">
          <h1 className="text-xl font-semibold text-slate-100">Meeting Ended</h1>
          <p className="mt-2 text-sm text-slate-400">{error ?? 'Thank you for joining.'}</p>
          {meeting?.recordingUrl && (
            <div className="mt-4">
              <video
                src={resolveApiAssetUrl(meeting.recordingUrl)}
                controls
                className="w-full rounded-xl"
              />
            </div>
          )}
          <button
            type="button"
            onClick={() => navigate('/')}
            className="mt-6 rounded-xl bg-emerald-600 px-5 py-2.5 text-sm font-medium text-white hover:bg-emerald-500"
          >
            Back to Chats
          </button>
        </div>
      </div>
    );
  }

  if (stage === 'preview' || stage === 'waiting') {
    return (
      <div className="flex min-h-screen items-center justify-center bg-slate-950 p-4">
        <div className="w-full max-w-2xl rounded-2xl border border-slate-800 bg-slate-900 p-6 shadow-2xl">
          <div className="flex items-center justify-between mb-4">
            <div>
              <h1 className="text-xl font-bold text-slate-100">
                {meeting?.title ?? `Meeting ${code}`}
              </h1>
              <p className="text-xs text-slate-400">Code: {code}</p>
            </div>
            <button
              type="button"
              onClick={() => navigate('/')}
              className="rounded-xl border border-slate-700 px-3 py-1.5 text-xs text-slate-300 hover:bg-slate-800"
            >
              Back
            </button>
          </div>

          <div className="aspect-video overflow-hidden rounded-2xl border border-slate-800 bg-slate-950 flex items-center justify-center">
            {localStream ? (
              <video
                ref={previewVideoRef}
                autoPlay
                muted
                playsInline
                className="h-full w-full object-cover"
              />
            ) : (
              <p className="text-sm text-slate-500">Camera preview unavailable</p>
            )}
          </div>

          {error && (
            <p className="mt-3 rounded-xl bg-red-500/10 border border-red-500/30 px-3 py-2 text-xs text-red-300">
              {error}
            </p>
          )}

          {stage === 'waiting' ? (
            <div className="mt-5 rounded-xl border border-amber-500/30 bg-amber-500/10 p-4 text-center">
              <p className="text-sm font-medium text-amber-200">
                Waiting for the host to admit you...
              </p>
            </div>
          ) : (
            <div className="mt-5 flex flex-wrap items-center justify-between gap-3">
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={handleToggleMute}
                  className="rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-slate-200"
                >
                  {muted ? 'Unmute Mic' : 'Mute Mic'}
                </button>
                <button
                  type="button"
                  onClick={handleToggleCamera}
                  className="rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-slate-200"
                >
                  {cameraOff ? 'Turn Cam On' : 'Turn Cam Off'}
                </button>
                <button
                  type="button"
                  onClick={() => void handleCycleBgMode()}
                  className="rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-slate-200"
                >
                  BG: {bgMode}
                </button>
              </div>
              <button
                type="button"
                onClick={() => void handleJoinMeeting()}
                className="rounded-xl bg-emerald-600 px-6 py-2.5 text-sm font-semibold text-white hover:bg-emerald-500"
              >
                Join Meeting
              </button>
            </div>
          )}
        </div>
      </div>
    );
  }

  return (
    <div className="flex h-screen w-screen flex-col bg-slate-950">
      <header className="flex items-center justify-between border-b border-slate-800 bg-slate-900 px-4 py-2.5">
        <div className="flex items-center gap-3">
          <h1 className="text-sm font-semibold text-slate-100">{meeting?.title}</h1>
          <button
            type="button"
            onClick={() => {
              void navigator.clipboard?.writeText(window.location.href);
              setCopied(true);
              setTimeout(() => setCopied(false), 1500);
            }}
            className="inline-flex items-center gap-1 rounded-lg border border-slate-700 bg-slate-950 px-2 py-1 text-xs text-slate-300"
          >
            {copied ? <Check className="h-3 w-3 text-emerald-400" /> : <Copy className="h-3 w-3" />}
            {code}
          </button>
          {meeting?.locked && (
            <span className="inline-flex items-center gap-1 rounded bg-amber-500/20 px-2 py-0.5 text-[11px] text-amber-300">
              <Lock className="h-3 w-3" /> Locked
            </span>
          )}
          {recordingStatus && (
            <span className="text-xs text-emerald-300">{recordingStatus}</span>
          )}
        </div>
        {floatingReaction && (
          <div className="rounded-full bg-slate-800 px-3 py-1 text-xs text-white animate-bounce">
            {floatingReaction}
          </div>
        )}
      </header>

      <div className="flex flex-1 min-h-0">
        <main className="flex-1 overflow-y-auto p-4">
          <div
            className={`grid gap-3 h-full ${
              layout === 'speaker'
                ? 'grid-cols-1'
                : admittedParticipants.length <= 2
                ? 'grid-cols-1 md:grid-cols-2'
                : 'grid-cols-1 sm:grid-cols-2 lg:grid-cols-3'
            }`}
          >
            <VideoTile
              stream={localStream}
              label={`${user?.name ?? 'You'} (You)`}
              muted={true}
              handRaised={handRaised}
              isActiveSpeaker={activeSpeakerId === user?.id}
              large={layout === 'speaker' && activeSpeakerId === user?.id}
            />
            {admittedParticipants
              .filter((p) => p.userId !== user?.id)
              .map((p) => (
                <VideoTile
                  key={p.userId}
                  stream={remoteStreams[p.userId] ?? null}
                  label={p.name}
                  handRaised={p.handRaised}
                  isActiveSpeaker={activeSpeakerId === p.userId}
                  large={layout === 'speaker' && activeSpeakerId === p.userId}
                />
              ))}
          </div>
        </main>

        {showWhiteboard && (
          <Suspense fallback={null}>
            <WhiteboardPanel
              meetingCode={code}
              onEmit={(payload) =>
                stompClient?.publish({
                  destination: '/app/meeting.whiteboard',
                  body: JSON.stringify(payload),
                })
              }
            />
          </Suspense>
        )}

        {showChat && (
          <aside className="w-80 border-l border-slate-800 bg-slate-900 flex flex-col">
            <div className="border-b border-slate-800 px-4 py-3 text-xs font-semibold uppercase text-slate-400">
              In-Meeting Chat
            </div>
            <div className="flex-1 overflow-y-auto p-3 space-y-2">
              {chatMessages.map((m) => (
                <div key={m.id} className="rounded-xl bg-slate-950 p-2.5 text-xs">
                  <p className="font-semibold text-emerald-300">{m.senderName}</p>
                  <p className="mt-0.5 text-slate-200">{m.content}</p>
                </div>
              ))}
            </div>
            <form onSubmit={handleSendChat} className="border-t border-slate-800 p-2 flex gap-2">
              <input
                type="text"
                value={chatInput}
                onChange={(e) => setChatInput(e.target.value)}
                placeholder="Send message..."
                className="flex-1 rounded-lg border border-slate-700 bg-slate-950 px-2.5 py-1.5 text-xs text-slate-100"
              />
              <button
                type="submit"
                className="rounded-lg bg-emerald-600 px-3 py-1.5 text-xs font-medium text-white"
              >
                Send
              </button>
            </form>
          </aside>
        )}

        {isHost && showHostPanel && meeting && (
          <aside className="w-80 border-l border-slate-800 bg-slate-900 p-4 overflow-y-auto space-y-4">
            <h2 className="text-xs font-semibold uppercase tracking-wider text-amber-300">
              Host Controls
            </h2>
            <div className="grid grid-cols-2 gap-2 text-xs">
              <button
                type="button"
                onClick={() => void rtcApi.muteAll(code)}
                className="rounded-xl border border-slate-700 bg-slate-950 py-2 text-slate-200 hover:bg-slate-800"
              >
                Mute All
              </button>
              <button
                type="button"
                onClick={() => void rtcApi.setLocked(code, !meeting.locked).then(setMeeting)}
                className="inline-flex items-center justify-center gap-1 rounded-xl border border-slate-700 bg-slate-950 py-2 text-slate-200 hover:bg-slate-800"
              >
                {meeting.locked ? <Unlock className="h-3.5 w-3.5" /> : <Lock className="h-3.5 w-3.5" />}
                {meeting.locked ? 'Unlock' : 'Lock'}
              </button>
              <button
                type="button"
                onClick={() =>
                  void rtcApi.setWaitingRoom(code, !meeting.waitingRoom).then(setMeeting)
                }
                className="col-span-2 rounded-xl border border-slate-700 bg-slate-950 py-2 text-slate-200 hover:bg-slate-800"
              >
                Waiting Room: {meeting.waitingRoom ? 'ON' : 'OFF'}
              </button>
            </div>

            {waitingParticipants.length > 0 && (
              <div>
                <p className="text-xs font-semibold text-slate-400 mb-2">
                  Waiting Room ({waitingParticipants.length})
                </p>
                <div className="space-y-1.5">
                  {waitingParticipants.map((p) => (
                    <div
                      key={p.userId}
                      className="flex items-center justify-between rounded-xl bg-slate-950 px-3 py-2 text-xs"
                    >
                      <span className="truncate text-slate-200">{p.name}</span>
                      <div className="flex gap-1">
                        <button
                          type="button"
                          onClick={() => void rtcApi.admitParticipant(code, p.userId).then(setMeeting)}
                          className="rounded bg-emerald-600 p-1 text-white"
                          title="Admit"
                        >
                          <UserCheck className="h-3.5 w-3.5" />
                        </button>
                        <button
                          type="button"
                          onClick={() => void rtcApi.rejectParticipant(code, p.userId).then(setMeeting)}
                          className="rounded bg-red-600 p-1 text-white"
                          title="Reject"
                        >
                          <UserX className="h-3.5 w-3.5" />
                        </button>
                      </div>
                    </div>
                  ))}
                </div>
              </div>
            )}

            <div>
              <p className="text-xs font-semibold text-slate-400 mb-2">
                Participants ({admittedParticipants.length})
              </p>
              <div className="space-y-1.5">
                {admittedParticipants
                  .filter((p) => p.userId !== user?.id)
                  .map((p) => (
                    <div
                      key={p.userId}
                      className="flex items-center justify-between rounded-xl bg-slate-950 px-3 py-2 text-xs"
                    >
                      <span className="truncate text-slate-200">{p.name}</span>
                      <div className="flex gap-1">
                        <button
                          type="button"
                          onClick={() => void rtcApi.transferHost(code, p.userId).then(setMeeting)}
                          className="rounded border border-slate-700 p-1 text-amber-300"
                          title="Make host"
                        >
                          <ShieldCheck className="h-3.5 w-3.5" />
                        </button>
                        <button
                          type="button"
                          onClick={() => void rtcApi.removeParticipant(code, p.userId).then(setMeeting)}
                          className="rounded border border-slate-700 p-1 text-red-300"
                          title="Remove"
                        >
                          <UserX className="h-3.5 w-3.5" />
                        </button>
                      </div>
                    </div>
                  ))}
              </div>
            </div>
          </aside>
        )}
      </div>

      {(captionsOn || aiNotes) && (
        <div className="border-t border-slate-800 bg-slate-900/90 px-4 py-2 text-xs flex items-center justify-between gap-3">
          <div className="min-w-0">
            {aiNotes ? (
              <p className="text-purple-200 whitespace-pre-wrap">{aiNotes}</p>
            ) : (
              <p className="text-sky-200 truncate">
                {captionLines[captionLines.length - 1] ?? 'Listening for speech...'}
              </p>
            )}
          </div>
          <button
            type="button"
            onClick={() => void handleGenerateNotes()}
            className="rounded-lg bg-purple-600/30 border border-purple-500/40 px-2.5 py-1 text-[11px] text-purple-200 hover:bg-purple-600/50 shrink-0"
          >
            AI Meeting Notes
          </button>
        </div>
      )}

      <MeetingControlsBar
        muted={muted}
        cameraOff={cameraOff}
        screenSharing={screenSharing}
        handRaised={handRaised}
        recording={recording}
        isHost={isHost}
        layout={layout}
        bgMode={bgMode}
        showChat={showChat}
        showHostPanel={showHostPanel}
        showWhiteboard={showWhiteboard}
        captionsOn={captionsOn}
        onToggleMute={handleToggleMute}
        onToggleCamera={handleToggleCamera}
        onToggleScreenShare={() => void handleToggleScreenShare()}
        onToggleHand={handleToggleHand}
        onToggleRecording={handleToggleRecording}
        onToggleLayout={() => setLayout((l) => (l === 'grid' ? 'speaker' : 'grid'))}
        onCycleBgMode={() => void handleCycleBgMode()}
        onSendReaction={handleSendReaction}
        onToggleChat={() => setShowChat((v) => !v)}
        onToggleHostPanel={() => setShowHostPanel((v) => !v)}
        onToggleWhiteboard={() => setShowWhiteboard((v) => !v)}
        onToggleCaptions={handleToggleCaptions}
        onLeave={() => void handleLeave()}
        onEndForAll={isHost ? () => void rtcApi.endMeeting(code) : undefined}
      />
    </div>
  );
}
