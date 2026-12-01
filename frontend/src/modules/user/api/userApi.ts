import type { PageResponse } from '@/modules/order/types';
import { apiClient } from '@/services/api/apiClient';
import {
  Address,
  AvailableCoupon,
  ChangePasswordRequest,
  CreateAddressRequest,
  LoyaltyOverview,
  LoyaltyRedeemResponse,
  SendEmailOtpResponse,
  UpdateAddressRequest,
  UpdateProfileRequest,
  UserProfile,
} from '../types';

export const userApi = {
  getProfile: async (): Promise<UserProfile> => {
    const response = await apiClient.get<UserProfile>('/me');
    return response.data;
  },

  updateProfile: async (data: UpdateProfileRequest): Promise<UserProfile> => {
    const response = await apiClient.patch<UserProfile>('/me', data);
    return response.data;
  },

  uploadAvatar: async (file: File): Promise<UserProfile> => {
    const formData = new FormData();
    formData.append('file', file);
    const response = await apiClient.post<UserProfile>('/me/avatar', formData, {
      headers: { 'Content-Type': 'multipart/form-data' },
    });
    return response.data;
  },

  sendEmailOtp: async (email: string): Promise<SendEmailOtpResponse> => {
    const response = await apiClient.post<SendEmailOtpResponse>('/me/email/send-otp', { email });
    return response.data;
  },

  verifyEmailOtp: async (email: string, otp: string): Promise<UserProfile> => {
    const response = await apiClient.post<UserProfile>('/me/email/verify-otp', { email, otp });
    return response.data;
  },

  sendPasswordChangeOtp: async (email: string): Promise<SendEmailOtpResponse> => {
    const response = await apiClient.post<SendEmailOtpResponse>('/me/password/send-otp', { email });
    return response.data;
  },

  changePassword: async (data: ChangePasswordRequest): Promise<{ message: string }> => {
    const response = await apiClient.post<{ message: string }>('/me/password', data);
    return response.data;
  },

  getAddresses: async (): Promise<Address[]> => {
    const response = await apiClient.get<Address[]>('/me/addresses');
    return response.data;
  },

  createAddress: async (data: CreateAddressRequest): Promise<Address> => {
    const response = await apiClient.post<Address>('/me/addresses', data);
    return response.data;
  },

  updateAddress: async (id: number, data: UpdateAddressRequest): Promise<Address> => {
    const response = await apiClient.patch<Address>(`/me/addresses/${id}`, data);
    return response.data;
  },

  deleteAddress: async (id: number): Promise<void> => {
    await apiClient.delete(`/me/addresses/${id}`);
  },

  getLoyaltyOverview: async (): Promise<LoyaltyOverview> => {
    const response = await apiClient.get<LoyaltyOverview>('/me/loyalty');
    return response.data;
  },

  redeemLoyaltyCoupon: async (tierCode: string): Promise<LoyaltyRedeemResponse> => {
    const response = await apiClient.post<LoyaltyRedeemResponse>('/me/loyalty/redeem', { tierCode });
    return response.data;
  },

  getAvailableCoupons: async (): Promise<AvailableCoupon[]> => {
    const response = await apiClient.get<AvailableCoupon[]>('/me/coupons/available');
    return response.data;
  },
};

export const adminUserApi = {
  getAllUsers: async (params?: { page?: number; size?: number; keyword?: string; status?: string; role?: string }): Promise<PageResponse<UserProfile>> => {
    const query: Record<string, string | number> = {};
    if (params?.page !== undefined) query.page = params.page;
    if (params?.size !== undefined) query.size = params.size;
    const trimmedKeyword = params?.keyword?.trim();
    if (trimmedKeyword) query.keyword = trimmedKeyword;
    if (params?.status) query.status = params.status;
    if (params?.role) query.role = params.role;
    const response = await apiClient.get<PageResponse<UserProfile>>('/admin/users', {
      params: Object.keys(query).length ? query : undefined,
    });
    return response.data;
  },

  updateUserStatus: async (id: number, status: string): Promise<UserProfile> => {
    const response = await apiClient.patch<UserProfile>(`/admin/users/${id}/status`, { status });
    return response.data;
  },

  updateUserRoles: async (id: number, roles: string[]): Promise<UserProfile> => {
    const response = await apiClient.patch<UserProfile>(`/admin/users/${id}/roles`, { roles });
    return response.data;
  },
};
