import { ToastProvider } from '@/components/ui';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, expect, it, vi } from 'vitest';
import { LoginPage } from './LoginPage';
import { RegisterPage } from './RegisterPage';

const { login, register } = vi.hoisted(() => ({ login: vi.fn(), register: vi.fn() }));

vi.mock('@/app/providers/AuthProvider', () => ({
  useAuth: () => ({ login, register, user: null, isLoading: false }),
}));

beforeEach(() => {
  vi.clearAllMocks();
});

it('đăng ký bằng tên đăng nhập mà không cần email', async () => {
  const user = userEvent.setup();
  render(<MemoryRouter initialEntries={['/register']}><ToastProvider><RegisterPage /></ToastProvider></MemoryRouter>);

  await user.type(screen.getByLabelText('Họ và tên *'), 'Nguyễn Văn An');
  await user.type(screen.getByLabelText('Tên đăng nhập *'), 'NguyenVanAn');
  await user.type(screen.getByLabelText('Mật khẩu *', { exact: true }), 'sample-password');
  await user.type(screen.getByLabelText('Xác nhận mật khẩu *'), 'sample-password');
  await user.click(screen.getByRole('button', { name: 'Đăng ký' }));

  expect(register).toHaveBeenCalledWith({
    fullName: 'Nguyễn Văn An',
    username: 'NguyenVanAn',
    phone: undefined,
    password: 'sample-password',
  });
});

it('gửi tên đăng nhập và mật khẩu khi đăng nhập', async () => {
  login.mockResolvedValue({ roles: ['ROLE_USER'] });
  const user = userEvent.setup();
  render(<MemoryRouter initialEntries={['/login']}><ToastProvider><LoginPage /></ToastProvider></MemoryRouter>);

  await user.type(screen.getByLabelText('Tên đăng nhập'), 'NguyenVanAn');
  await user.type(screen.getByPlaceholderText('••••••••'), 'sample-password');
  await user.click(screen.getByRole('button', { name: 'Đăng nhập' }));

  expect(login).toHaveBeenCalledWith({ username: 'NguyenVanAn', password: 'sample-password' });
});
