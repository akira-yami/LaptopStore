import { render, screen, waitFor, fireEvent, within } from '@testing-library/react';
import React from 'react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { apiClient } from '@/services/api/apiClient';
import { catalogApi } from '../../api/catalogApi';
import AdminProductPage from './AdminProductPage';
import { ToastProvider } from '@/components/ui';

const pageOf = <T,>(content: T[]) => ({ content, number: 0, size: 20, totalElements: content.length, totalPages: Number(content.length > 0) });

vi.mock('@/services/api/apiClient', () => ({
  apiClient: {
    get: vi.fn(),
    post: vi.fn(),
    put: vi.fn(),
    patch: vi.fn(),
  },
}));

vi.mock('../../api/catalogApi', () => ({
  catalogApi: {
    getBrands: vi.fn(),
    getCategories: vi.fn(),
  },
}));

describe('AdminProductPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  const mockProduct = {
    id: 101,
    name: 'MacBook Air M2',
    brandName: 'Apple',
    categoryName: 'Ultrabook',
    status: 'ACTIVE',
    images: [
      { id: 1, imageUrl: '/uploads/products/macbook-air.jpg', isPrimary: true },
      { id: 2, imageUrl: '/uploads/products/macbook-air-side.jpg', isPrimary: false },
    ],
    variants: [
      { id: 1, sku: 'MBA-M2-8-256', ram: '8GB', storage: '256GB', color: 'Midnight', price: 27000000, quantity: 5, status: 'ACTIVE', active: true },
    ],
  };

  it('mở chi tiết sản phẩm ngay trong quản trị khi bấm tên sản phẩm', async () => {
    vi.mocked(catalogApi.getBrands).mockResolvedValue([]);
    vi.mocked(catalogApi.getCategories).mockResolvedValue([]);
    vi.mocked(apiClient.get).mockResolvedValue({ data: pageOf([mockProduct]) });
    render(<ToastProvider><MemoryRouter><AdminProductPage /></MemoryRouter></ToastProvider>);

    fireEvent.click(await screen.findByRole('button', { name: mockProduct.name }));
    const details = screen.getByRole('dialog', { name: `Chi tiết sản phẩm · ${mockProduct.name}` });
    expect(within(details).getByText(mockProduct.variants[0].sku)).toBeInTheDocument();
    expect(within(details).getAllByRole('img')).toHaveLength(2);
    expect(screen.queryByRole('link', { name: mockProduct.name })).not.toBeInTheDocument();

    fireEvent.click(within(details).getByRole('button', { name: 'Đóng' }));
    expect(details).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: mockProduct.name }));
    const reopenedDetails = screen.getByRole('dialog', { name: `Chi tiết sản phẩm · ${mockProduct.name}` });
    fireEvent.click(within(reopenedDetails).getByRole('button', { name: 'Sửa sản phẩm' }));
    expect(screen.getByRole('dialog', { name: 'Sửa sản phẩm' })).toBeInTheDocument();
  });

  it('hiển thị biến thể là ngừng bán khi sản phẩm cha đã ngừng bán', async () => {
    vi.mocked(catalogApi.getBrands).mockResolvedValue([]);
    vi.mocked(catalogApi.getCategories).mockResolvedValue([]);
    vi.mocked(apiClient.get).mockResolvedValue({ data: pageOf([{ ...mockProduct, status: 'INACTIVE' }]) });
    render(<ToastProvider><MemoryRouter><AdminProductPage /></MemoryRouter></ToastProvider>);

    fireEvent.click(await screen.findByRole('button', { name: mockProduct.name }));
    const details = screen.getByRole('dialog', { name: `Chi tiết sản phẩm · ${mockProduct.name}` });
    const variant = within(details).getByRole('row', { name: /MBA-M2-8-256/ });
    expect(within(variant).getByRole('cell', { name: 'Ngừng bán' })).toBeInTheDocument();
  });

  it('hiển thị danh sách sản phẩm với các nút quản lý biến thể và bộ ảnh sản phẩm', async () => {
    vi.mocked(catalogApi.getBrands).mockResolvedValue([
      { id: 1, name: 'Apple', active: true },
    ]);
    vi.mocked(catalogApi.getCategories).mockResolvedValue([
      { id: 1, name: 'Ultrabook', active: true },
    ]);

    vi.mocked(apiClient.get).mockImplementation((url: string) => {
      if (url === '/admin/products') {
        return Promise.resolve({ data: pageOf([mockProduct]) });
      }
      return Promise.reject(new Error('not found'));
    });

    render(
      <ToastProvider>
        <MemoryRouter>
          <AdminProductPage />
        </MemoryRouter>
      </ToastProvider>
    );

    expect(screen.getByText('Danh mục sản phẩm')).toBeInTheDocument();

    await waitFor(() => {
      expect(screen.getByText('MacBook Air M2')).toBeInTheDocument();
      expect(screen.getByText(/1 biến thể/i)).toBeInTheDocument();
      expect(screen.getByText(/2 ảnh/i)).toBeInTheDocument();
      expect(screen.getByText('Đang bán')).toBeInTheDocument();
    });

    expect(screen.getByRole('button', { name: /Thêm sản phẩm/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /1 biến thể/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /2 ảnh/i })).toBeInTheDocument();
  });

  it('mở modal quản lý biến thể và bấm nút ngừng bán biến thể', async () => {
    vi.mocked(catalogApi.getBrands).mockResolvedValue([]);
    vi.mocked(catalogApi.getCategories).mockResolvedValue([]);

    vi.mocked(apiClient.get).mockImplementation((url: string) => {
      if (url === '/admin/products') {
        return Promise.resolve({ data: pageOf([mockProduct]) });
      }
      if (url === '/admin/products/101/variants') {
        return Promise.resolve({ data: mockProduct.variants });
      }
      return Promise.reject(new Error('not found'));
    });

    vi.mocked(apiClient.patch).mockResolvedValue({ data: 'Hủy kích hoạt thành công' });

    render(
      <ToastProvider>
        <MemoryRouter>
          <AdminProductPage />
        </MemoryRouter>
      </ToastProvider>
    );

    await waitFor(() => {
      expect(screen.getByText('MacBook Air M2')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /1 biến thể/i }));

    await waitFor(() => {
      expect(screen.getByText(/Biến thể: MacBook Air M2/i)).toBeInTheDocument();
      expect(screen.getByText('MBA-M2-8-256')).toBeInTheDocument();
    });

    const toggleBtn = screen.getAllByRole('button', { name: /Ngừng bán/i })[1];
    fireEvent.click(toggleBtn);

    await waitFor(() => {
      expect(apiClient.patch).toHaveBeenCalledWith('/admin/products/101/variants/1/status', null, { params: { active: false } });
    });
  });

  it('mở modal quản lý bộ ảnh, thêm ảnh và bấm Lưu bộ ảnh thành công', async () => {
    vi.mocked(catalogApi.getBrands).mockResolvedValue([]);
    vi.mocked(catalogApi.getCategories).mockResolvedValue([]);

    vi.mocked(apiClient.get).mockImplementation((url: string) => {
      if (url === '/admin/products') {
        return Promise.resolve({ data: pageOf([mockProduct]) });
      }
      return Promise.reject(new Error('not found'));
    });

    vi.mocked(apiClient.put).mockResolvedValue({ data: mockProduct.images });

    render(
      <ToastProvider>
        <MemoryRouter>
          <AdminProductPage />
        </MemoryRouter>
      </ToastProvider>
    );

    await waitFor(() => {
      expect(screen.getByText('MacBook Air M2')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /2 ảnh/i }));

    await waitFor(() => {
      expect(screen.getByText(/Bộ sưu tập ảnh: MacBook Air M2/i)).toBeInTheDocument();
    });

    const urlInput = screen.getByPlaceholderText(/Ví dụ: \/uploads\/products/i);
    fireEvent.change(urlInput, { target: { value: '/uploads/products/macbook-back.jpg' } });

    fireEvent.click(screen.getByRole('button', { name: /Thêm ảnh/i }));

    const saveBtn = screen.getByRole('button', { name: /Lưu bộ ảnh/i });
    fireEvent.click(saveBtn);

    await waitFor(() => {
      expect(apiClient.put).toHaveBeenCalledWith(
        '/admin/products/101/images',
        expect.arrayContaining([
          expect.objectContaining({ imageUrl: '/uploads/products/macbook-back.jpg', isPrimary: false }),
        ])
      );
    });
  });

  it('chỉ gửi id, name, description, brandId, categoryId khi cập nhật thông tin sản phẩm (không gửi price/minPrice/isActive)', async () => {
    vi.mocked(catalogApi.getBrands).mockResolvedValue([
      { id: 1, name: 'Apple', active: true },
    ]);
    vi.mocked(catalogApi.getCategories).mockResolvedValue([
      { id: 1, name: 'Ultrabook', active: true },
    ]);
    vi.mocked(apiClient.get).mockImplementation((url: string) => {
      if (url === '/admin/products') {
        return Promise.resolve({ data: pageOf([{ ...mockProduct, description: 'Mô tả cũ' }]) });
      }
      return Promise.reject(new Error('not found'));
    });
    vi.mocked(apiClient.put).mockResolvedValue({ data: mockProduct });

    render(
      <ToastProvider>
        <MemoryRouter>
          <AdminProductPage />
        </MemoryRouter>
      </ToastProvider>
    );

    await screen.findByText('MacBook Air M2');
    fireEvent.click(screen.getByRole('button', { name: /Sửa/i }));

    const nameInput = screen.getByLabelText(/Tên sản phẩm/i);
    fireEvent.change(nameInput, { target: { value: 'MacBook Air M2 2026' } });

    const descInput = screen.getByLabelText(/Mô tả/i);
    fireEvent.change(descInput, { target: { value: 'Mô tả mới' } });

    fireEvent.click(screen.getByRole('button', { name: /Lưu sản phẩm/i }));

    await waitFor(() => {
      expect(apiClient.put).toHaveBeenCalledWith('/admin/products/101', {
        id: 101,
        name: 'MacBook Air M2 2026',
        description: 'Mô tả mới',
        brandId: 1,
        categoryId: 1,
      });
    });

    const putPayload = vi.mocked(apiClient.put).mock.calls[0][1] as Record<string, unknown>;
    expect(putPayload).not.toHaveProperty('price');
    expect(putPayload).not.toHaveProperty('minPrice');
    expect(putPayload).not.toHaveProperty('isActive');
  });

  it('cho phép Admin/Staff chỉnh sửa giá khuyến mãi (discountPrice) của biến thể và chặn nếu >= giá gốc', async () => {
    vi.mocked(catalogApi.getBrands).mockResolvedValue([]);
    vi.mocked(catalogApi.getCategories).mockResolvedValue([]);

    vi.mocked(apiClient.get).mockImplementation((url: string) => {
      if (url === '/admin/products') {
        return Promise.resolve({ data: pageOf([mockProduct]) });
      }
      if (url === '/admin/products/101/variants') {
        return Promise.resolve({ data: mockProduct.variants });
      }
      return Promise.reject(new Error('not found'));
    });

    vi.mocked(apiClient.put).mockResolvedValue({
      data: { ...mockProduct.variants[0], discountPrice: 24300000 },
    });

    render(
      <ToastProvider>
        <MemoryRouter>
          <AdminProductPage />
        </MemoryRouter>
      </ToastProvider>
    );

    await screen.findByText('MacBook Air M2');
    fireEvent.click(screen.getByRole('button', { name: /1 biến thể/i }));

    await screen.findByText('MBA-M2-8-256');
    const editButtons = screen.getAllByRole('button', { name: /Sửa/i });
    fireEvent.click(editButtons[editButtons.length - 1]);

    const discountInput = screen.getByLabelText(/Giá khuyến mãi/i);
    fireEvent.change(discountInput, { target: { value: '28000000' } });
    fireEvent.click(screen.getByRole('button', { name: /Lưu biến thể/i }));

    expect(apiClient.put).not.toHaveBeenCalled();

    fireEvent.change(discountInput, { target: { value: '24300000' } });
    fireEvent.click(screen.getByRole('button', { name: /Lưu biến thể/i }));

    await waitFor(() => {
      expect(apiClient.put).toHaveBeenCalledWith(
        '/admin/products/101/variants/1',
        expect.objectContaining({
          price: 27000000,
          discountPrice: 24300000,
        })
      );
    });
  });

  it('cho phép thêm nhiều ảnh và thông số cấu hình ngay trong modal Thêm sản phẩm', async () => {
    vi.mocked(catalogApi.getBrands).mockResolvedValue([
      { id: 1, name: 'Apple', active: true },
    ]);
    vi.mocked(catalogApi.getCategories).mockResolvedValue([
      { id: 1, name: 'Ultrabook', active: true },
    ]);
    vi.mocked(apiClient.get).mockImplementation((url: string) => {
      if (url === '/admin/products') return Promise.resolve({ data: pageOf([mockProduct]) });
      return Promise.reject(new Error('not found'));
    });
    vi.mocked(apiClient.post).mockImplementation((url: string) => {
      if (url === '/admin/products/with-variant') return Promise.resolve({ data: { id: 202 } });
      return Promise.reject(new Error('unexpected post'));
    });

    render(
      <ToastProvider>
        <MemoryRouter>
          <AdminProductPage />
        </MemoryRouter>
      </ToastProvider>
    );

    await screen.findByText('MacBook Air M2');
    fireEvent.click(screen.getByRole('button', { name: /Thêm sản phẩm/i }));

    fireEvent.change(screen.getByLabelText(/Tên sản phẩm/i), { target: { value: 'MacBook Air M4' } });
    const skuReadonly = screen.getByLabelText(/Mã SKU/i);
    expect(skuReadonly).toHaveAttribute('readonly');
    expect(skuReadonly).toHaveValue('Tự động sinh khi lưu');

    const priceInput = screen.getByLabelText(/Giá bán \(₫\)/i);
    fireEvent.change(priceInput, { target: { value: '45000000' } });
    expect(priceInput).toHaveValue('45.000.000');

    const discountInput = screen.getByLabelText(/Giá khuyến mãi \(₫\)/i);
    fireEvent.change(discountInput, { target: { value: '42000000' } });
    expect(discountInput).toHaveValue('42.000.000');

    const cpu = screen.getByLabelText(/^CPU/i);
    expect(cpu).toHaveAttribute('maxlength', '255');
    fireEvent.change(cpu, { target: { value: 'Apple M4 10 nhân' } });
    expect(screen.getByText('16/255 ký tự')).toBeInTheDocument();
    fireEvent.change(screen.getByLabelText(/^GPU/i), { target: { value: 'Apple GPU 10 nhân' } });

    const createImageInput = screen.getByPlaceholderText(/Nhập URL ảnh để thêm lúc tạo/i);
    fireEvent.change(createImageInput, { target: { value: 'https://cdn.example.com/mba-m4-1.webp' } });
    fireEvent.click(screen.getByRole('button', { name: /Thêm ảnh từ URL/i }));
    fireEvent.change(createImageInput, { target: { value: 'https://cdn.example.com/mba-m4-2.webp' } });
    fireEvent.click(screen.getByRole('button', { name: /Thêm ảnh từ URL/i }));

    fireEvent.click(screen.getByRole('button', { name: /Lưu sản phẩm/i }));

    await waitFor(() => {
      expect(apiClient.post).toHaveBeenCalledWith(
        '/admin/products/with-variant',
        {
          product: { name: 'MacBook Air M4', description: 'MacBook Air M4', price: 45000000, brandId: 1, categoryId: 1 },
          initialVariant: { ram: '16GB', storage: '512GB SSD', color: 'Bạc', discountPrice: 42000000 },
          specification: expect.objectContaining({ cpu: 'Apple M4 10 nhân', gpu: 'Apple GPU 10 nhân' }),
          images: [
            { imageUrl: 'https://cdn.example.com/mba-m4-1.webp', isPrimary: true },
            { imageUrl: 'https://cdn.example.com/mba-m4-2.webp', isPrimary: false },
          ],
        }
      );
      expect(apiClient.post).toHaveBeenCalledTimes(1);
      expect(apiClient.put).not.toHaveBeenCalled();
    });
  });

  it('cho phép tải file ảnh trực tiếp từ máy tính trong modal Thêm sản phẩm và Bộ sưu tập ảnh', async () => {
    vi.mocked(catalogApi.getBrands).mockResolvedValue([
      { id: 1, name: 'Apple', active: true },
    ]);
    vi.mocked(catalogApi.getCategories).mockResolvedValue([
      { id: 1, name: 'Ultrabook', active: true },
    ]);
    vi.mocked(apiClient.get).mockImplementation((url: string) => {
      if (url === '/admin/products') return Promise.resolve({ data: pageOf([mockProduct]) });
      return Promise.reject(new Error('not found'));
    });
    vi.mocked(apiClient.post).mockImplementation((url: string) => {
      if (url === '/admin/products/images/upload') {
        return Promise.resolve({
          data: [
            {
              id: 501,
              url: '/api/v1/products/media/501',
              fileName: 'hero.png',
              contentType: 'image/png',
              size: 1200,
            },
          ],
        });
      }
      return Promise.reject(new Error('unexpected post ' + url));
    });
    vi.mocked(apiClient.put).mockResolvedValue({
      data: [
        ...mockProduct.images,
        { id: 501, imageUrl: '/api/v1/products/media/501', isPrimary: false },
      ],
    });

    render(
      <ToastProvider>
        <MemoryRouter>
          <AdminProductPage />
        </MemoryRouter>
      </ToastProvider>
    );

    await screen.findByText('MacBook Air M2');
    fireEvent.click(screen.getByRole('button', { name: /2 ảnh/i }));
    await screen.findByText(/Bộ sưu tập ảnh: MacBook Air M2/i);

    const fileInput = screen.getByLabelText(/Chọn tệp ảnh từ thiết bị/i);
    const file = new File(['png-bytes'], 'hero.png', { type: 'image/png' });
    fireEvent.change(fileInput, { target: { files: [file] } });

    await waitFor(() => {
      expect(apiClient.post).toHaveBeenCalledWith(
        '/admin/products/images/upload',
        expect.any(FormData),
        expect.objectContaining({
          headers: { 'Content-Type': 'multipart/form-data' },
        })
      );
      expect(screen.getByText('/api/v1/products/media/501')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Lưu bộ ảnh/i }));
    await waitFor(() => {
      expect(apiClient.put).toHaveBeenCalledWith(
        '/admin/products/101/images',
        expect.arrayContaining([
          expect.objectContaining({ imageUrl: '/api/v1/products/media/501', isPrimary: false }),
        ])
      );
    });
  });

  it('mở modal Thêm biến thể mới không yêu cầu nhập SKU và định dạng dấu chấm cho giá bán', async () => {
    vi.mocked(catalogApi.getBrands).mockResolvedValue([]);
    vi.mocked(catalogApi.getCategories).mockResolvedValue([]);
    vi.mocked(apiClient.get).mockImplementation((url: string) => {
      if (url === '/admin/products') return Promise.resolve({ data: pageOf([mockProduct]) });
      if (url === '/admin/products/101/variants') return Promise.resolve({ data: mockProduct.variants });
      return Promise.reject(new Error('not found'));
    });
    vi.mocked(apiClient.post).mockResolvedValue({
      data: {
        id: 88,
        sku: 'APP-MACBOO-32G-1T-A1B2',
        ram: '32GB',
        storage: '1TB SSD',
        color: 'Đen',
        price: 55000000,
        status: 'ACTIVE',
        active: true,
      },
    });

    render(
      <ToastProvider>
        <MemoryRouter>
          <AdminProductPage />
        </MemoryRouter>
      </ToastProvider>
    );

    await screen.findByText('MacBook Air M2');
    fireEvent.click(screen.getByRole('button', { name: /1 biến thể/i }));
    await screen.findByText('MBA-M2-8-256');

    fireEvent.click(screen.getByRole('button', { name: /Thêm biến thể/i }));

    const skuInput = screen.getByLabelText(/Mã SKU/i);
    expect(skuInput).toHaveAttribute('readonly');
    expect(skuInput).toHaveValue('Tự động sinh khi lưu');

    const variantPriceInput = screen.getByLabelText(/Giá bán \(₫\)/i);
    fireEvent.change(variantPriceInput, { target: { value: '55000000' } });
    expect(variantPriceInput).toHaveValue('55.000.000');

    fireEvent.click(screen.getByRole('button', { name: /Lưu biến thể/i }));

    await waitFor(() => {
      expect(apiClient.post).toHaveBeenCalledWith(
        '/admin/products/101/variants',
        expect.objectContaining({
          productId: 101,
          price: 55000000,
        })
      );
    });
  });

  it('mở modal Cấu hình trên sản phẩm đã có và cập nhật thông số kỹ thuật qua PUT /specification', async () => {
    vi.mocked(catalogApi.getBrands).mockResolvedValue([]);
    vi.mocked(catalogApi.getCategories).mockResolvedValue([]);
    vi.mocked(apiClient.get).mockImplementation((url: string) => {
      if (url === '/admin/products') {
        return Promise.resolve({
          data: pageOf([{
            ...mockProduct,
            specification: {
              cpu: 'Apple M2',
              gpu: 'Apple 8-core',
              screenSize: '13.6 inch',
              screenResolution: '2560 x 1664',
              refreshRate: '60Hz',
              battery: '52.6Wh',
              weight: '1.24 kg',
              os: 'macOS',
            },
          }]),
        });
      }
      return Promise.reject(new Error('not found'));
    });
    vi.mocked(apiClient.put).mockResolvedValue({ data: {} });

    render(
      <ToastProvider>
        <MemoryRouter>
          <AdminProductPage />
        </MemoryRouter>
      </ToastProvider>
    );

    await screen.findByText('MacBook Air M2');
    fireEvent.click(screen.getByRole('button', { name: /Cấu hình/i }));

    expect(await screen.findByText(/Thông số cấu hình: MacBook Air M2/i)).toBeInTheDocument();
    const cpuInput = screen.getByLabelText(/^CPU/i);
    expect(cpuInput).toHaveValue('Apple M2');

    // Các ô có đơn vị hiển thị số sạch không kèm chữ inch / Wh / kg
    const screenSizeInput = screen.getByLabelText(/Kích thước màn hình/i);
    const batteryInput = screen.getByLabelText(/Dung lượng pin/i);
    const weightInput = screen.getByLabelText(/Trọng lượng/i);
    expect(screenSizeInput).toHaveValue('13.6');
    expect(batteryInput).toHaveValue('52.6');
    expect(weightInput).toHaveValue('1.24');

    // Tần số quét và Hệ điều hành là enum select
    const refreshSelect = screen.getByLabelText(/Tần số quét/i);
    const osSelect = screen.getByLabelText(/Hệ điều hành/i);
    expect(refreshSelect.tagName).toBe('SELECT');
    expect(osSelect.tagName).toBe('SELECT');
    expect(osSelect).toHaveValue('macOS');

    fireEvent.change(cpuInput, { target: { value: 'Apple M2 8-core' } });
    fireEvent.change(screenSizeInput, { target: { value: '14.2 inch' } });
    expect(screenSizeInput).toHaveValue('14.2');
    fireEvent.change(refreshSelect, { target: { value: '120Hz' } });
    fireEvent.change(batteryInput, { target: { value: '72.4Wh' } });
    expect(batteryInput).toHaveValue('72.4');
    fireEvent.change(weightInput, { target: { value: '1.61' } });

    fireEvent.click(screen.getByRole('button', { name: /Lưu cấu hình/i }));

    await waitFor(() => {
      expect(apiClient.put).toHaveBeenCalledWith(
        '/admin/products/101/specification',
        expect.objectContaining({
          cpu: 'Apple M2 8-core',
          screenSize: '14.2 inch',
          refreshRate: '120Hz',
          battery: '72.4Wh',
          weight: '1.61kg',
          os: 'macOS',
        })
      );
    });
  });

  it('sử dụng enum select cho RAM, Ổ cứng, Tần số quét, Hệ điều hành và tự làm sạch giá trị cũ lỗi như 120Hzf', async () => {
    vi.mocked(catalogApi.getBrands).mockResolvedValue([
      { id: 1, name: 'Apple', active: true },
    ]);
    vi.mocked(catalogApi.getCategories).mockResolvedValue([
      { id: 1, name: 'Ultrabook', active: true },
    ]);
    vi.mocked(apiClient.get).mockImplementation((url: string) => {
      if (url === '/admin/products') {
        return Promise.resolve({
          data: pageOf([{
            ...mockProduct,
            specification: {
              cpu: 'Apple M3 Pro',
              refreshRate: '120Hzf',
              os: 'macOS',
            },
          }]),
        });
      }
      return Promise.reject(new Error('not found'));
    });

    render(
      <ToastProvider>
        <MemoryRouter>
          <AdminProductPage />
        </MemoryRouter>
      </ToastProvider>
    );

    await screen.findByText('MacBook Air M2');

    // Kiểm tra enum RAM / Ổ cứng khi Thêm sản phẩm
    fireEvent.click(screen.getByRole('button', { name: /Thêm sản phẩm/i }));
    expect(screen.getByLabelText(/^RAM$/i).tagName).toBe('SELECT');
    expect(screen.getByLabelText(/^Ổ cứng$/i).tagName).toBe('SELECT');
    expect(screen.getByLabelText(/Tần số quét/i).tagName).toBe('SELECT');
    expect(screen.getByLabelText(/Hệ điều hành/i).tagName).toBe('SELECT');
    fireEvent.click(screen.getByRole('button', { name: 'Hủy' }));

    // Kiểm tra chuẩn hóa "120Hzf" -> "120Hz" khi mở Sửa cấu hình
    fireEvent.click(screen.getByRole('button', { name: /Cấu hình/i }));
    expect(await screen.findByLabelText(/Tần số quét/i)).toHaveValue('120Hz');
  });
});
