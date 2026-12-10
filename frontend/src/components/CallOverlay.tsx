import { useEffect, useRef } from 'react';
import { Mic, MicOff, Phone, PhoneOff, Video, VideoOff } from 'lucide-react';
import { useCallStore } from '../store/callStore';
import { Avatar } from './Avatar';

export function CallOverlay() {
  const phase = useCallStore((s) => s.phase);
  const callType = useCallStore((s) => s.callType);
  const peerName = useCallStore((s) => s.peerName);
  const peerAvatarUrl = useCallStore((s) => s.peerAvatarUrl);
  const localStream = useCallStore((s) => s.localStream);
  const remoteStream = useCallStore((s) => s.remoteStream);
  const muted = useCallStore((s) => s.muted);
  const cameraOff = useCallStore((s) => s.cameraOff);
  const acceptIncomingCall = useCallStore((s) => s.acceptIncomingCall);
  const declineIncomingCall = useCallStore((s) => s.declineIncomingCall);
  const hangup = useCallStore((s) => s.hangup);
  const toggleMute = useCallStore((s) => s.toggleMute);
  const toggleCamera = useCallStore((s) => s.toggleCamera);

  const localVideoRef = useRef<HTMLVideoElement | null>(null);
  const remoteVideoRef = useRef<HTMLVideoElement | null>(null);
  const handleCallSignalEvent = useCallStore((s) => s.handleCallSignalEvent);

  useEffect(() => {
    const onCallSignal = (ev: Event) => {
      const payload = (ev as CustomEvent).detail;
      if (payload) {
        void handleCallSignalEvent(payload);
      }
    };
    window.addEventListener('pulsemeet:call-signal', onCallSignal);
    return () => window.removeEventListener('pulsemeet:call-signal', onCallSignal);
  }, [handleCallSignalEvent]);

  useEffect(() => {
    if (localVideoRef.current && localStream) {
      localVideoRef.current.srcObject = localStream;
    }
  }, [localStream, phase]);

  useEffect(() => {
    if (remoteVideoRef.current && remoteStream) {
      remoteVideoRef.current.srcObject = remoteStream;
    }
  }, [remoteStream, phase]);

  if (phase === 'idle') return null;

  if (phase === 'ringing_in') {
    return (
      <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/80 p-4 backdrop-blur-sm">
        <div className="w-full max-w-sm rounded-2xl border border-slate-700 bg-slate-900 p-6 text-center shadow-2xl">
          <div className="mx-auto mb-3 flex justify-center">
            <Avatar name={peerName} avatarUrl={peerAvatarUrl} size="lg" />
          </div>
          <h3 className="text-lg font-semibold text-slate-100">{peerName ?? 'Incoming Call'}</h3>
          <p className="mt-1 text-xs text-emerald-300 animate-pulse">
            Incoming {callType === 'VIDEO' ? 'video' : 'audio'} call...
          </p>
          <div className="mt-6 flex items-center justify-center gap-4">
            <button
              type="button"
              onClick={declineIncomingCall}
              className="flex h-12 w-12 items-center justify-center rounded-full bg-red-600 text-white hover:bg-red-500"
              aria-label="Decline call"
            >
              <PhoneOff className="h-5 w-5" />
            </button>
            <button
              type="button"
              onClick={() => void acceptIncomingCall()}
              className="flex h-12 w-12 items-center justify-center rounded-full bg-emerald-600 text-white hover:bg-emerald-500"
              aria-label="Accept call"
            >
              <Phone className="h-5 w-5" />
            </button>
          </div>
        </div>
      </div>
    );
  }

  return (
    <div className="fixed inset-0 z-50 flex flex-col bg-slate-950 p-4">
      <div className="flex items-center justify-between pb-3">
        <div>
          <h3 className="text-base font-semibold text-slate-100">{peerName}</h3>
          <p className="text-xs text-slate-400">
            {phase === 'ringing_out' ? 'Ringing...' : 'Connected'}
          </p>
        </div>
      </div>

      <div className="relative flex flex-1 items-center justify-center overflow-hidden rounded-2xl border border-slate-800 bg-slate-900">
        {remoteStream && callType === 'VIDEO' ? (
          <video
            ref={remoteVideoRef}
            autoPlay
            playsInline
            className="h-full w-full object-cover"
          />
        ) : (
          <div className="flex flex-col items-center gap-3">
            <Avatar name={peerName} avatarUrl={peerAvatarUrl} size="lg" />
            <p className="text-sm text-slate-300">
              {phase === 'ringing_out' ? 'Calling...' : 'Audio connected'}
            </p>
            {remoteStream && <audio ref={remoteVideoRef} autoPlay />}
          </div>
        )}

        {localStream && callType === 'VIDEO' && (
          <video
            ref={localVideoRef}
            autoPlay
            muted
            playsInline
            className="absolute bottom-4 right-4 h-36 w-52 rounded-xl border border-slate-700 bg-slate-950 object-cover shadow-lg"
          />
        )}
      </div>

      <div className="mt-4 flex items-center justify-center gap-3">
        <button
          type="button"
          onClick={toggleMute}
          className={`flex h-12 w-12 items-center justify-center rounded-full border ${
            muted
              ? 'border-red-500 bg-red-600 text-white'
              : 'border-slate-700 bg-slate-800 text-slate-200 hover:bg-slate-700'
          }`}
          aria-label={muted ? 'Unmute' : 'Mute'}
        >
          {muted ? <MicOff className="h-5 w-5" /> : <Mic className="h-5 w-5" />}
        </button>

        {callType === 'VIDEO' && (
          <button
            type="button"
            onClick={toggleCamera}
            className={`flex h-12 w-12 items-center justify-center rounded-full border ${
              cameraOff
                ? 'border-red-500 bg-red-600 text-white'
                : 'border-slate-700 bg-slate-800 text-slate-200 hover:bg-slate-700'
            }`}
            aria-label={cameraOff ? 'Turn camera on' : 'Turn camera off'}
          >
            {cameraOff ? <VideoOff className="h-5 w-5" /> : <Video className="h-5 w-5" />}
          </button>
        )}

        <button
          type="button"
          onClick={hangup}
          className="flex h-12 w-14 items-center justify-center rounded-full bg-red-600 text-white hover:bg-red-500"
          aria-label="End call"
        >
          <PhoneOff className="h-5 w-5" />
        </button>
      </div>
    </div>
  );
}
