import { env } from '@/config/env';

/** Ghép URL CDN cho ảnh giao diện và đường dẫn ảnh trong catalog. */
const ASSET_BASE_URL = (import.meta.env.VITE_ASSET_BASE_URL ?? '').replace(/\/+$/, '');

export const resolveImageUrl = (path?: string | null): string => {
  if (!path) return '';

  // Đã là URL tuyệt đối (http/https) hoặc data URI thì giữ nguyên.
  if (/^(https?:)?\/\//i.test(path) || path.startsWith('data:')) {
    return path;
  }

  const normalizedPath = path.startsWith('/') ? path : `/${path}`;
  return `${ASSET_BASE_URL}${normalizedPath}`;
};

/** Ghép URL ảnh avatar phục vụ trực tiếp từ backend API. */
export const resolveAvatarUrl = (path?: string | null): string => {
  if (!path) return '';
  if (/^(https?:)?\/\//i.test(path) || path.startsWith('data:') || path.startsWith('blob:')) {
    return path;
  }
  const normalizedPath = path.startsWith('/') ? path : `/${path}`;
  const apiOrigin = env.apiBaseUrl.replace(/\/api\/v1\/?$/, '').replace(/\/+$/, '');
  return `${apiOrigin}${normalizedPath}`;
};

export const assistantAvatarUrl = resolveImageUrl('/images/icons/assistant-avatar.svg');
