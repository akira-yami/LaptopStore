import { ToastProvider } from '@/components/ui';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import React from 'react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { categoryApi } from '../../api/categoryApi';
import AdminCategoryPage from './AdminCategoryPage';

const pageOf = <T,>(content: T[]) => ({ content, number: 0, size: 20, totalElements: content.length, totalPages: Number(content.length > 0) });

vi.mock('../../api/categoryApi', () => ({
  categoryApi: {
    getAllCategories: vi.fn(),
    getAdminCategories: vi.fn(),
    createCategory: vi.fn(),
    updateCategory: vi.fn(),
    deleteCategory: vi.fn(),
    updateCategoryStatus: vi.fn(),
  },
}));

describe('AdminCategoryPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('tải toàn bộ danh mục quản trị (gồm cả tạm ẩn) và hiển thị nút Kích hoạt lại cho danh mục tạm ẩn', async () => {
    vi.mocked(categoryApi.getAdminCategories).mockResolvedValue(pageOf([
      { id: 1, name: 'Gaming', description: 'Laptop chơi game', active: true },
      { id: 2, name: 'Workstation', description: 'Máy trạm đồ họa', active: false },
    ]));

    render(
      <ToastProvider>
        <MemoryRouter>
          <AdminCategoryPage />
        </MemoryRouter>
      </ToastProvider>
    );

    await waitFor(() => {
      expect(screen.getByText('Gaming')).toBeInTheDocument();
      expect(screen.getByText('Workstation')).toBeInTheDocument();
      expect(screen.getByText('Đang hiển thị')).toBeInTheDocument();
      expect(within(screen.getByText('Workstation').closest('tr')!).getByText('Tạm ẩn')).toBeInTheDocument();
    });

    expect(categoryApi.getAdminCategories).toHaveBeenCalledTimes(1);
    expect(categoryApi.getAllCategories).not.toHaveBeenCalled();
    expect(screen.getAllByRole('button', { name: /Tạm ẩn danh mục/i })).toHaveLength(1);
    expect(screen.getByRole('button', { name: /Kích hoạt lại/i })).toBeInTheDocument();
  });

  it('kích hoạt lại danh mục đang tạm ẩn qua updateCategoryStatus', async () => {
    vi.mocked(categoryApi.getAdminCategories).mockResolvedValue(pageOf([
      { id: 2, name: 'Workstation', description: 'Máy trạm đồ họa', active: false },
    ]));
    vi.mocked(categoryApi.updateCategoryStatus).mockResolvedValue('Kích hoạt danh mục thành công!');

    render(
      <ToastProvider>
        <MemoryRouter>
          <AdminCategoryPage />
        </MemoryRouter>
      </ToastProvider>
    );

    await waitFor(() => {
      expect(screen.getByText('Workstation')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Kích hoạt lại/i }));

    await waitFor(() => {
      expect(categoryApi.updateCategoryStatus).toHaveBeenCalledWith(2, true);
    });
  });

  it('chuyển trang ở API và xác nhận tạm ẩn bằng wording có thể kích hoạt lại', async () => {
    const gaming = { id: 1, name: 'Gaming', active: true };
    const workstation = { id: 21, name: 'Workstation', active: true };
    vi.mocked(categoryApi.getAdminCategories).mockImplementation(async (page) => ({
      ...pageOf(page === 0 ? [gaming] : [workstation]), number: page, totalElements: 21, totalPages: 2,
    }));
    vi.mocked(categoryApi.deleteCategory).mockResolvedValue('Tạm ẩn danh mục thành công!');
    render(<ToastProvider><MemoryRouter><AdminCategoryPage /></MemoryRouter></ToastProvider>);

    fireEvent.click(await screen.findByRole('button', { name: 'Trang sau' }));
    fireEvent.click(await screen.findByRole('button', { name: 'Tạm ẩn danh mục Workstation' }));
    expect(categoryApi.getAdminCategories).toHaveBeenLastCalledWith(1, 20, expect.any(AbortSignal));
    const dialog = screen.getByRole('dialog', { name: /Tạm ẩn danh mục/ });
    expect(within(dialog).getByText(/có thể kích hoạt lại/i)).toBeInTheDocument();
    fireEvent.click(within(dialog).getByRole('button', { name: 'Tạm ẩn' }));
    await waitFor(() => expect(categoryApi.deleteCategory).toHaveBeenCalledWith(21));
  });
});
