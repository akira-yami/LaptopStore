import { ToastProvider } from '@/components/ui';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { adminUserApi } from '../../api/userApi';
import { UserProfile } from '../../types';
import { AdminUserListPage } from './AdminUserListPage';

vi.mock('@/app/providers/AuthProvider', () => ({
  useAuth: () => ({
    user: {
      id: 99,
      username: 'admin1',
      email: 'admin1@laptopstore.vn',
      fullName: 'Admin Một',
      status: 'ACTIVE',
      roles: ['ROLE_ADMIN'],
      createdAt: '2026-10-01T00:00:00Z',
    },
  }),
}));

vi.mock('../../api/userApi', () => ({
  adminUserApi: {
    getAllUsers: vi.fn(),
    updateUserStatus: vi.fn(),
    updateUserRoles: vi.fn(),
  },
}));

const usersFixture: UserProfile[] = [
  {
    id: 99,
    username: 'admin1',
    email: 'admin1@laptopstore.vn',
    fullName: 'Admin Một',
    status: 'ACTIVE',
    roles: ['ROLE_ADMIN'],
    createdAt: '2026-10-01T00:00:00Z',
  },
  {
    id: 100,
    username: 'admin2',
    email: 'admin2@laptopstore.vn',
    fullName: 'Admin Hai',
    status: 'ACTIVE',
    roles: ['ROLE_ADMIN'],
    createdAt: '2026-10-02T00:00:00Z',
  },
  {
    id: 50,
    username: 'staff',
    email: 'staff@laptopstore.vn',
    fullName: 'Nhân Viên Kho',
    status: 'ACTIVE',
    roles: ['ROLE_STAFF'],
    createdAt: '2026-10-03T00:00:00Z',
  },
  {
    id: 42,
    username: 'customer',
    email: null,
    fullName: 'Khách Hàng A',
    status: 'LOCKED',
    roles: ['ROLE_USER'],
    createdAt: '2026-10-04T00:00:00Z',
  },
];

const renderPage = () => render(
  <MemoryRouter>
    <ToastProvider>
      <AdminUserListPage />
    </ToastProvider>
  </MemoryRouter>,
);

describe('AdminUserListPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(adminUserApi.getAllUsers).mockResolvedValue({
      content: usersFixture,
      totalElements: usersFixture.length,
      totalPages: 1,
      number: 0,
      size: 20,
    });
  });

  it('vô hiệu hóa nút Phân quyền và Khóa đối với chính mình và Admin ngang cấp, chỉ cho phép thao tác với cấp dưới', async () => {
    renderPage();

    const selfRow = (await screen.findByText('admin1@laptopstore.vn')).closest('tr')!;
    expect(within(selfRow).getByRole('button', { name: 'Phân quyền' })).toBeDisabled();
    expect(within(selfRow).getByRole('button', { name: 'Khóa' })).toBeDisabled();

    const peerAdminRow = screen.getByText('admin2@laptopstore.vn').closest('tr')!;
    expect(within(peerAdminRow).getByRole('button', { name: 'Phân quyền' })).toBeDisabled();
    expect(within(peerAdminRow).getByRole('button', { name: 'Khóa' })).toBeDisabled();

    const staffRow = screen.getByText('staff@laptopstore.vn').closest('tr')!;
    expect(within(staffRow).getByRole('button', { name: 'Phân quyền' })).toBeEnabled();
    expect(within(staffRow).getByRole('button', { name: 'Khóa' })).toBeEnabled();

    const userRow = screen.getByText('customer').closest('tr')!;
    expect(within(userRow).getByRole('button', { name: 'Phân quyền' })).toBeEnabled();
    expect(within(userRow).getByRole('button', { name: 'Mở khóa' })).toBeEnabled();

    expect(adminUserApi.getAllUsers).toHaveBeenCalledWith({
      page: 0,
      size: 20,
    });
  });

  it('không cho phép chọn ROLE_ADMIN trong modal phân quyền của Admin', async () => {
    renderPage();

    const staffRow = (await screen.findByText('staff@laptopstore.vn')).closest('tr')!;
    fireEvent.click(within(staffRow).getByRole('button', { name: 'Phân quyền' }));

    const dialog = await screen.findByRole('dialog', { name: 'Phân quyền cho staff' });
    expect(within(dialog).getByLabelText(/Khách hàng \(ROLE_USER\)/i)).toBeInTheDocument();
    expect(within(dialog).getByLabelText(/Nhân viên \(ROLE_STAFF\)/i)).toBeInTheDocument();
    expect(within(dialog).queryByLabelText(/ROLE_ADMIN/i)).not.toBeInTheDocument();
  });

  it('hỗ trợ phân trang phía server và đặt lại về trang 0 khi thay đổi từ khóa tìm kiếm', async () => {
    vi.mocked(adminUserApi.getAllUsers).mockResolvedValue({
      content: usersFixture,
      totalElements: 25,
      totalPages: 2,
      number: 0,
      size: 20,
    });

    renderPage();

    await screen.findByText('staff@laptopstore.vn');
    expect(screen.getByText(/25/)).toBeInTheDocument();

    const page2Btn = screen.getByRole('button', { name: '2' });
    fireEvent.click(page2Btn);

    await waitFor(() => {
      expect(adminUserApi.getAllUsers).toHaveBeenCalledWith({
        page: 1,
        size: 20,
      });
    });

    const searchInput = screen.getByLabelText('Tìm người dùng');
    fireEvent.change(searchInput, { target: { value: 'staff' } });

    await waitFor(() => {
      expect(adminUserApi.getAllUsers).toHaveBeenLastCalledWith({
        page: 0,
        size: 20,
        keyword: 'staff',
      });
    });
  });

  it('gửi bộ lọc trạng thái và vai trò lên server và đặt lại về trang 0', async () => {
    renderPage();

    await screen.findByText('staff@laptopstore.vn');

    fireEvent.click(screen.getByRole('button', { name: 'Đã khóa' }));
    await waitFor(() => {
      expect(adminUserApi.getAllUsers).toHaveBeenLastCalledWith({
        page: 0,
        size: 20,
        status: 'LOCKED',
      });
    });

    fireEvent.click(screen.getByRole('button', { name: 'Tất cả' }));
    fireEvent.change(screen.getByLabelText('Lọc vai trò'), { target: { value: 'ROLE_STAFF' } });
    await waitFor(() => {
      expect(adminUserApi.getAllUsers).toHaveBeenLastCalledWith({
        page: 0,
        size: 20,
        role: 'ROLE_STAFF',
      });
    });
  });
});
