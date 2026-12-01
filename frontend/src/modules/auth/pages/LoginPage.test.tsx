import { ToastProvider } from '@/components/ui';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { LoginPage } from './LoginPage';

const { login } = vi.hoisted(() => ({ login: vi.fn() }));

vi.mock('@/app/providers/AuthProvider', () => ({
  useAuth: () => ({ login, user: null, isLoading: false }),
}));

const renderLogin = () =>
  render(
    <MemoryRouter initialEntries={['/login']}>
      <ToastProvider>
        <LoginPage />
      </ToastProvider>
    </MemoryRouter>,
  );

describe('LoginPage redesigned UI', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('hiển thị đầy đủ phần giới thiệu thương hiệu, biểu mẫu và liên kết điều hướng', () => {
    renderLogin();

    expect(screen.getByRole('heading', { name: 'Chào mừng trở lại' })).toBeInTheDocument();
    expect(screen.getByLabelText('Tên đăng nhập')).toBeInTheDocument();
    expect(screen.getByLabelText('Mật khẩu')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Đăng nhập' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Đăng nhập bằng Google/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Đăng ký' })).toHaveAttribute('href', '/register');
    expect(screen.getByRole('link', { name: /Quay về cửa hàng/i })).toHaveAttribute('href', '/');
  });

  it('cho phép bật/tắt hiển thị mật khẩu bằng nút biểu tượng', async () => {
    const user = userEvent.setup();
    renderLogin();

    const passwordInput = screen.getByPlaceholderText('••••••••') as HTMLInputElement;
    expect(passwordInput.type).toBe('password');

    const toggleBtn = screen.getByRole('button', { name: 'Hiện mật khẩu' });
    await user.click(toggleBtn);
    expect(passwordInput.type).toBe('text');
    expect(screen.getByRole('button', { name: 'Ẩn mật khẩu' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Ẩn mật khẩu' }));
    expect(passwordInput.type).toBe('password');
  });

  it('hiển thị thông báo lỗi khi gửi biểu mẫu thiếu thông tin', async () => {
    const user = userEvent.setup();
    renderLogin();

    await user.click(screen.getByRole('button', { name: 'Đăng nhập' }));
    expect(screen.getByRole('alert')).toHaveTextContent('Vui lòng nhập đầy đủ tên đăng nhập và mật khẩu.');
    expect(login).not.toHaveBeenCalled();
  });
});
