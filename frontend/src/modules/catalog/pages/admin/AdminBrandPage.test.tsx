import { ToastProvider } from '@/components/ui';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import React from 'react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { brandApi } from '../../api/brandApi';
import AdminBrandPage from './AdminBrandPage';

const pageOf = <T,>(content: T[]) => ({ content, number: 0, size: 20, totalElements: content.length, totalPages: Number(content.length > 0) });

vi.mock('../../api/brandApi', () => ({
  brandApi: {
    getAllBrands: vi.fn(),
    createBrand: vi.fn(),
    updateBrand: vi.fn(),
    deleteBrand: vi.fn(),
    updateBrandStatus: vi.fn(),
    uploadBrandLogo: vi.fn(),
  },
}));

describe('AdminBrandPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('hiển thị danh sách thương hiệu và các nút thao tác Thêm/Sửa/Xóa', async () => {
    vi.mocked(brandApi.getAllBrands).mockResolvedValue(pageOf([
      { id: 1, name: 'Apple', description: 'MacBook', active: true },
      { id: 2, name: 'ASUS', description: 'ROG & ZenBook', active: false },
    ]));

    render(
      <ToastProvider>
        <MemoryRouter>
          <AdminBrandPage />
        </MemoryRouter>
      </ToastProvider>
    );

    expect(screen.getByText('Hãng sản xuất')).toBeInTheDocument();

    await waitFor(() => {
      expect(screen.getByText('Apple')).toBeInTheDocument();
      expect(screen.getByText('ASUS')).toBeInTheDocument();
      expect(screen.getByText('Đang kinh doanh')).toBeInTheDocument();
      expect(screen.getByText('Tạm ẩn')).toBeInTheDocument();
    });

    expect(screen.getByRole('button', { name: /Thêm thương hiệu/i })).toBeInTheDocument();
    expect(screen.getAllByRole('button', { name: /Sửa/i })).toHaveLength(2);
    expect(screen.getAllByRole('button', { name: /Xóa/i })).toHaveLength(1);
    expect(screen.getByRole('button', { name: /Kích hoạt lại/i })).toBeInTheDocument();
  });

  it('kích hoạt lại thương hiệu đang tạm ẩn qua updateBrandStatus', async () => {
    vi.mocked(brandApi.getAllBrands).mockResolvedValue(pageOf([
      { id: 2, name: 'ASUS', description: 'ROG & ZenBook', active: false },
    ]));
    vi.mocked(brandApi.updateBrandStatus).mockResolvedValue('Kích hoạt thương hiệu thành công!');

    render(
      <ToastProvider>
        <MemoryRouter>
          <AdminBrandPage />
        </MemoryRouter>
      </ToastProvider>
    );

    await waitFor(() => {
      expect(screen.getByText('ASUS')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Kích hoạt lại/i }));

    await waitFor(() => {
      expect(brandApi.updateBrandStatus).toHaveBeenCalledWith(2, true);
    });
  });

  it('mở modal thêm mới, nhập dữ liệu và submit tạo thương hiệu thành công', async () => {
    vi.mocked(brandApi.getAllBrands).mockResolvedValue(pageOf([]));
    vi.mocked(brandApi.createBrand).mockResolvedValue({ id: 10, name: 'Lenovo', active: true });

    render(
      <ToastProvider>
        <MemoryRouter>
          <AdminBrandPage />
        </MemoryRouter>
      </ToastProvider>
    );

    await waitFor(() => {
      expect(screen.getByText('Chưa có thương hiệu nào.')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Thêm thương hiệu/i }));

    expect(screen.getByRole('heading', { name: 'Thêm thương hiệu' })).toBeInTheDocument();

    const inputName = screen.getByPlaceholderText(/Ví dụ: Apple, ASUS/i);
    fireEvent.change(inputName, { target: { value: 'Lenovo' } });

    const submitBtn = screen.getByRole('button', { name: /^Lưu$/i });
    fireEvent.click(submitBtn);

    await waitFor(() => {
      expect(brandApi.createBrand).toHaveBeenCalledWith({
        name: 'Lenovo',
        description: undefined,
      });
    });
  });

  it('mở modal sửa thương hiệu và submit cập nhật thành công', async () => {
    vi.mocked(brandApi.getAllBrands).mockResolvedValue(pageOf([
      { id: 1, name: 'Apple', description: 'MacBook', active: true },
    ]));
    vi.mocked(brandApi.updateBrand).mockResolvedValue({ id: 1, name: 'Apple Inc', active: true });

    render(
      <ToastProvider>
        <MemoryRouter>
          <AdminBrandPage />
        </MemoryRouter>
      </ToastProvider>
    );

    await waitFor(() => {
      expect(screen.getByText('Apple')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Sửa/i }));

    expect(screen.getByRole('heading', { name: 'Sửa thương hiệu' })).toBeInTheDocument();

    const inputName = screen.getByPlaceholderText(/Ví dụ: Apple, ASUS/i);
    fireEvent.change(inputName, { target: { value: 'Apple Inc' } });

    const submitBtn = screen.getByRole('button', { name: /^Lưu$/i });
    fireEvent.click(submitBtn);

    await waitFor(() => {
      expect(brandApi.updateBrand).toHaveBeenCalledWith(1, {
        name: 'Apple Inc',
        description: 'MacBook',
      });
    });
  });

  it('mở modal xác nhận xóa và xác nhận xóa thương hiệu thành công', async () => {
    vi.mocked(brandApi.getAllBrands).mockResolvedValue(pageOf([
      { id: 2, name: 'Dell', description: 'XPS', active: true },
    ]));
    vi.mocked(brandApi.deleteBrand).mockResolvedValue('Xóa thành công');

    render(
      <ToastProvider>
        <MemoryRouter>
          <AdminBrandPage />
        </MemoryRouter>
      </ToastProvider>
    );

    await waitFor(() => {
      expect(screen.getByText('Dell')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Xóa/i }));

    expect(screen.getByText(/Xóa thương hiệu “Dell”\?/i)).toBeInTheDocument();

    const confirmBtn = screen.getAllByRole('button', { name: /^Xóa$/i })[1];
    fireEvent.click(confirmBtn);

    await waitFor(() => {
      expect(brandApi.deleteBrand).toHaveBeenCalledWith(2);
    });
  });

  it('hiển thị thông báo lỗi khi tải danh sách thương hiệu thất bại', async () => {
    vi.mocked(brandApi.getAllBrands).mockRejectedValue(new Error('Network error'));

    render(
      <ToastProvider>
        <MemoryRouter>
          <AdminBrandPage />
        </MemoryRouter>
      </ToastProvider>
    );

    await waitFor(() => {
      expect(screen.getByText(/Không thể tải danh sách thương hiệu/i)).toBeInTheDocument();
    });
  });

  it('hiển thị logo thương hiệu trong bảng và gửi kèm logoUrl khi tạo/sửa', async () => {
    vi.mocked(brandApi.getAllBrands).mockResolvedValue(pageOf([
      { id: 1, name: 'Apple', description: 'MacBook', logoUrl: 'https://cdn.simpleicons.org/apple', active: true },
    ]));
    vi.mocked(brandApi.updateBrand).mockResolvedValue({
      id: 1,
      name: 'Apple',
      description: 'MacBook',
      logoUrl: 'https://cdn.simpleicons.org/apple',
      active: true,
    });

    render(
      <ToastProvider>
        <MemoryRouter>
          <AdminBrandPage />
        </MemoryRouter>
      </ToastProvider>
    );

    const logoImg = await screen.findByRole('img', { name: /Logo Apple/i });
    expect(logoImg).toHaveAttribute('src', 'https://cdn.simpleicons.org/apple');

    fireEvent.click(screen.getByRole('button', { name: /Sửa/i }));
    const logoInput = screen.getByLabelText(/URL Logo/i);
    expect(logoInput).toHaveValue('https://cdn.simpleicons.org/apple');
    fireEvent.change(logoInput, { target: { value: 'https://cdn.simpleicons.org/dell' } });
    fireEvent.click(screen.getByRole('button', { name: /^Lưu$/i }));

    await waitFor(() => {
      expect(brandApi.updateBrand).toHaveBeenCalledWith(1, {
        name: 'Apple',
        description: 'MacBook',
        logoUrl: 'https://cdn.simpleicons.org/dell',
      });
    });
  });

  it('cho phép upload ảnh logo thương hiệu từ thiết bị và lưu kèm URL trả về', async () => {
    vi.mocked(brandApi.getAllBrands).mockResolvedValue(pageOf([]));
    vi.mocked(brandApi.uploadBrandLogo).mockResolvedValue({
      id: 55,
      url: '/api/v1/products/media/55',
      fileName: 'msi-logo.png',
      contentType: 'image/png',
      fileSize: 1024,
    });
    vi.mocked(brandApi.createBrand).mockResolvedValue({
      id: 11,
      name: 'MSI',
      logoUrl: '/api/v1/products/media/55',
      active: true,
    });

    render(
      <ToastProvider>
        <MemoryRouter>
          <AdminBrandPage />
        </MemoryRouter>
      </ToastProvider>
    );

    await waitFor(() => {
      expect(screen.getByText('Chưa có thương hiệu nào.')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Thêm thương hiệu/i }));
    fireEvent.change(screen.getByPlaceholderText(/Ví dụ: Apple, ASUS/i), { target: { value: 'MSI' } });

    const fileInput = screen.getByLabelText(/Chọn ảnh logo thương hiệu/i);
    const logoFile = new File(['fake-png'], 'msi-logo.png', { type: 'image/png' });
    fireEvent.change(fileInput, { target: { files: [logoFile] } });

    await waitFor(() => {
      expect(brandApi.uploadBrandLogo).toHaveBeenCalledWith(logoFile);
    });

    const logoInput = screen.getByLabelText(/URL Logo/i);
    await waitFor(() => {
      expect(logoInput).toHaveValue('/api/v1/products/media/55');
    });

    fireEvent.click(screen.getByRole('button', { name: /^Lưu$/i }));

    await waitFor(() => {
      expect(brandApi.createBrand).toHaveBeenCalledWith({
        name: 'MSI',
        description: undefined,
        logoUrl: '/api/v1/products/media/55',
      });
    });
  });

  it('từ chối tệp không phải định dạng ảnh hợp lệ khi upload logo thương hiệu', async () => {
    vi.mocked(brandApi.getAllBrands).mockResolvedValue(pageOf([]));

    render(
      <ToastProvider>
        <MemoryRouter>
          <AdminBrandPage />
        </MemoryRouter>
      </ToastProvider>
    );

    await waitFor(() => {
      expect(screen.getByText('Chưa có thương hiệu nào.')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Thêm thương hiệu/i }));

    const fileInput = screen.getByLabelText(/Chọn ảnh logo thương hiệu/i);
    const badFile = new File(['hello'], 'notes.txt', { type: 'text/plain' });
    fireEvent.change(fileInput, { target: { files: [badFile] } });

    await waitFor(() => {
      expect(screen.getByText(/Chỉ hỗ trợ ảnh JPG, PNG hoặc WebP/i)).toBeInTheDocument();
    });
    expect(brandApi.uploadBrandLogo).not.toHaveBeenCalled();
  });
});
