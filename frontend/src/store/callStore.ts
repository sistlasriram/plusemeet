import { create } from 'zustand';
import { rtcApi } from '../api/rtcApi';
import { CallType, IceServerConfig } from '../types';
import { useChatStore } from './chatStore';

export type CallPhase = 'idle' | 'ringing_out' | 'ringing_in' | 'active';

export interface IncomingCallData {
  callId: string;
  fromUserId: string;
  fromName: string;
  fromAvatarUrl?: string | null;
  chatId?: string | null;
  callType: CallType;
}

interface CallState {
  phase: CallPhase;
  callId: string | null;
  callType: CallType;
  peerUserId: string | null;
  peerName: string | null;
  peerAvatarUrl: string | null;
  chatId: string | null;
  localStream: MediaStream | null;
  remoteStream: MediaStream | null;
  muted: boolean;
  cameraOff: boolean;
  error: string | null;
  peerConnection: RTCPeerConnection | null;

  startOutgoingCall: (
    targetUserId: string,
    targetName: string,
    callType: CallType,
    chatId?: string | null,
    targetAvatarUrl?: string | null
  ) => Promise<void>;
  acceptIncomingCall: () => Promise<void>;
  declineIncomingCall: () => void;
  hangup: () => void;
  toggleMute: () => void;
  toggleCamera: () => void;
  handleCallSignalEvent: (payload: {
    callId: string;
    fromUserId: string;
    fromName: string;
    fromAvatarUrl?: string | null;
    chatId?: string | null;
    signalType: string;
    callType: CallType;
    data: Record<string, unknown>;
  }) => Promise<void>;
}

function sendCallSignal(body: {
  callId?: string | null;
  targetUserId: string;
  chatId?: string | null;
  signalType: string;
  callType?: CallType;
  data?: Record<string, unknown>;
}) {
  const client = useChatStore.getState().stompClient;
  if (!client || !client.connected) return;
  client.publish({
    destination: '/app/call.signal',
    body: JSON.stringify(body),
  });
}

async function createPeerConnection(
  targetUserId: string,
  callId: string | null,
  chatId: string | null,
  callType: CallType,
  localStream: MediaStream,
  onRemoteStream: (stream: MediaStream) => void
): Promise<RTCPeerConnection> {
  const iceServers: IceServerConfig[] = await rtcApi.getIceServers().catch(() => [
    { urls: ['stun:stun.l.google.com:19302'] },
  ]);

  const pc = new RTCPeerConnection({
    iceServers: iceServers.map((s) => ({
      urls: s.urls,
      ...(s.username ? { username: s.username } : {}),
      ...(s.credential ? { credential: s.credential } : {}),
    })),
  });

  localStream.getTracks().forEach((track) => pc.addTrack(track, localStream));

  const remote = new MediaStream();
  pc.ontrack = (event) => {
    event.streams[0]?.getTracks().forEach((t) => remote.addTrack(t));
    onRemoteStream(remote);
  };

  pc.onicecandidate = (event) => {
    if (event.candidate) {
      sendCallSignal({
        callId,
        targetUserId,
        chatId,
        signalType: 'ICE',
        callType,
        data: { candidate: event.candidate.toJSON() },
      });
    }
  };

  return pc;
}

export const useCallStore = create<CallState>((set, get) => ({
  phase: 'idle',
  callId: null,
  callType: 'VIDEO',
  peerUserId: null,
  peerName: null,
  peerAvatarUrl: null,
  chatId: null,
  localStream: null,
  remoteStream: null,
  muted: false,
  cameraOff: false,
  error: null,
  peerConnection: null,

  startOutgoingCall: async (targetUserId, targetName, callType, chatId = null, targetAvatarUrl = null) => {
    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        audio: true,
        video: callType === 'VIDEO',
      });
      set({
        phase: 'ringing_out',
        callId: null,
        callType,
        peerUserId: targetUserId,
        peerName: targetName,
        peerAvatarUrl: targetAvatarUrl,
        chatId,
        localStream: stream,
        remoteStream: null,
        muted: false,
        cameraOff: callType === 'AUDIO',
        error: null,
      });

      sendCallSignal({
        targetUserId,
        chatId,
        signalType: 'RING',
        callType,
      });
    } catch {
      set({ error: 'Camera/microphone permission is required to place a call' });
    }
  },

  acceptIncomingCall: async () => {
    const { peerUserId, callId, chatId, callType } = get();
    if (!peerUserId) return;

    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        audio: true,
        video: callType === 'VIDEO',
      });

      const pc = await createPeerConnection(
        peerUserId,
        callId,
        chatId,
        callType,
        stream,
        (remote) => set({ remoteStream: remote })
      );

      set({
        phase: 'active',
        localStream: stream,
        peerConnection: pc,
        muted: false,
        cameraOff: callType === 'AUDIO',
        error: null,
      });

      sendCallSignal({
        callId,
        targetUserId: peerUserId,
        chatId,
        signalType: 'ACCEPT',
        callType,
      });
    } catch {
      set({ error: 'Failed to access camera/microphone' });
      get().declineIncomingCall();
    }
  },

  declineIncomingCall: () => {
    const { peerUserId, callId, chatId, callType } = get();
    if (peerUserId) {
      sendCallSignal({
        callId,
        targetUserId: peerUserId,
        chatId,
        signalType: 'DECLINE',
        callType,
      });
    }
    get().hangup();
  },

  hangup: () => {
    const { phase, peerUserId, callId, chatId, callType, localStream, peerConnection } = get();
    if (phase !== 'idle' && peerUserId) {
      sendCallSignal({
        callId,
        targetUserId: peerUserId,
        chatId,
        signalType: 'HANGUP',
        callType,
      });
    }
    localStream?.getTracks().forEach((t) => t.stop());
    peerConnection?.close();
    set({
      phase: 'idle',
      callId: null,
      peerUserId: null,
      peerName: null,
      peerAvatarUrl: null,
      chatId: null,
      localStream: null,
      remoteStream: null,
      peerConnection: null,
      muted: false,
      cameraOff: false,
      error: null,
    });
  },

  toggleMute: () => {
    const next = !get().muted;
    get().localStream?.getAudioTracks().forEach((t) => {
      t.enabled = !next;
    });
    set({ muted: next });
  },

  toggleCamera: () => {
    const next = !get().cameraOff;
    get().localStream?.getVideoTracks().forEach((t) => {
      t.enabled = !next;
    });
    set({ cameraOff: next });
  },

  handleCallSignalEvent: async (payload) => {
    const { signalType, callId, fromUserId, fromName, fromAvatarUrl, chatId, callType, data } =
      payload;

    if (signalType === 'RING') {
      if (get().phase !== 'idle') {
        sendCallSignal({
          callId,
          targetUserId: fromUserId,
          chatId,
          signalType: 'DECLINE',
          callType,
        });
        return;
      }
      set({
        phase: 'ringing_in',
        callId,
        callType,
        peerUserId: fromUserId,
        peerName: fromName,
        peerAvatarUrl: fromAvatarUrl ?? null,
        chatId: chatId ?? null,
        error: null,
      });
      return;
    }

    if (signalType === 'ACCEPT') {
      const localStream = get().localStream;
      if (!localStream) return;
      const pc = await createPeerConnection(
        fromUserId,
        callId,
        chatId ?? null,
        callType,
        localStream,
        (remote) => set({ remoteStream: remote })
      );
      set({ phase: 'active', callId, peerConnection: pc });
      const offer = await pc.createOffer();
      await pc.setLocalDescription(offer);
      sendCallSignal({
        callId,
        targetUserId: fromUserId,
        chatId,
        signalType: 'OFFER',
        callType,
        data: { sdp: offer },
      });
      return;
    }

    if (signalType === 'OFFER') {
      const pc = get().peerConnection;
      const sdp = data?.sdp as RTCSessionDescriptionInit | undefined;
      if (!pc || !sdp) return;
      await pc.setRemoteDescription(new RTCSessionDescription(sdp));
      const answer = await pc.createAnswer();
      await pc.setLocalDescription(answer);
      sendCallSignal({
        callId,
        targetUserId: fromUserId,
        chatId,
        signalType: 'ANSWER',
        callType,
        data: { sdp: answer },
      });
      return;
    }

    if (signalType === 'ANSWER') {
      const pc = get().peerConnection;
      const sdp = data?.sdp as RTCSessionDescriptionInit | undefined;
      if (!pc || !sdp) return;
      await pc.setRemoteDescription(new RTCSessionDescription(sdp));
      return;
    }

    if (signalType === 'ICE') {
      const pc = get().peerConnection;
      const candidate = data?.candidate as RTCIceCandidateInit | undefined;
      if (!pc || !candidate) return;
      await pc.addIceCandidate(new RTCIceCandidate(candidate)).catch(() => {});
      return;
    }

    if (signalType === 'DECLINE' || signalType === 'HANGUP') {
      get().localStream?.getTracks().forEach((t) => t.stop());
      get().peerConnection?.close();
      set({
        phase: 'idle',
        callId: null,
        peerUserId: null,
        peerName: null,
        peerAvatarUrl: null,
        chatId: null,
        localStream: null,
        remoteStream: null,
        peerConnection: null,
        muted: false,
        cameraOff: false,
      });
    }
  },
}));
