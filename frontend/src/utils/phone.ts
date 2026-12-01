const ALLOWED_PHONE_CHARS = /^\+?[0-9\s.-]+$/;
const VIETNAM_MOBILE_REGEX = /^(?:0|\+84|84)[35789][0-9]{8}$/;

export const VIETNAM_PHONE_ERROR =
  'Số điện thoại không hợp lệ (dùng 10 số Việt Nam đầu 03, 05, 07, 08, 09 hoặc +84).';

export const isValidVietnamPhone = (raw?: string | null): boolean => {
  if (!raw) return false;
  const trimmed = raw.trim();
  if (!trimmed || trimmed.length > 20 || !ALLOWED_PHONE_CHARS.test(trimmed)) {
    return false;
  }
  const compact = trimmed.replace(/[\s.-]/g, '');
  return VIETNAM_MOBILE_REGEX.test(compact);
};

export const normalizeVietnamPhone = (raw: string): string => {
  const compact = raw.trim().replace(/[\s.-]/g, '');
  if (compact.startsWith('+84')) {
    return `0${compact.slice(3)}`;
  }
  if (compact.startsWith('84') && compact.length === 11) {
    return `0${compact.slice(2)}`;
  }
  return compact;
};
