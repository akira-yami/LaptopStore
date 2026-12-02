export interface UserSession {
  userId: number;
  username: string;
  email?: string | null;
  fullName?: string;
  roles: string[];
}

export interface AuthResponse {
  accessToken: string;
  userId: number;
  username: string;
  email?: string | null;
  fullName?: string;
  roles: string[];
}

export interface LoginRequest {
  username: string;
  password: string;
}

export interface RegisterRequest {
  username: string;
  password: string;
  fullName: string;
  phone?: string;
}

export interface RefreshTokenResponse {
  accessToken: string;
  googleLogin: boolean;
}
