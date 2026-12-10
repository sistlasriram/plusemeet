import {
  Captions,
  Circle,
  Hand,
  LayoutGrid,
  MessageSquare,
  Mic,
  MicOff,
  MonitorUp,
  PenTool,
  PhoneOff,
  Shield,
  Sparkles,
  Square,
  Users,
  Video,
  VideoOff,
} from 'lucide-react';
import { VirtualBackgroundMode } from '../utils/virtualBackground';

const MEETING_REACTIONS = ['👍', '👏', '🎉', '❤️', '😂'];

interface MeetingControlsBarProps {
  muted: boolean;
  cameraOff: boolean;
  screenSharing: boolean;
  handRaised: boolean;
  recording: boolean;
  isHost: boolean;
  layout: 'grid' | 'speaker';
  bgMode: VirtualBackgroundMode;
  showChat: boolean;
  showHostPanel: boolean;
  showWhiteboard?: boolean;
  captionsOn?: boolean;
  onToggleMute: () => void;
  onToggleCamera: () => void;
  onToggleScreenShare: () => void;
  onToggleHand: () => void;
  onToggleRecording: () => void;
  onToggleLayout: () => void;
  onCycleBgMode: () => void;
  onSendReaction: (emoji: string) => void;
  onToggleChat: () => void;
  onToggleHostPanel: () => void;
  onToggleWhiteboard?: () => void;
  onToggleCaptions?: () => void;
  onLeave: () => void;
  onEndForAll?: () => void;
}

export function MeetingControlsBar({
  muted,
  cameraOff,
  screenSharing,
  handRaised,
  recording,
  isHost,
  layout,
  bgMode,
  showChat,
  showHostPanel,
  showWhiteboard = false,
  captionsOn = false,
  onToggleMute,
  onToggleCamera,
  onToggleScreenShare,
  onToggleHand,
  onToggleRecording,
  onToggleLayout,
  onCycleBgMode,
  onSendReaction,
  onToggleChat,
  onToggleHostPanel,
  onToggleWhiteboard,
  onToggleCaptions,
  onLeave,
  onEndForAll,
}: MeetingControlsBarProps) {
  return (
    <footer className="border-t border-slate-800 bg-slate-900/95 px-4 py-3 flex flex-wrap items-center justify-between gap-2">
      <div className="flex items-center gap-1.5">
        {MEETING_REACTIONS.map((emoji) => (
          <button
            key={emoji}
            type="button"
            onClick={() => onSendReaction(emoji)}
            aria-label={`React ${emoji}`}
            className="rounded-lg border border-slate-800 bg-slate-950 px-2 py-1 text-sm hover:bg-slate-800"
          >
            {emoji}
          </button>
        ))}
      </div>

      <div className="flex flex-wrap items-center gap-2">
        <button
          type="button"
          onClick={onToggleMute}
          aria-label={muted ? 'Unmute microphone' : 'Mute microphone'}
          className={`flex h-10 w-10 items-center justify-center rounded-xl border ${
            muted
              ? 'border-red-500 bg-red-600 text-white'
              : 'border-slate-700 bg-slate-800 text-slate-100 hover:bg-slate-700'
          }`}
        >
          {muted ? <MicOff className="h-4 w-4" /> : <Mic className="h-4 w-4" />}
        </button>

        <button
          type="button"
          onClick={onToggleCamera}
          aria-label={cameraOff ? 'Turn camera on' : 'Turn camera off'}
          className={`flex h-10 w-10 items-center justify-center rounded-xl border ${
            cameraOff
              ? 'border-red-500 bg-red-600 text-white'
              : 'border-slate-700 bg-slate-800 text-slate-100 hover:bg-slate-700'
          }`}
        >
          {cameraOff ? <VideoOff className="h-4 w-4" /> : <Video className="h-4 w-4" />}
        </button>

        <button
          type="button"
          onClick={onToggleScreenShare}
          aria-label="Toggle screen share"
          className={`flex h-10 w-10 items-center justify-center rounded-xl border ${
            screenSharing
              ? 'border-emerald-500 bg-emerald-600 text-white'
              : 'border-slate-700 bg-slate-800 text-slate-100 hover:bg-slate-700'
          }`}
        >
          <MonitorUp className="h-4 w-4" />
        </button>

        <button
          type="button"
          onClick={onToggleHand}
          aria-label={handRaised ? 'Lower hand' : 'Raise hand'}
          className={`flex h-10 w-10 items-center justify-center rounded-xl border ${
            handRaised
              ? 'border-amber-500 bg-amber-500 text-slate-950'
              : 'border-slate-700 bg-slate-800 text-slate-100 hover:bg-slate-700'
          }`}
        >
          <Hand className="h-4 w-4" />
        </button>

        <button
          type="button"
          onClick={onCycleBgMode}
          aria-label="Virtual background"
          title={`Background: ${bgMode}`}
          className={`inline-flex h-10 items-center gap-1.5 rounded-xl border px-3 text-xs ${
            bgMode !== 'none'
              ? 'border-emerald-500 bg-emerald-600/20 text-emerald-200'
              : 'border-slate-700 bg-slate-800 text-slate-200 hover:bg-slate-700'
          }`}
        >
          <Sparkles className="h-3.5 w-3.5" />
          <span>{bgMode === 'none' ? 'BG' : bgMode}</span>
        </button>

        {isHost && (
          <button
            type="button"
            onClick={onToggleRecording}
            aria-label={recording ? 'Stop recording' : 'Record meeting'}
            className={`inline-flex h-10 items-center gap-1.5 rounded-xl border px-3 text-xs ${
              recording
                ? 'border-red-500 bg-red-600 text-white'
                : 'border-slate-700 bg-slate-800 text-slate-200 hover:bg-slate-700'
            }`}
          >
            {recording ? <Square className="h-3.5 w-3.5" /> : <Circle className="h-3.5 w-3.5" />}
            <span>{recording ? 'Stop' : 'Rec'}</span>
          </button>
        )}

        <button
          type="button"
          onClick={onLeave}
          aria-label="Leave meeting"
          className="inline-flex h-10 items-center gap-1.5 rounded-xl bg-red-600 px-3.5 text-xs font-semibold text-white hover:bg-red-500"
        >
          <PhoneOff className="h-4 w-4" /> Leave
        </button>

        {isHost && onEndForAll && (
          <button
            type="button"
            onClick={onEndForAll}
            className="inline-flex h-10 items-center rounded-xl border border-red-500/40 bg-red-500/10 px-3 text-xs font-medium text-red-300 hover:bg-red-500/20"
          >
            End All
          </button>
        )}
      </div>

      <div className="flex items-center gap-1.5">
        <button
          type="button"
          onClick={onToggleLayout}
          aria-label="Switch layout"
          className="inline-flex h-10 items-center gap-1 rounded-xl border border-slate-700 bg-slate-800 px-3 text-xs text-slate-200 hover:bg-slate-700"
        >
          {layout === 'grid' ? <Users className="h-3.5 w-3.5" /> : <LayoutGrid className="h-3.5 w-3.5" />}
          <span>{layout === 'grid' ? 'Grid' : 'Speaker'}</span>
        </button>

        {onToggleCaptions && (
          <button
            type="button"
            onClick={onToggleCaptions}
            aria-label="Toggle live captions"
            className={`flex h-10 w-10 items-center justify-center rounded-xl border ${
              captionsOn
                ? 'border-sky-500 bg-sky-600/20 text-sky-300'
                : 'border-slate-700 bg-slate-800 text-slate-200 hover:bg-slate-700'
            }`}
          >
            <Captions className="h-4 w-4" />
          </button>
        )}

        {onToggleWhiteboard && (
          <button
            type="button"
            onClick={onToggleWhiteboard}
            aria-label="Toggle whiteboard"
            className={`flex h-10 w-10 items-center justify-center rounded-xl border ${
              showWhiteboard
                ? 'border-emerald-500 bg-emerald-600/20 text-emerald-300'
                : 'border-slate-700 bg-slate-800 text-slate-200 hover:bg-slate-700'
            }`}
          >
            <PenTool className="h-4 w-4" />
          </button>
        )}

        <button
          type="button"
          onClick={onToggleChat}
          aria-label="Toggle meeting chat"
          className={`flex h-10 w-10 items-center justify-center rounded-xl border ${
            showChat
              ? 'border-emerald-500 bg-emerald-600/20 text-emerald-300'
              : 'border-slate-700 bg-slate-800 text-slate-200 hover:bg-slate-700'
          }`}
        >
          <MessageSquare className="h-4 w-4" />
        </button>

        {isHost && (
          <button
            type="button"
            onClick={onToggleHostPanel}
            aria-label="Toggle host controls"
            className={`flex h-10 w-10 items-center justify-center rounded-xl border ${
              showHostPanel
                ? 'border-amber-500 bg-amber-500/20 text-amber-300'
                : 'border-slate-700 bg-slate-800 text-slate-200 hover:bg-slate-700'
            }`}
          >
            <Shield className="h-4 w-4" />
          </button>
        )}
      </div>
    </footer>
  );
}
