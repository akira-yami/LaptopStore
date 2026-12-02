import { ToastProvider } from '@/components/ui';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { reviewApi } from '../../api/reviewApi';
import StaffReviewPage from './StaffReviewPage';

vi.mock('../../api/reviewApi', () => ({
  reviewApi: {
    getStaffReviews: vi.fn(),
    updateVisibility: vi.fn(),
  },
}));

describe('StaffReviewPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(reviewApi.getStaffReviews).mockResolvedValue({
      content: [
        {
          id: 1,
          orderItemId: 501,
          productId: 10,
          variantId: 100,
          productName: 'ASUS Zenbook 14 OLED',
          variantName: '16GB - 512GB',
          reviewerId: 42,
          orderCode: 'ORD-2026-0042',
          reviewerName: 'Nguyễn Minh Thư',
          reviewerAvatarUrl: '/api/v1/users/42/avatar?v=1',
          rating: 5,
          comment: 'Màn hình rất sắc nét, giao hàng nhanh.',
          visible: true,
          createdAt: '2026-10-15T10:00:00Z',
          updatedAt: '2026-10-15T10:00:00Z',
        },
        {
          id: 2,
          orderItemId: 502,
          productId: 11,
          variantId: 101,
          productName: 'Dell XPS 15',
          variantName: '32GB - 1TB',
          reviewerId: 88,
          orderCode: 'ORD-2026-0088',
          reviewerName: 'Lê Hoàng Nam',
          reviewerAvatarUrl: null,
          rating: 4,
          comment: 'Máy mạnh nhưng hơi nặng.',
          visible: true,
          createdAt: '2026-10-16T10:00:00Z',
          updatedAt: '2026-10-16T10:00:00Z',
        },
      ],
      totalElements: 2,
      totalPages: 1,
      number: 0,
      size: 100,
    });
  });

  it('hiển thị thông tin người đánh giá ở cả thẻ chi tiết lẫn bảng danh sách và cho tìm theo tên người đánh giá', async () => {
    render(
      <MemoryRouter>
        <ToastProvider>
          <StaffReviewPage />
        </ToastProvider>
      </MemoryRouter>
    );

    await waitFor(() => {
      expect(screen.getAllByText('Nguyễn Minh Thư').length).toBeGreaterThanOrEqual(2);
    });
    expect(screen.getByText('Người đánh giá')).toBeInTheDocument();
    expect(screen.getAllByText(/#ORD-2026-0042/).length).toBeGreaterThanOrEqual(1);
    expect(screen.getByText(/ID khách #42/)).toBeInTheDocument();

    const searchInput = screen.getByPlaceholderText(/Tìm người đánh giá/i);
    fireEvent.change(searchInput, { target: { value: 'Hoàng Nam' } });

    await waitFor(() => {
      expect(screen.getAllByText('Lê Hoàng Nam').length).toBeGreaterThanOrEqual(2);
      expect(screen.queryByText('Nguyễn Minh Thư')).not.toBeInTheDocument();
    });
  });
});
