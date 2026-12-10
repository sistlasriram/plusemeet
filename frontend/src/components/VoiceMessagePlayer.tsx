import { useEffect, useRef, useState } from 'react';
import { Pause, Play } from 'lucide-react';

const WAVEFORM_BARS = [28, 52, 76, 40, 88, 64, 45, 92, 58, 74, 38, 82, 60, 44, 70, 50, 84, 42];
const SPEEDS = [1, 1.5, 2] as const;

interface VoiceMessagePlayerProps {
  src: string;
  durationSeconds?: number | null;
  isMine?: boolean;
}

function formatSec(sec: number): string {
  const s = Math.max(0, Math.floor(sec));
  const mins = Math.floor(s / 60);
  const rem = s % 60;
  return `${mins}:${rem.toString().padStart(2, '0')}`;
}

export function VoiceMessagePlayer({ src, durationSeconds, isMine }: VoiceMessagePlayerProps) {
  const audioRef = useRef<HTMLAudioElement | null>(null);
  const [playing, setPlaying] = useState(false);
  const [currentTime, setCurrentTime] = useState(0);
  const [duration, setDuration] = useState(durationSeconds ?? 0);
  const [speedIndex, setSpeedIndex] = useState(0);

  useEffect(() => {
    const audio = audioRef.current;
    if (!audio) return;

    const onTimeUpdate = () => setCurrentTime(audio.currentTime);
    const onLoaded = () => {
      if (Number.isFinite(audio.duration) && audio.duration > 0) {
        setDuration(audio.duration);
      }
    };
    const onEnded = () => {
      setPlaying(false);
      setCurrentTime(0);
    };

    audio.addEventListener('timeupdate', onTimeUpdate);
    audio.addEventListener('loadedmetadata', onLoaded);
    audio.addEventListener('ended', onEnded);
    return () => {
      audio.removeEventListener('timeupdate', onTimeUpdate);
      audio.removeEventListener('loadedmetadata', onLoaded);
      audio.removeEventListener('ended', onEnded);
    };
  }, []);

  function togglePlay() {
    const audio = audioRef.current;
    if (!audio) return;
    if (playing) {
      audio.pause();
      setPlaying(false);
    } else {
      audio.playbackRate = SPEEDS[speedIndex];
      void audio.play();
      setPlaying(true);
    }
  }

  function cycleSpeed() {
    const nextIdx = (speedIndex + 1) % SPEEDS.length;
    setSpeedIndex(nextIdx);
    if (audioRef.current) {
      audioRef.current.playbackRate = SPEEDS[nextIdx];
    }
  }

  const progress = duration > 0 ? Math.min(1, currentTime / duration) : 0;

  return (
    <div className="flex items-center gap-2.5 min-w-[210px]">
      <audio ref={audioRef} src={src} preload="metadata" />
      <button
        type="button"
        onClick={togglePlay}
        aria-label={playing ? 'Pause voice note' : 'Play voice note'}
        className={`flex h-8 w-8 items-center justify-center rounded-full shrink-0 ${
          isMine
            ? 'bg-emerald-500 text-white hover:bg-emerald-400'
            : 'bg-slate-700 text-slate-100 hover:bg-slate-600'
        }`}
      >
        {playing ? <Pause className="h-4 w-4" /> : <Play className="h-4 w-4 ml-0.5" />}
      </button>

      <div className="flex-1 flex flex-col gap-1">
        <div className="flex items-center gap-0.5 h-6">
          {WAVEFORM_BARS.map((height, idx) => {
            const barRatio = (idx + 1) / WAVEFORM_BARS.length;
            const active = barRatio <= progress;
            return (
              <span
                key={idx}
                style={{ height: `${height}%` }}
                className={`w-1 rounded-full transition-colors ${
                  active
                    ? isMine
                      ? 'bg-white'
                      : 'bg-emerald-400'
                    : isMine
                    ? 'bg-emerald-200/40'
                    : 'bg-slate-600'
                }`}
              />
            );
          })}
        </div>
        <span className="text-[10px] opacity-80">
          {formatSec(playing ? currentTime : duration)}
        </span>
      </div>

      <button
        type="button"
        onClick={cycleSpeed}
        aria-label="Playback speed"
        className={`rounded-md px-1.5 py-0.5 text-[10px] font-semibold ${
          isMine
            ? 'bg-emerald-700/70 text-emerald-100 hover:bg-emerald-700'
            : 'bg-slate-900 text-slate-300 hover:bg-slate-700'
        }`}
      >
        {SPEEDS[speedIndex]}x
      </button>
    </div>
  );
}
