import { render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { catalogApi } from '@/modules/catalog/api/catalogApi';
import { inventoryApi } from '@/modules/inventory/api/inventoryApi';
import { orderApi } from '@/modules/order/api/orderApi';
import { OpsDashboardPage } from './OpsDashboardPage';

vi.mock('@/modules/order/api/orderApi', () => ({
  orderApi: {
    getAllForStaff: vi.fn(),
    getDashboardSummary: vi.fn(),
  },
}));

vi.mock('@/modules/inventory/api/inventoryApi', () => ({
  inventoryApi: {
    getLowStockVariants: vi.fn(),
  },
}));

vi.mock('@/modules/catalog/api/catalogApi', () => ({
  catalogApi: {
    searchProducts: vi.fn(),
  },
}));

describe('OpsDashboardPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(orderApi.getAllForStaff).mockResolvedValue({ content: [], totalElements: 0 } as never);
    vi.mocked(orderApi.getDashboardSummary).mockResolvedValue({
      totalOrders: 12,
      pendingCount: 3,
      inProgressCount: 4,
      deliveredCount: 5,
      deliveredRevenue: null,
    } as never);
    vi.mocked(inventoryApi.getLowStockVariants).mockResolvedValue({ data: [] } as never);
    vi.mocked(catalogApi.searchProducts).mockResolvedValue({ totalElements: 20 } as never);
  });

  it('ở workspace staff hiển thị lối tắt Lập phiếu nhập và không hiển thị doanh thu', async () => {
    render(
      <MemoryRouter initialEntries={['/staff/dashboard']}>
        <OpsDashboardPage workspace="staff" />
      </MemoryRouter>
    );

    await waitFor(() => {
      expect(screen.getByText('Ca làm việc')).toBeInTheDocument();
    });

    const createPoLink = screen.getByRole('link', { name: /Lập phiếu nhập/i });
    expect(createPoLink).toHaveAttribute('href', '/procurement?new=1');
    expect(screen.queryByText(/Doanh thu đơn đã giao/i)).not.toBeInTheDocument();
  });
});
