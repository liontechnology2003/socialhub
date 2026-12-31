export interface AvatarTone {
  bg: string;
  fg: string;
}

const AVATAR_TONES: ReadonlyArray<AvatarTone> = [
  { bg: '#eef2ff', fg: '#4338ca' },
  { bg: '#e0f2fe', fg: '#0369a1' },
  { bg: '#ecfdf5', fg: '#047857' },
  { bg: '#fef3c7', fg: '#b45309' },
  { bg: '#fae8ff', fg: '#a21caf' },
  { bg: '#ffe4e6', fg: '#be123c' },
];

/** Extracts up to two uppercase initials from a display name or username. */
export function getInitials(name: string | null | undefined): string {
  if (!name) {
    return '?';
  }
  const parts = name.trim().split(/\s+/).filter(Boolean);
  const letters = parts
    .slice(0, 2)
    .map((part) => part.charAt(0).toUpperCase())
    .join('');
  return letters || '?';
}

/** Deterministically maps a string seed (such as a user ID) to a soft avatar palette. */
export function getAvatarTone(seed: string | null | undefined): AvatarTone {
  if (!seed) {
    return AVATAR_TONES[0];
  }
  let hash = 0;
  for (let i = 0; i < seed.length; i++) {
    hash = (hash * 31 + seed.charCodeAt(i)) | 0;
  }
  return AVATAR_TONES[Math.abs(hash) % AVATAR_TONES.length];
}

/** Formats a timestamp as a relative time string (e.g., "2m", "3h", "Jan 15"). */
export function formatRelativeTime(iso: string): string {
  const date = new Date(iso);
  const now = new Date();
  const diffMs = now.getTime() - date.getTime();
  const diffMins = Math.floor(diffMs / 60000);
  const diffHours = Math.floor(diffMs / 3600000);
  const diffDays = Math.floor(diffMs / 86400000);

  if (diffMins < 1) return 'now';
  if (diffMins < 60) return `${diffMins}m`;
  if (diffHours < 24) return `${diffHours}h`;
  if (diffDays < 7) return `${diffDays}d`;
  return date.toLocaleDateString(undefined, { month: 'short', day: 'numeric' });
}

import type { IconName } from './icon';

/** Maps a notification type to an icon name for the UI. */
export function getNotificationIcon(type: string): IconName {
  switch (type) {
    case 'FRIEND_REQUEST':
      return 'user-plus';
    case 'FOLLOW':
      return 'user-check';
    case 'LIKE':
      return 'heart';
    case 'COMMENT':
      return 'comment';
    case 'MENTION':
      return 'bell';
    case 'STORY':
      return 'image';
    case 'MESSAGE':
      return 'message';
    case 'WELCOME':
      return 'sparkles';
    case 'SYSTEM':
    default:
      return 'bell';
  }
}
