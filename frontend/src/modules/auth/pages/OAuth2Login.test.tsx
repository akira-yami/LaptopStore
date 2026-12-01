import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { LoginPage } from './LoginPage';
import { OAuth2SuccessPage } from './OAuth2SuccessPage';
import { authApi } from '../api/authApi';

const mockUseAuth = vi.fn();
const mockToast = vi.fn();

vi.mock('@/app/providers/AuthProvider', () => ({
  useAuth: () => mockUseAuth(),
}));

vi.mock('@/components/ui', async () => {
  const actual = await vi.importActual<typeof import('@/components/ui')>('@/components/ui');
  return {
    ...actual,
    useToast: () => mockToast,
  };
});

describe('Google OAuth2.0 frontend flow', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    sessionStorage.clear();
  });

  it('hiển thị nút Đăng nhập bằng Google trên LoginPage và gọi startGoogleLogin khi bấm', async () => {
    mockUseAuth.mockReturnValue({
      user: null,
      isAuthenticated: false,
      isLoading: false,
      login: vi.fn(),
    });
    const startSpy = vi.spyOn(authApi, 'startGoogleLogin').mockImplementation(() => {});

    render(
      <MemoryRouter initialEntries={['/login']}>
        <LoginPage />
      </MemoryRouter>,
    );

    const googleBtn = screen.getByRole('button', { name: /Đăng nhập bằng Google/i });
    expect(googleBtn).toBeInTheDocument();

    await userEvent.click(googleBtn);
    expect(startSpy).toHaveBeenCalledTimes(1);
    startSpy.mockRestore();
  });

  it('hiển thị thông báo lỗi khi quay lại LoginPage với oauth2Error=true', () => {
    mockUseAuth.mockReturnValue({
      user: null,
      isAuthenticated: false,
      isLoading: false,
      login: vi.fn(),
    });

    render(
      <MemoryRouter initialEntries={['/login?oauth2Error=true&reason=session_not_established']}>
        <LoginPage />
      </MemoryRouter>,
    );

    expect(screen.getByText(/không thể tạo phiên đăng nhập/i)).toBeInTheDocument();
  });

  it('OAuth2SuccessPage điều hướng về trang đã lưu sau khi xác thực thành công', async () => {
    mockUseAuth.mockReturnValue({
      user: { id: 1, email: 'alice@example.com', fullName: 'Alice', roles: ['ROLE_USER'] },
      isAuthenticated: true,
      isLoading: false,
    });
    sessionStorage.setItem('laptopstore.oauth2.returnTo', '/orders');

    render(
      <MemoryRouter initialEntries={['/auth/oauth2/success']}>
        <Routes>
          <Route path="/auth/oauth2/success" element={<OAuth2SuccessPage />} />
          <Route path="/orders" element={<div>Trang đơn hàng</div>} />
        </Routes>
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(screen.getByText('Trang đơn hàng')).toBeInTheDocument();
    });
    expect(mockToast).toHaveBeenCalledWith(expect.stringContaining('Google'));
  });

  it('OAuth2SuccessPage chuyển về /login kèm oauth2Error khi phiên chưa được thiết lập', async () => {
    mockUseAuth.mockReturnValue({
      user: null,
      isAuthenticated: false,
      isLoading: false,
    });

    render(
      <MemoryRouter initialEntries={['/auth/oauth2/success']}>
        <Routes>
          <Route path="/auth/oauth2/success" element={<OAuth2SuccessPage />} />
          <Route path="/login" element={<div>Trang đăng nhập</div>} />
        </Routes>
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(screen.getByText('Trang đăng nhập')).toBeInTheDocument();
    });
  });
});
