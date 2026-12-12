import { resolveApiAssetUrl } from '../api/httpClient';
import { getInitials } from '../utils/formatters';

interface AvatarProps {
  name?: string | null;
  avatarUrl?: string | null;
  size?: 'sm' | 'md' | 'lg';
}

const SIZE_CLASSES: Record<'sm' | 'md' | 'lg', string> = {
  sm: 'h-9 w-9 text-xs',
  md: 'h-11 w-11 text-sm',
  lg: 'h-16 w-16 text-lg',
};

export function Avatar({ name, avatarUrl, size = 'md' }: AvatarProps) {
  const sizeClass = SIZE_CLASSES[size];

  if (avatarUrl) {
    return (
      <img
        src={resolveApiAssetUrl(avatarUrl)}
        alt={name ?? 'User avatar'}
        className={`${sizeClass} rounded-full object-cover border border-slate-700 shrink-0`}
      />
    );
  }

  return (
    <div
      className={`${sizeClass} rounded-full bg-emerald-600/20 border border-emerald-500/40 text-emerald-300 font-semibold flex items-center justify-center shrink-0`}
      aria-label={name ?? 'User avatar'}
    >
      {getInitials(name)}
    </div>
  );
}
