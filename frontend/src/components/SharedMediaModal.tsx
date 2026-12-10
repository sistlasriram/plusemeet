import { useEffect, useState } from 'react';
import { ExternalLink, FileText, Image as ImageIcon, Link2, X } from 'lucide-react';
import { chatApi } from '../api/chatApi';
import { resolveApiAssetUrl } from '../api/httpClient';
import { Attachment, MediaGalleryTab, Message } from '../types';
import { formatChatTimestamp } from '../utils/formatters';

interface SharedMediaModalProps {
  open: boolean;
  chatId: string;
  onClose: () => void;
  onPreviewAttachment: (att: Attachment) => void;
}

export function SharedMediaModal({
  open,
  chatId,
  onClose,
  onPreviewAttachment,
}: SharedMediaModalProps) {
  const [tab, setTab] = useState<MediaGalleryTab>('IMAGES');
  const [items, setItems] = useState<Message[]>([]);
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    if (!open) return;
    setLoading(true);
    chatApi
      .getSharedMedia(chatId, tab)
      .then(setItems)
      .catch(() => setItems([]))
      .finally(() => setLoading(false));
  }, [open, chatId, tab]);

  if (!open) return null;

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/75 p-4 backdrop-blur-sm">
      <div className="flex max-h-[85vh] w-full max-w-2xl flex-col rounded-2xl border border-slate-800 bg-slate-900 p-5 shadow-2xl">
        <div className="flex items-center justify-between mb-4">
          <h2 className="text-lg font-semibold text-slate-100">Shared Media Gallery</h2>
          <button
            type="button"
            onClick={onClose}
            className="rounded-lg p-1 text-slate-400 hover:bg-slate-800 hover:text-white"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <div className="mb-4 flex gap-2 border-b border-slate-800 pb-3 text-xs font-medium">
          {(
            [
              { id: 'IMAGES', label: 'Images & Video', icon: ImageIcon },
              { id: 'FILES', label: 'Files & Voice', icon: FileText },
              { id: 'LINKS', label: 'Links', icon: Link2 },
            ] as const
          ).map((t) => {
            const Icon = t.icon;
            return (
              <button
                key={t.id}
                type="button"
                onClick={() => setTab(t.id)}
                className={`inline-flex items-center gap-1.5 rounded-xl px-3 py-1.5 transition ${
                  tab === t.id
                    ? 'bg-emerald-600 text-white'
                    : 'bg-slate-950 text-slate-300 hover:bg-slate-800'
                }`}
              >
                <Icon className="h-3.5 w-3.5" />
                {t.label}
              </button>
            );
          })}
        </div>

        <div className="flex-1 overflow-y-auto">
          {loading ? (
            <p className="py-10 text-center text-sm text-slate-400">Loading shared items...</p>
          ) : items.length === 0 ? (
            <p className="py-10 text-center text-sm text-slate-500">
              No shared items in this tab yet.
            </p>
          ) : tab === 'IMAGES' ? (
            <div className="grid grid-cols-2 sm:grid-cols-3 gap-3">
              {items.flatMap((m) =>
                (m.attachments ?? []).map((att, idx) => (
                  <button
                    key={`${m.id}-${idx}`}
                    type="button"
                    onClick={() => onPreviewAttachment(att)}
                    className="group relative aspect-square overflow-hidden rounded-xl border border-slate-800 bg-slate-950"
                  >
                    {att.mimeType.startsWith('image/') ? (
                      <img
                        src={resolveApiAssetUrl(att.url)}
                        alt={att.fileName}
                        className="h-full w-full object-cover group-hover:scale-105 transition"
                      />
                    ) : (
                      <video
                        src={resolveApiAssetUrl(att.url)}
                        className="h-full w-full object-cover"
                      />
                    )}
                  </button>
                ))
              )}
            </div>
          ) : tab === 'FILES' ? (
            <div className="space-y-2">
              {items.flatMap((m) =>
                (m.attachments ?? []).map((att, idx) => (
                  <div
                    key={`${m.id}-${idx}`}
                    className="flex items-center justify-between rounded-xl border border-slate-800 bg-slate-950 px-3 py-2.5 text-xs"
                  >
                    <div className="min-w-0">
                      <p className="font-medium text-slate-100 truncate">{att.fileName}</p>
                      <p className="text-slate-400">
                        {m.senderName} • {Math.max(1, Math.round(att.sizeBytes / 1024))} KB •{' '}
                        {formatChatTimestamp(m.createdAt)}
                      </p>
                    </div>
                    <a
                      href={resolveApiAssetUrl(att.url)}
                      download={att.fileName}
                      className="rounded-lg border border-slate-700 px-2.5 py-1 text-slate-200 hover:bg-slate-800"
                    >
                      Download
                    </a>
                  </div>
                ))
              )}
            </div>
          ) : (
            <div className="space-y-2">
              {items
                .filter((m) => m.linkPreview)
                .map((m) => (
                  <a
                    key={m.id}
                    href={m.linkPreview!.url}
                    target="_blank"
                    rel="noreferrer"
                    className="flex items-center justify-between rounded-xl border border-slate-800 bg-slate-950 px-3 py-2.5 hover:bg-slate-800/70"
                  >
                    <div className="min-w-0">
                      <p className="text-xs font-semibold text-emerald-300 truncate">
                        {m.linkPreview!.title ?? m.linkPreview!.url}
                      </p>
                      <p className="text-[11px] text-slate-400 truncate">{m.linkPreview!.url}</p>
                    </div>
                    <ExternalLink className="h-4 w-4 text-slate-400 shrink-0 ml-2" />
                  </a>
                ))}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
