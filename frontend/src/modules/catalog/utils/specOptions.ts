export const RAM_OPTIONS = ['8GB', '16GB', '24GB', '32GB', '48GB', '64GB', '128GB'] as const;

export const STORAGE_OPTIONS = [
  '256GB SSD',
  '512GB SSD',
  '1TB SSD',
  '2TB SSD',
  '4TB SSD',
] as const;

export const REFRESH_RATE_OPTIONS = [
  '60Hz',
  '90Hz',
  '120Hz',
  '144Hz',
  '165Hz',
  '240Hz',
  '300Hz',
  '360Hz',
] as const;

export const OS_OPTIONS = [
  'Windows 11 Home',
  'Windows 11 Pro',
  'Windows 11',
  'macOS',
  'Ubuntu / Linux',
  'ChromeOS',
  'FreeDOS',
] as const;

export const SCREEN_SIZE_PRESETS = ['13.3', '13.6', '14', '14.2', '15.3', '15.6', '16', '16.2', '17.3'] as const;

export const SCREEN_RESOLUTION_PRESETS = [
  '1920 x 1080',
  '1920 x 1200',
  '2560 x 1600 IPS',
  '2560 x 1664',
  '2880 x 1800 OLED',
  '2880 x 1864',
  '3024 x 1964',
  '3200 x 2000 OLED',
  '3456 x 2160 OLED',
  '3456 x 2234',
] as const;

export const COLOR_PRESETS = [
  'Bạc',
  'Đen',
  'Xám',
  'Xám không gian',
  'Midnight',
  'Starlight',
  'Xanh dương',
  'Trắng',
] as const;

/** Giữ lại phần số thập phân sạch (chuyển ',' thành '.', loại bỏ ký tự thừa và đơn vị gõ tay). */
export const sanitizeDecimalInput = (raw: string): string => {
  const normalized = raw.replace(/,/g, '.').replace(/[^0-9.]/g, '');
  const dotIdx = normalized.indexOf('.');
  if (dotIdx === -1) return normalized;
  return normalized.slice(0, dotIdx + 1) + normalized.slice(dotIdx + 1).replace(/\./g, '');
};

/** Tách số thuần khi nạp dữ liệu cũ từ DB (VD: "14.2 inch" -> "14.2", "72.4Wh" -> "72.4"). */
export const extractNumericText = (stored?: string | null): string => {
  if (!stored) return '';
  return sanitizeDecimalInput(stored);
};

/** Chuẩn hóa giá trị kèm đơn vị chuẩn khi gửi xuống backend. */
export const formatSpecWithUnit = (raw: string, unit: 'inch' | 'Wh' | 'kg'): string | null => {
  const clean = sanitizeDecimalInput(raw).replace(/\.+$/, '');
  if (!clean) return null;
  return unit === 'inch' ? `${clean} inch` : `${clean}${unit}`;
};

/** Làm sạch các giá trị tần số quét cũ bị gõ nhầm (VD: "120Hzf" hoặc "120 Hz" -> "120Hz"). */
export const normalizeRefreshRate = (raw?: string | null): string => {
  if (!raw) return '';
  const digits = raw.replace(/\D/g, '');
  if (!digits) return '';
  return `${digits}Hz`;
};

/** Bảo toàn giá trị đang có từ DB nếu nằm ngoài danh sách enum chuẩn để không bị mất lựa chọn khi mở form sửa. */
export const withCurrentOption = (options: readonly string[], current?: string | null): string[] => {
  const trimmed = current?.trim() ?? '';
  if (trimmed && !options.includes(trimmed)) {
    return [trimmed, ...options];
  }
  return [...options];
};
