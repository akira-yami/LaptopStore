import { ToastProvider } from '@/components/ui';
import { catalogApi } from '@/modules/catalog/api/catalogApi';
import { render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { reviewApi } from '../../api/reviewApi';
import type { Review } from '../../types';
import WriteReviewPage from './WriteReviewPage';

vi.mock('@/modules/catalog/api/catalogApi', () => ({
    catalogApi: { getProductById: vi.fn() },
}));

vi.mock('../../api/reviewApi', () => ({
    reviewApi: { getMyReviews: vi.fn() },
}));

describe('WriteReviewPage', () => {
    it.each([true, false])('hiển thị ảnh chính của laptop (mở từ đơn hàng: %s)', async (openedFromOrder) => {
        const item = { orderItemId: 77, productId: 5, variantId: 9, productName: 'Dell 15', variantName: '8GB - 512GB SSD' };
        const primaryImage = '/api/v1/products/media/50';
        const review: Review = {
            ...item, id: 123, rating: 5, comment: null, visible: true,
            createdAt: '2026-10-15T10:00:00Z', updatedAt: '2026-10-15T10:00:00Z',
        };
        vi.mocked(reviewApi.getMyReviews).mockResolvedValue({
            content: openedFromOrder ? [] : [review], totalElements: openedFromOrder ? 0 : 1, totalPages: 1, number: 0, size: 200,
        });
        vi.mocked(catalogApi.getProductById).mockResolvedValue({
            id: item.productId, name: item.productName, description: '', status: 'ACTIVE',
            brandName: 'Dell', categoryName: 'Laptop', specification: null, variants: [],
            images: [
                { imageUrl: '/api/v1/products/media/51', isPrimary: false },
                { imageUrl: primaryImage, isPrimary: true },
            ],
        });

        render(
            <ToastProvider>
                <MemoryRouter initialEntries={[{ pathname: '/me/order-items/77/review', state: openedFromOrder ? item : null }]}>
                    <Routes>
                        <Route path="/me/order-items/:orderItemId/review" element={<WriteReviewPage />} />
                    </Routes>
                </MemoryRouter>
            </ToastProvider>,
        );

        await waitFor(() => expect(screen.getByRole('img', { name: item.productName })).toHaveAttribute('src', primaryImage));
        expect(catalogApi.getProductById).toHaveBeenCalledWith(item.productId);
    });
});
