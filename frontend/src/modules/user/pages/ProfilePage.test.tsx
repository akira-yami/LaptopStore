import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ProfilePage } from './ProfilePage';
import { userApi } from '../api/userApi';
import type { Address, UserProfile } from '../types';

const mockRefreshProfile = vi.fn();
const mockLogout = vi.fn();
const mockToast = vi.fn();
let mockIsGoogleLogin = false;

let mockUser: UserProfile = {
  id: 10,
  username: 'phunv_user',
  email: null,
  fullName: 'Phú Nguyễn',
  phone: '0901234567',
  avatarUrl: null,
  status: 'ACTIVE',
  roles: ['ROLE_USER'],
  createdAt: '2026-01-01T00:00:00Z',
};

vi.mock('@/app/providers/AuthProvider', () => ({
  useAuth: () => ({
    user: mockUser,
    isAuthenticated: true,
    isGoogleLogin: mockIsGoogleLogin,
    isLoading: false,
    logout: mockLogout,
    refreshProfile: mockRefreshProfile,
  }),
}));

vi.mock('@/components/ui', async () => {
  const actual = await vi.importActual<typeof import('@/components/ui')>('@/components/ui');
  return {
    ...actual,
    useToast: () => mockToast,
  };
});

vi.mock('../api/userApi', () => ({
  userApi: {
    getProfile: vi.fn(),
    updateProfile: vi.fn(),
    uploadAvatar: vi.fn(),
    sendEmailOtp: vi.fn(),
    verifyEmailOtp: vi.fn(),
    sendPasswordChangeOtp: vi.fn(),
    changePassword: vi.fn(),
    getAddresses: vi.fn(),
    createAddress: vi.fn(),
    updateAddress: vi.fn(),
    deleteAddress: vi.fn(),
  },
}));

const renderAt = (path: string) =>
  render(
    <MemoryRouter initialEntries={[path]}>
      <ProfilePage />
    </MemoryRouter>
  );

describe('ProfilePage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mockIsGoogleLogin = false;
    mockUser = {
      id: 10,
      username: 'phunv_user',
      email: null,
      fullName: 'Phú Nguyễn',
      phone: '0901234567',
      avatarUrl: null,
      status: 'ACTIVE',
      roles: ['ROLE_USER'],
      createdAt: '2026-01-01T00:00:00Z',
    };
  });

  it('ẩn mục xác thực email và đổi mật khẩu khi đăng nhập bằng Google', () => {
    mockIsGoogleLogin = true;
    mockUser = { ...mockUser, email: 'phunv@gmail.com' };

    renderAt('/profile');

    expect(screen.queryByRole('heading', { name: /liên kết & xác thực email/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: /đổi mật khẩu/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /đổi email/i })).not.toBeInTheDocument();
    expect(screen.queryByLabelText(/mật khẩu hiện tại/i)).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: /lưu hồ sơ/i })).toBeInTheDocument();
  });

  it('cho phép người dùng tải lên ảnh đại diện mới', async () => {
    vi.mocked(userApi.uploadAvatar).mockResolvedValue({
      ...mockUser,
      avatarUrl: '/api/v1/users/10/avatar?v=999',
    });
    mockRefreshProfile.mockResolvedValue(undefined);

    renderAt('/profile');

    const input = screen.getByLabelText(/tải ảnh đại diện/i) as HTMLInputElement;
    const file = new File([new Uint8Array([137, 80, 78, 71])], 'avatar.png', { type: 'image/png' });
    fireEvent.change(input, { target: { files: [file] } });

    await waitFor(() => {
      expect(userApi.uploadAvatar).toHaveBeenCalledWith(file);
    });
    expect(mockRefreshProfile).toHaveBeenCalled();
  });

  it('cho phép người dùng thêm email và xác thực bằng mã OTP gửi qua Gmail', async () => {
    vi.mocked(userApi.sendEmailOtp).mockResolvedValue({
      email: 'phunv@gmail.com',
      expiresInSeconds: 300,
      resendCooldownSeconds: 60,
      message: 'Đã gửi mã xác thực',
    });
    vi.mocked(userApi.verifyEmailOtp).mockResolvedValue({
      ...mockUser,
      email: 'phunv@gmail.com',
    });
    mockRefreshProfile.mockResolvedValue(undefined);

    renderAt('/profile');

    const emailInput = screen.getByLabelText(/địa chỉ gmail/i);
    fireEvent.change(emailInput, { target: { value: 'phunv@gmail.com' } });
    fireEvent.click(screen.getByRole('button', { name: /gửi mã xác thực/i }));

    await waitFor(() => {
      expect(userApi.sendEmailOtp).toHaveBeenCalledWith('phunv@gmail.com');
    });

    const otpInput = await screen.findByLabelText(/mã xác thực 6 chữ số/i);
    fireEvent.change(otpInput, { target: { value: '123456' } });
    fireEvent.click(screen.getByRole('button', { name: /xác nhận email/i }));

    await waitFor(() => {
      expect(userApi.verifyEmailOtp).toHaveBeenCalledWith('phunv@gmail.com', '123456');
    });
    expect(mockRefreshProfile).toHaveBeenCalled();
  });

  it('cho phép người dùng chỉnh sửa địa chỉ trong sổ địa chỉ', async () => {
    const existingAddress: Address = {
      id: 42,
      userId: 10,
      recipientName: 'Nguyễn Văn Cũ',
      phone: '0901112222',
      street: '100 Đường Cũ',
      ward: 'Phường 1',
      district: 'Quận 1',
      city: 'TP. Hồ Chí Minh',
      postalCode: '700000',
      isDefault: false,
      createdAt: '2026-01-02T00:00:00Z',
    };
    vi.mocked(userApi.getAddresses).mockResolvedValue([existingAddress]);
    vi.mocked(userApi.updateAddress).mockResolvedValue({
      ...existingAddress,
      recipientName: 'Nguyễn Văn Mới',
      street: '200 Đường Mới',
      isDefault: true,
    });

    renderAt('/me/addresses');

    const editBtn = await screen.findByRole('button', { name: /chỉnh sửa/i });
    fireEvent.click(editBtn);

    const recipientInput = screen.getByLabelText(/họ tên người nhận/i) as HTMLInputElement;
    expect(recipientInput.value).toBe('Nguyễn Văn Cũ');

    fireEvent.change(recipientInput, { target: { value: 'Nguyễn Văn Mới' } });
    fireEvent.change(screen.getByLabelText(/số nhà, tên đường/i), { target: { value: '200 Đường Mới' } });
    fireEvent.click(screen.getByLabelText(/đặt làm địa chỉ mặc định/i));
    fireEvent.click(screen.getByRole('button', { name: /cập nhật địa chỉ/i }));

    await waitFor(() => {
      expect(userApi.updateAddress).toHaveBeenCalledWith(
        42,
        expect.objectContaining({
          recipientName: 'Nguyễn Văn Mới',
          street: '200 Đường Mới',
          isDefault: true,
        })
      );
    });
    expect(userApi.createAddress).not.toHaveBeenCalled();
  });

  it('bắt buộc nhập lại email xác thực và mã OTP Gmail khi đổi mật khẩu với tài khoản đã xác thực email', async () => {
    mockUser = {
      ...mockUser,
      email: 'phunv@gmail.com',
    };
    vi.mocked(userApi.sendPasswordChangeOtp).mockResolvedValue({
      email: 'phunv@gmail.com',
      expiresInSeconds: 300,
      resendCooldownSeconds: 60,
      message: 'Đã gửi mã xác thực đổi mật khẩu',
    });
    vi.mocked(userApi.changePassword).mockResolvedValue({
      message: 'Đổi mật khẩu thành công.',
    });

    renderAt('/profile');

    fireEvent.change(screen.getByLabelText(/mật khẩu hiện tại/i), { target: { value: 'OldPass123' } });
    fireEvent.change(screen.getByLabelText(/^mật khẩu mới$/i), { target: { value: 'NewPass456' } });
    fireEvent.change(screen.getByLabelText(/xác nhận mật khẩu mới/i), { target: { value: 'NewPass456' } });
    fireEvent.change(screen.getByLabelText(/nhập lại email đã xác thực/i), { target: { value: 'phunv@gmail.com' } });

    fireEvent.click(screen.getByRole('button', { name: /gửi mã đổi mật khẩu/i }));

    await waitFor(() => {
      expect(userApi.sendPasswordChangeOtp).toHaveBeenCalledWith('phunv@gmail.com');
    });

    const otpInput = await screen.findByLabelText(/mã xác thực đổi mật khẩu/i);
    fireEvent.change(otpInput, { target: { value: '654321' } });
    fireEvent.click(screen.getByRole('button', { name: /^đổi mật khẩu$/i }));

    await waitFor(() => {
      expect(userApi.changePassword).toHaveBeenCalledWith({
        currentPassword: 'OldPass123',
        newPassword: 'NewPass456',
        email: 'phunv@gmail.com',
        otp: '654321',
      });
    });
  });

  it('cho phép tài khoản chưa liên kết email đổi mật khẩu bằng mật khẩu hiện tại', async () => {
    vi.mocked(userApi.changePassword).mockResolvedValue({
      message: 'Đổi mật khẩu thành công.',
    });

    renderAt('/profile');

    fireEvent.change(screen.getByLabelText(/mật khẩu hiện tại/i), { target: { value: 'OldPass123' } });
    fireEvent.change(screen.getByLabelText(/^mật khẩu mới$/i), { target: { value: 'NewPass456' } });
    fireEvent.change(screen.getByLabelText(/xác nhận mật khẩu mới/i), { target: { value: 'NewPass456' } });
    fireEvent.click(screen.getByRole('button', { name: /^đổi mật khẩu$/i }));

    await waitFor(() => {
      expect(userApi.changePassword).toHaveBeenCalledWith({
        currentPassword: 'OldPass123',
        newPassword: 'NewPass456',
      });
    });
  });

  it('chặn lưu hồ sơ khi số điện thoại không đúng chuẩn Việt Nam', async () => {
    renderAt('/profile');

    fireEvent.change(screen.getByLabelText(/số điện thoại/i), { target: { value: '0123456789' } });
    fireEvent.click(screen.getByRole('button', { name: /lưu hồ sơ/i }));

    await waitFor(() => {
      expect(mockToast).toHaveBeenCalledWith(expect.stringMatching(/số điện thoại không hợp lệ/i), { tone: 'error' });
    });
    expect(userApi.updateProfile).not.toHaveBeenCalled();
  });
});
