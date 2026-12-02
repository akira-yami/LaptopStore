import { ToastProvider } from '@/components/ui';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { catalogApi } from '../../api/catalogApi';
import type { ProductResponse } from '../../types/catalog';
import ProductDetailPage from './ProductDetailPage';

const mockAddItem = vi.fn();
const mockNavigate = vi.fn();

vi.mock('react-router-dom', async () => {
  const actual = await vi.importActual<typeof import('react-router-dom')>('react-router-dom');
  return {
    ...actual,
    useNavigate: () => mockNavigate,
  };
});

vi.mock('@/app/providers/AuthProvider', () => ({
  useAuth: () => ({ isAuthenticated: true, isLoading: false }),
}));

vi.mock('@/app/providers/CartProvider', () => ({
  useCart: () => ({ addItem: mockAddItem }),
}));

vi.mock('../../api/catalogApi', () => ({
  catalogApi: {
    getProductById: vi.fn(),
  },
}));

vi.mock('@/modules/review/api/reviewApi', () => ({
  reviewApi: {
    getProductReviewSummary: vi.fn().mockResolvedValue({ productId: 5, averageRating: 0, totalReviews: 0, ratingCounts: {} }),
    getProductReviews: vi.fn().mockResolvedValue({ content: [], totalElements: 0, totalPages: 0 }),
  },
}));

const sampleProduct = (overrides?: Partial<ProductResponse>): ProductResponse => ({
  id: 5,
  name: 'ThinkPad X1 Carbon Gen 12',
  description: 'Laptop doanh nhân cao cấp',
  brandName: 'Lenovo',
  categoryName: 'Văn phòng',
  status: 'ACTIVE',
  specification: null,
  variants: [
    {
      id: 1,
      sku: 'TP-X1-16',
      ram: '16GB',
      storage: '512GB SSD',
      color: 'Đen',
      price: 38000000,
      inStock: true,
    },
    {
      id: 2,
      sku: 'TP-X1-32',
      ram: '32GB',
      storage: '1TB SSD',
      color: 'Xám',
      price: 46000000,
      inStock: true,
    },
  ],
  images: [],
  ...overrides,
});

const renderDetail = () =>
  render(
    <MemoryRouter initialEntries={['/products/5']}>
      <ToastProvider>
        <Routes>
          <Route path="/products/:productId" element={<ProductDetailPage />} />
        </Routes>
      </ToastProvider>
    </MemoryRouter>
  );

describe('ProductDetailPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('bấm Mua ngay chỉ chuyển sang thanh toán đúng sản phẩm vừa chọn (?items=cartItemId)', async () => {
    const user = userEvent.setup();
    vi.mocked(catalogApi.getProductById).mockResolvedValue(sampleProduct());
    mockAddItem.mockResolvedValue({
      id: 1,
      totalItems: 2,
      totalAmount: 66000000,
      items: [
        { cartItemId: 10, variantId: 1, productName: 'Old Item', quantity: 1, unitPrice: 20000000, lineTotal: 20000000 },
        { cartItemId: 25, variantId: 2, productName: 'ThinkPad X1 Carbon Gen 12', quantity: 1, unitPrice: 46000000, lineTotal: 46000000 },
      ],
    });

    renderDetail();

    const variant32Btn = await screen.findByRole('button', { name: /32GB \/ 1TB SSD/i });
    await user.click(variant32Btn);
    await user.click(screen.getByRole('button', { name: 'Mua ngay' }));

    await waitFor(() => {
      expect(mockAddItem).toHaveBeenCalledWith(2, 1);
      expect(mockNavigate).toHaveBeenCalledWith('/checkout?items=25');
    });
  });

  it('đánh dấu biến thể hết hàng (inStock=false) và khóa nút mua khi sản phẩm không ở trạng thái ACTIVE', async () => {
    vi.mocked(catalogApi.getProductById).mockResolvedValue(
      sampleProduct({
        status: 'INACTIVE',
        variants: [
          { id: 1, sku: 'V1', ram: '16GB', storage: '512GB SSD', color: 'Đen', price: 38000000, inStock: true },
          { id: 2, sku: 'V2', ram: '32GB', storage: '1TB SSD', color: 'Xám', price: 46000000, inStock: false },
        ],
      })
    );

    renderDetail();

    // Biến thể trả về từ kênh công khai đều đã ACTIVE; biến thể hết hàng vẫn hiển thị kèm nhãn "Hết hàng".
    expect(await screen.findByRole('button', { name: /16GB \/ 512GB SSD/i })).toBeInTheDocument();
    const outOfStockBtn = screen.getByRole('button', { name: /32GB \/ 1TB SSD/i });
    expect(outOfStockBtn).toHaveTextContent(/Hết hàng/i);
    // Sản phẩm INACTIVE: không thể mua.
    expect(screen.getByRole('button', { name: 'Mua ngay' })).toBeDisabled();
    expect(screen.getByRole('button', { name: /Thêm vào giỏ/i })).toBeDisabled();
  });

  it('cho phép chọn số lượng khi thêm vào giỏ hàng', async () => {
    const user = userEvent.setup();
    vi.mocked(catalogApi.getProductById).mockResolvedValue(sampleProduct());
    mockAddItem.mockResolvedValue({
      id: 1,
      totalItems: 2,
      totalAmount: 76000000,
      items: [{ cartItemId: 10, variantId: 1, productName: 'ThinkPad X1 Carbon Gen 12', quantity: 2, unitPrice: 38000000, lineTotal: 76000000 }],
    });

    renderDetail();

    const plusBtn = await screen.findByRole('button', { name: 'Tăng số lượng' });
    await user.click(plusBtn);
    await user.click(screen.getByRole('button', { name: /Thêm vào giỏ/i }));

    await waitFor(() => {
      expect(mockAddItem).toHaveBeenCalledWith(1, 2);
    });
  });

  it('hiển thị avatar, tên người đánh giá và cụm số sao nổi bật ở chi tiết sản phẩm', async () => {
    const { reviewApi } = await import('@/modules/review/api/reviewApi');
    vi.mocked(catalogApi.getProductById).mockResolvedValue(sampleProduct());
    vi.mocked(reviewApi.getProductReviewSummary).mockResolvedValue({
      productId: 5,
      averageRating: 5,
      totalReviews: 1,
      ratingCounts: { 1: 0, 2: 0, 3: 0, 4: 0, 5: 1 },
    });
    vi.mocked(reviewApi.getProductReviews).mockResolvedValue({
      content: [
        {
          id: 9,
          orderItemId: 55,
          productId: 5,
          variantId: 1,
          productName: 'ThinkPad X1 Carbon Gen 12',
          variantName: '16GB - 512GB SSD - Bạc',
          reviewerName: 'Phan Anh Khang',
          reviewerAvatarUrl: '/api/v1/users/42/avatar?v=1',
          rating: 5,
          comment: 'RẤT LÀ OKI LUN NHA',
          visible: true,
          createdAt: '2026-12-01T10:00:00Z',
          updatedAt: '2026-12-01T10:00:00Z',
        },
      ],
      totalElements: 1,
      totalPages: 1,
      number: 0,
      size: 4,
    });

    renderDetail();

    expect(await screen.findByText('Phan Anh Khang')).toBeInTheDocument();
    const avatarImg = screen.getByRole('img', { name: 'Phan Anh Khang' });
    expect(avatarImg.getAttribute('src')).toContain('/api/v1/users/42/avatar?v=1');
    expect(screen.getAllByLabelText('5 trên 5 sao').length).toBeGreaterThanOrEqual(2);
  });
});
