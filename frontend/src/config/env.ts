const supportPhone = '0352060306';

export const env = {
  apiBaseUrl: import.meta.env.VITE_API_BASE_URL || '/api/v1',
  appName: 'LaptopStore',
  supportPhone,
  zaloSupportUrl: import.meta.env.VITE_ZALO_SUPPORT_URL || `https://zalo.me/${supportPhone}`,
  telegramSupportUrl: import.meta.env.VITE_TELEGRAM_SUPPORT_URL || 'https://t.me/phananhkhang',
};
