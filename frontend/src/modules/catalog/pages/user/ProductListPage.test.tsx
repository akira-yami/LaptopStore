import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import React from 'react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { catalogApi } from '../../api/catalogApi';
import ProductListPage from './ProductListPage';

vi.mock('../../api/catalogApi', () => ({
  catalogApi: {
    getBrands: vi.fn(),
    getCategories: vi.fn(),
    searchProducts: vi.fn(),
  },
}));

vi.mock('@/app/providers/AuthProvider', () => ({
  useAuth: () => ({ isAuthenticated: false, isLoading: false }),
}));

vi.mock('@/app/providers/CartProvider', () => ({
  useCart: () => ({ addItem: vi.fn() }),
}));

vi.mock('@/components/ui', async () => {
  const actual = await vi.importActual<typeof import('@/components/ui')>('@/components/ui');
  return {
    ...actual,
    useToast: () => vi.fn(),
  };
});

describe('ProductListPage multi-filter', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(catalogApi.getBrands).mockResolvedValue([
      { id: 1, name: 'Apple', active: true },
      { id: 2, name: 'ASUS', active: true },
      { id: 3, name: 'Dell', active: true },
    ]);
    vi.mocked(catalogApi.getCategories).mockResolvedValue([
      { id: 1, name: 'Gaming', active: true },
      { id: 2, name: 'Đồ họa', active: true },
    ]);
    vi.mocked(catalogApi.searchProducts).mockResolvedValue({
      content: [],
      totalElements: 0,
      totalPages: 0,
      number: 0,
      size: 12,
      numberOfElements: 0,
      empty: true,
      first: true,
      last: true,
      pageable: { pageNumber: 0, pageSize: 12, sort: { sorted: false, unsorted: true, empty: true }, offset: 0, paged: true, unpaged: false },
      sort: { sorted: false, unsorted: true, empty: true },
    } as never);
  });

  it('cho phép chọn nhiều thương hiệu, nhiều nhu cầu, nhiều mức RAM và lọc giảm giá / còn hàng cùng lúc', async () => {
    render(
      <MemoryRouter initialEntries={['/products']}>
        <ProductListPage />
      </MemoryRouter>
    );

    await screen.findByText('Apple');

    fireEvent.click(screen.getByLabelText('Apple'));
    fireEvent.click(screen.getByLabelText('ASUS'));
    fireEvent.click(screen.getByLabelText('Gaming'));
    fireEvent.click(screen.getByRole('button', { name: '16GB' }));
    fireEvent.click(screen.getByRole('button', { name: '32GB' }));
    fireEvent.click(screen.getByRole('button', { name: '15 – 25 triệu' }));
    fireEvent.click(screen.getByLabelText(/Đang giảm giá/i));

    await waitFor(() => {
      const lastCall = vi.mocked(catalogApi.searchProducts).mock.calls.at(-1)?.[0];
      expect(lastCall).toMatchObject({
        brandName: 'Apple,ASUS',
        categoryName: 'Gaming',
        ram: '16GB,32GB',
        minPrice: 15_000_000,
        maxPrice: 25_000_000,
        discountedOnly: true,
      });
    });

    // Bỏ riêng từng chip đang chọn
    fireEvent.click(screen.getByRole('button', { name: /Bỏ lọc ASUS/i }));

    await waitFor(() => {
      const lastCall = vi.mocked(catalogApi.searchProducts).mock.calls.at(-1)?.[0];
      expect(lastCall?.brandName).toBe('Apple');
    });
  });
});
