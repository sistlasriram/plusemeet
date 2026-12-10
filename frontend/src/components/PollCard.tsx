import { BarChart2, Check } from 'lucide-react';
import { Poll } from '../types';

interface PollCardProps {
  poll: Poll;
  currentUserId: string;
  onVote: (pollId: string, optionId: string) => void;
}

export function PollCard({ poll, currentUserId, onVote }: PollCardProps) {
  const totalVotes = poll.options.reduce((acc, o) => acc + o.voterIds.length, 0);

  return (
    <div className="min-w-[240px] space-y-2">
      <div className="flex items-center gap-1.5 text-xs font-semibold">
        <BarChart2 className="h-3.5 w-3.5 text-emerald-200" />
        <span>{poll.question}</span>
      </div>
      <div className="space-y-1.5">
        {poll.options.map((opt) => {
          const voted = opt.voterIds.includes(currentUserId);
          const pct = totalVotes > 0 ? Math.round((opt.voterIds.length * 100) / totalVotes) : 0;
          return (
            <button
              key={opt.id}
              type="button"
              onClick={() => onVote(poll.id, opt.id)}
              className={`relative w-full overflow-hidden rounded-lg border px-2.5 py-1.5 text-left text-xs transition ${
                voted
                  ? 'border-emerald-300 bg-slate-950/60 text-white'
                  : 'border-white/15 bg-slate-950/35 text-slate-100 hover:bg-slate-950/55'
              }`}
            >
              <div
                className="absolute inset-y-0 left-0 bg-emerald-400/20 transition-all"
                style={{ width: `${pct}%` }}
              />
              <div className="relative flex items-center justify-between gap-2">
                <span className="flex items-center gap-1.5">
                  {voted && <Check className="h-3 w-3 text-emerald-300" />}
                  {opt.text}
                </span>
                <span className="text-[10px] opacity-80">
                  {opt.voterIds.length} ({pct}%)
                </span>
              </div>
            </button>
          );
        })}
      </div>
      <p className="text-[10px] opacity-75">
        {totalVotes} vote{totalVotes === 1 ? '' : 's'} •{' '}
        {poll.allowMultiple ? 'Multiple choice' : 'Single choice'}
      </p>
    </div>
  );
}
