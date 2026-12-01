import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { reviewApi } from '../../api/reviewApi';
import ProductReviewsPage from './ProductReviewsPage';

vi.mock('@/modules/catalog/api/catalogApi', () => ({
  catalogApi: {
    getProductById: vi.fn().mockResolvedValue({ id: 5, name: 'HP Envy 16' }),
  },
}));

vi.mock('../../api/reviewApi', () => ({
  reviewApi: {
    getProductReviewSummary: vi.fn(),
    getProductReviews: vi.fn(),
  },
}));

describe('ProductReviewsPage', () => {
  it('hiển thị avatar người đánh giá, tên người mua và số sao nổi bật kích thước lớn', async () => {
    vi.mocked(reviewApi.getProductReviewSummary).mockResolvedValue({
      productId: 5,
      averageRating: 5,
      totalReviews: 2,
      ratingCounts: { 1: 0, 2: 0, 3: 0, 4: 0, 5: 2 },
    });
    vi.mocked(reviewApi.getProductReviews).mockResolvedValue({
      content: [
        {
          id: 1,
          orderItemId: 101,
          productId: 5,
          variantId: 1,
          productName: 'HP Envy 16',
          variantName: '16GB - 512GB SSD - Bạc',
          reviewerName: 'Phan Anh Khang',
          reviewerAvatarUrl: '/api/v1/users/42/avatar?v=1',
          rating: 5,
          comment: 'RẤT LÀ OKI LUN NHA',
          visible: true,
          createdAt: '2026-12-01T10:00:00Z',
          updatedAt: '2026-12-01T10:00:00Z',
        },
        {
          id: 2,
          orderItemId: 102,
          productId: 5,
          variantId: 1,
          productName: 'HP Envy 16',
          variantName: '16GB - 512GB SSD - Bạc',
          reviewerName: 'Minh Thư',
          reviewerAvatarUrl: null,
          rating: 4,
          comment: 'Máy đẹp',
          visible: true,
          createdAt: '2026-12-01T09:00:00Z',
          updatedAt: '2026-12-01T09:00:00Z',
        },
      ],
      totalElements: 2,
      totalPages: 1,
      number: 0,
      size: 5,
    });

    render(
      <MemoryRouter initialEntries={['/products/5/reviews']}>
        <Routes>
          <Route path="/products/:productId/reviews" element={<ProductReviewsPage />} />
        </Routes>
      </MemoryRouter>,
    );

    expect(await screen.findByText('Phan Anh Khang')).toBeInTheDocument();
    const avatarImg = screen.getByRole('img', { name: 'Phan Anh Khang' });
    expect(avatarImg.getAttribute('src')).toContain('/api/v1/users/42/avatar?v=1');
    expect(screen.getByText('Minh Thư')).toBeInTheDocument();
    expect(screen.getByText('MT')).toBeInTheDocument();

    const starSvgs = document.querySelectorAll('[aria-label="5 trên 5 sao"] svg');
    expect(starSvgs.length).toBeGreaterThanOrEqual(5);
    expect(Array.from(starSvgs).some((el) => el.getAttribute('class')?.includes('w-7') || el.getAttribute('class')?.includes('w-8'))).toBe(true);
  });
});
