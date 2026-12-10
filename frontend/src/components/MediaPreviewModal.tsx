import { Download, X } from 'lucide-react';
import { resolveApiAssetUrl } from '../api/httpClient';
import { Attachment } from '../types';

interface MediaPreviewModalProps {
  attachment: Attachment | null;
  onClose: () => void;
}

export function MediaPreviewModal({ attachment, onClose }: MediaPreviewModalProps) {
  if (!attachment) return null;

  const isImage = attachment.mimeType.startsWith('image/');
  const isVideo = attachment.mimeType.startsWith('video/');
  const isPdf = attachment.mimeType === 'application/pdf';

  const resolvedUrl = resolveApiAssetUrl(attachment.url);

  return (
    <div className="fixed inset-0 z-50 flex flex-col bg-slate-950/90 p-4 backdrop-blur-sm">
      <div className="flex items-center justify-between border-b border-slate-800 pb-3 mb-4">
        <p className="text-sm font-medium text-slate-100 truncate">{attachment.fileName}</p>
        <div className="flex items-center gap-2">
          <a
            href={resolvedUrl}
            download={attachment.fileName}
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-700 bg-slate-900 px-3 py-1.5 text-xs text-slate-200 hover:bg-slate-800"
          >
            <Download className="h-3.5 w-3.5" /> Download
          </a>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close preview"
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-800 hover:text-white"
          >
            <X className="h-5 w-5" />
          </button>
        </div>
      </div>

      <div className="flex flex-1 items-center justify-center min-h-0">
        {isImage && (
          <img
            src={resolvedUrl}
            alt={attachment.fileName}
            className="max-h-full max-w-full rounded-xl object-contain"
          />
        )}
        {isVideo && (
          <video
            src={resolvedUrl}
            controls
            autoPlay
            className="max-h-full max-w-full rounded-xl"
          />
        )}
        {isPdf && (
          <iframe
            src={resolvedUrl}
            title={attachment.fileName}
            className="h-full w-full max-w-5xl rounded-xl border border-slate-800 bg-white"
          />
        )}
      </div>
    </div>
  );
}
