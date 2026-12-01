import { env } from '@/config/env';
import { apiClient, setAccessToken } from '@/services/api/apiClient';
import { AuthResponse, LoginRequest, RefreshTokenResponse, RegisterRequest } from '../types';

const OAUTH2_RETURN_TO_KEY = 'laptopstore.oauth2.returnTo';

function normalizeReturnTo(returnTo?: string): string | null {
  if (!returnTo || !returnTo.startsWith('/') || returnTo.startsWith('//')) {
    return null;
  }
  return returnTo;
}

function googleAuthorizationUrl(): string {
  const apiUrl = new URL(env.apiBaseUrl, window.location.origin);
  return new URL('/oauth2/authorization/google', apiUrl.origin).toString();
}

export const authApi = {
  startGoogleLogin: (returnTo?: string): void => {
    try {
      const normalized = normalizeReturnTo(returnTo);
      if (normalized) {
        sessionStorage.setItem(OAUTH2_RETURN_TO_KEY, normalized);
      } else {
        sessionStorage.removeItem(OAUTH2_RETURN_TO_KEY);
      }
    } catch {
      // Trình duyệt có thể chặn sessionStorage; OAuth2 vẫn hoạt động và về trang mặc định.
    }
    window.location.assign(googleAuthorizationUrl());
  },

  consumeOAuth2ReturnTo: (): string | null => {
    try {
      const raw = sessionStorage.getItem(OAUTH2_RETURN_TO_KEY) || undefined;
      sessionStorage.removeItem(OAUTH2_RETURN_TO_KEY);
      return normalizeReturnTo(raw);
    } catch {
      return null;
    }
  },

  clearOAuth2ReturnTo: (): void => {
    try {
      sessionStorage.removeItem(OAUTH2_RETURN_TO_KEY);
    } catch {
      // Không chặn luồng khi storage không khả dụng.
    }
  },

  login: async (credentials: LoginRequest): Promise<AuthResponse> => {
    const response = await apiClient.post<AuthResponse>('/auth/login', credentials);
    setAccessToken(response.data.accessToken);
    return response.data;
  },

  register: async (data: RegisterRequest): Promise<AuthResponse> => {
    const response = await apiClient.post<AuthResponse>('/auth/register', data);
    setAccessToken(response.data.accessToken);
    return response.data;
  },

  refresh: async (): Promise<RefreshTokenResponse> => {
    const response = await apiClient.post<RefreshTokenResponse>('/auth/refresh');
    setAccessToken(response.data.accessToken);
    return response.data;
  },

  logout: async (): Promise<void> => {
    try {
      await apiClient.post('/auth/logout');
    } finally {
      setAccessToken(null);
    }
  },
};
