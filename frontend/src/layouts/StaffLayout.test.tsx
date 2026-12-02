import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { StaffLayout } from './StaffLayout';

vi.mock('./useWorkspaceControls', () => ({
  useWorkspaceControls: () => ({
    accountName: 'Nhân viên A',
    initials: 'NA',
    scrolled: false,
    sidebarOpen: false,
    setSidebarOpen: vi.fn(),
    signOut: vi.fn(),
  }),
}));

vi.mock('@/components/ui/ThemeToggle', () => ({
  ThemeToggle: () => <button type="button">Theme</button>,
}));

describe('StaffLayout', () => {
  it('không hiển thị các mục quản trị Catalog (Sản phẩm, Thương hiệu, Danh mục) trên sidebar nhân viên', () => {
    render(
      <MemoryRouter initialEntries={['/staff/dashboard']}>
        <StaffLayout />
      </MemoryRouter>
    );

    expect(screen.getByRole('link', { name: /Ca làm việc/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Xử lý đơn hàng/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Kho hàng/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Nhận hàng/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Nhà cung cấp/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Duyệt đánh giá/i })).toBeInTheDocument();

    expect(screen.queryByRole('link', { name: /^Sản phẩm$/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /^Thương hiệu$/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /^Danh mục$/i })).not.toBeInTheDocument();
  });
});
