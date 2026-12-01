import { render, screen } from '@testing-library/react';
import React from 'react';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '@/components/ui';
import type { ProductSummaryResponse } from '../types/catalog';
import ProductCard from './ProductCard';

vi.mock('@/app/providers/AuthProvider', () => ({
  useAuth: () => ({ isAuthenticated: true, isLoading: false }),
}));

vi.mock('@/app/providers/CartProvider', () => ({
  useCart: () => ({ addItem: vi.fn() }),
}));

const discountedProduct: ProductSummaryResponse = {
  id: 9,
  name: 'HP Envy 16',
  brandName: 'HP',
  categoryName: 'Đồ họa',
  status: 'ACTIVE',
  thumbnailImage: '/uploads/products/product-09.jpg',
  imageUrls: ['/uploads/products/product-09.jpg', '/uploads/products/product-09-2.jpg'],
  active: true,
  startingPrice: 34191000,
  originalPrice: 37990000,
  discountPercent: 10,
  cpu: 'Intel Core i7-13700H',
  gpu: 'NVIDIA GeForce RTX 4060 8GB',
  screenSize: '16 inch',
  screenResolution: '2880 x 1800 OLED',
  refreshRate: '120Hz',
  battery: '83Wh',
  averageRating: 4.8,
  reviewCount: 126,
  bestSeller: true,
  availableConfiguration: {
    ram: '16GB',
    storage: '512GB SSD',
    price: 34191000,
    originalPrice: 37990000,
    discountPercent: 10,
  },
};

describe('ProductCard', () => {
  it('hiển thị đầy đủ badge giảm %, bán chạy, sao & đánh giá, thông số 2x2, giá gốc gạch ngang và 2 nút CTA', () => {
    render(
      <ToastProvider>
        <MemoryRouter>
          <ProductCard product={discountedProduct} />
        </MemoryRouter>
      </ToastProvider>
    );

    expect(screen.getByText('HP Envy 16')).toBeInTheDocument();
    expect(screen.getByText(/Giảm 10%/i)).toBeInTheDocument();
    expect(screen.getByText('-10%')).toBeInTheDocument();
    expect(screen.getByText(/Bán chạy/i)).toBeInTheDocument();
    expect(screen.getByText('4.8')).toBeInTheDocument();
    expect(screen.getByText(/126 đánh giá/i)).toBeInTheDocument();
    expect(screen.getByText('Intel Core i7-13700H')).toBeInTheDocument();
    expect(screen.getByText('NVIDIA GeForce RTX 4060 8GB')).toBeInTheDocument();
    expect(screen.getByText('120Hz')).toBeInTheDocument();
    expect(screen.getByText('83Wh')).toBeInTheDocument();
    expect(screen.getByText(/34\.191\.000/)).toBeInTheDocument();
    expect(screen.getByText(/37\.990\.000/)).toBeInTheDocument();
    expect(screen.getByText(/Còn hàng/i)).toBeInTheDocument();
    expect(screen.getByText(/Giao nhanh/i)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Thêm vào giỏ/i })).toBeEnabled();
    expect(screen.getByRole('button', { name: /Mua ngay/i })).toBeEnabled();
  });

  it('ẩn badge giảm giá và giá gạch ngang khi không có khuyến mãi, và khóa nút khi hết hàng', () => {
    const outOfStockRegular: ProductSummaryResponse = {
      ...discountedProduct,
      id: 10,
      startingPrice: 25000000,
      originalPrice: null,
      discountPercent: null,
      averageRating: 0,
      reviewCount: 0,
      bestSeller: false,
      availableConfiguration: null,
    };

    render(
      <ToastProvider>
        <MemoryRouter>
          <ProductCard product={outOfStockRegular} />
        </MemoryRouter>
      </ToastProvider>
    );

    expect(screen.queryByText(/Giảm \d+%/i)).not.toBeInTheDocument();
    expect(screen.queryByText(/Bán chạy/i)).not.toBeInTheDocument();
    expect(screen.getByText(/Chưa có đánh giá/i)).toBeInTheDocument();
    expect(screen.getByText(/Tạm hết hàng/i)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Thêm vào giỏ/i })).toBeDisabled();
    expect(screen.getByRole('button', { name: /Mua ngay/i })).toBeDisabled();
  });
});
