import { useEffect, useState } from 'react';
import { BarChart3, X } from 'lucide-react';
import { phase5Api } from '../api/phase5Api';
import { AdminAnalytics } from '../types';

interface AdminDashboardModalProps {
  open: boolean;
  onClose: () => void;
}

export function AdminDashboardModal({ open, onClose }: AdminDashboardModalProps) {
  const [data, setData] = useState<AdminAnalytics | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!open) return;
    setError(null);
    phase5Api
      .getAdminAnalytics()
      .then(setData)
      .catch((err: unknown) =>
        setError(
          (err as { response?: { data?: { message?: string } } })?.response?.data?.message ??
            'Admin privileges (ROLE_ADMIN) required'
        )
      );
  }, [open]);

  if (!open) return null;

  const maxDaily = Math.max(1, ...(data?.messagesPerDay.map((d) => d.count) ?? [1]));

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/80 p-4 backdrop-blur-sm">
      <div className="max-h-[90vh] w-full max-w-3xl overflow-y-auto rounded-2xl border border-slate-800 bg-slate-900 p-6 shadow-2xl">
        <div className="flex items-center justify-between mb-5">
          <div className="flex items-center gap-2">
            <BarChart3 className="h-5 w-5 text-emerald-400" />
            <h2 className="text-lg font-semibold text-slate-100">Admin Analytics Dashboard</h2>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-800"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        {error && (
          <p className="rounded-xl border border-red-500/30 bg-red-500/10 px-4 py-3 text-sm text-red-300">
            {error}
          </p>
        )}

        {data && (
          <div className="space-y-6">
            <div className="grid grid-cols-2 sm:grid-cols-5 gap-3">
              {[
                { label: 'Users', value: data.totalUsers },
                { label: 'DAU (24h)', value: data.dailyActiveUsers },
                { label: 'Messages', value: data.totalMessages },
                { label: 'Call Mins', value: data.totalCallMinutes },
                { label: 'Meetings', value: data.totalMeetings },
              ].map((kpi) => (
                <div
                  key={kpi.label}
                  className="rounded-xl border border-slate-800 bg-slate-950/70 p-3 text-center"
                >
                  <p className="text-[11px] uppercase tracking-wider text-slate-400">{kpi.label}</p>
                  <p className="mt-1 text-xl font-bold text-emerald-400">{kpi.value}</p>
                </div>
              ))}
            </div>

            <div className="rounded-xl border border-slate-800 bg-slate-950/70 p-4">
              <p className="text-xs font-semibold uppercase tracking-wider text-slate-400 mb-3">
                Messages Per Day (Last 14 Days)
              </p>
              {data.messagesPerDay.length === 0 ? (
                <p className="text-xs text-slate-500">No message volume recorded yet.</p>
              ) : (
                <div className="flex items-end gap-2 h-36 pt-4">
                  {data.messagesPerDay.map((d) => {
                    const heightPct = Math.max(8, Math.round((d.count * 100) / maxDaily));
                    return (
                      <div key={d.date} className="flex-1 flex flex-col items-center gap-1">
                        <span className="text-[10px] text-slate-400">{d.count}</span>
                        <div
                          style={{ height: `${heightPct}%` }}
                          className="w-full rounded-t bg-emerald-500/80"
                        />
                        <span className="text-[9px] text-slate-500">{d.date.slice(5)}</span>
                      </div>
                    );
                  })}
                </div>
              )}
            </div>

            <div className="rounded-xl border border-slate-800 bg-slate-950/70 p-4">
              <p className="text-xs font-semibold uppercase tracking-wider text-slate-400 mb-3">
                Top Active Groups
              </p>
              {data.topGroups.length === 0 ? (
                <p className="text-xs text-slate-500">No group activity yet.</p>
              ) : (
                <div className="space-y-2">
                  {data.topGroups.map((g) => (
                    <div
                      key={g.chatId}
                      className="flex items-center justify-between rounded-lg bg-slate-900 px-3 py-2 text-xs"
                    >
                      <span className="font-medium text-slate-100">{g.name}</span>
                      <span className="text-emerald-300 font-semibold">
                        {g.messageCount} messages
                      </span>
                    </div>
                  ))}
                </div>
              )}
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
