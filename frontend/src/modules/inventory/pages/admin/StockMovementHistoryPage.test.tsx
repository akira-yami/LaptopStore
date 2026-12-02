import { ToastProvider } from '@/components/ui';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { inventoryApi } from '../../api/inventoryApi';
import StockMovementHistoryPage from './StockMovementHistoryPage';

vi.mock('../../api/inventoryApi', () => ({
  inventoryApi: {
    getAllMovements: vi.fn(),
  },
}));

describe('StockMovementHistoryPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(inventoryApi.getAllMovements).mockResolvedValue({
      data: {
        content: [
          {
            id: 11,
            variantId: 201,
            sku: 'TP-X1-16-512',
            productName: 'ThinkPad X1 Carbon',
            variantName: '16GB - 512GB',
            type: 'PURCHASE_RECEIPT',
            delta: 10,
            quantityBefore: 2,
            quantityAfter: 12,
            referenceType: 'PURCHASE_ORDER',
            referenceId: '45',
            operationKey: 'receipt-45-1',
            note: 'Nhận hàng từ phiếu nhập #45',
            createdByUserId: 7,
            createdByName: 'Nhân Viên Kho',
            createdAt: '2026-10-15T10:00:00Z',
          },
          {
            id: 12,
            variantId: 201,
            sku: 'TP-X1-16-512',
            productName: 'ThinkPad X1 Carbon',
            variantName: '16GB - 512GB',
            type: 'SALE',
            delta: -1,
            quantityBefore: 12,
            quantityAfter: 11,
            referenceType: 'ORDER',
            referenceId: '108',
            operationKey: 'order-108-201',
            note: '',
            createdByUserId: undefined,
            createdByName: 'Hệ thống',
            createdAt: '2026-10-15T11:00:00Z',
          },
        ],
        totalPages: 1,
        totalElements: 2,
        size: 20,
        number: 0,
      },
    } as never);
  });

  it('hiển thị danh sách biến động kho kèm người thực hiện, tồn trước-sau, tham chiếu và lọc theo loại', async () => {
    render(
      <MemoryRouter>
        <ToastProvider>
          <StockMovementHistoryPage />
        </ToastProvider>
      </MemoryRouter>
    );

    expect((await screen.findAllByText('ThinkPad X1 Carbon')).length).toBe(2);
    expect(screen.getByText('Nhân Viên Kho')).toBeInTheDocument();
    expect(screen.getByText('Hệ thống')).toBeInTheDocument();
    expect(screen.getByText('2 → 12')).toBeInTheDocument();
    expect(screen.getByText('Phiếu nhập #45')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Nhập kho' }));

    await waitFor(() => {
      expect(inventoryApi.getAllMovements).toHaveBeenLastCalledWith(0, 20, 'PURCHASE_RECEIPT');
    });
  });
});
