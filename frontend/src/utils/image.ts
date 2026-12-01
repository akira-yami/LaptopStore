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

export const assistantAvatarUrl = resolveImageUrl('/images/icons/assistant-avatar.svg');
