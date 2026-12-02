import { fireEvent, render, screen, waitFor } from '@testing-library/react';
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
    getDashboardAnalytics: vi.fn(),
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

const sampleLowStock = [
  {
    variantId: 10,
    productId: 1,
    productName: 'ThinkPad X1 Carbon Gen 12',
    variantName: '16GB / 512GB',
    sku: 'TP-X1-16-512',
    ram: '16GB',
    storage: '512GB',
    color: 'Black',
    price: 38000000,
    quantity: 0,
    status: 'OUT_OF_STOCK',
    active: true,
    lowStock: true,
  },
  {
    variantId: 11,
    productId: 2,
    productName: 'ASUS ROG Zephyrus G14',
    variantName: '32GB / 1TB',
    sku: 'ROG-G14-32-1T',
    ram: '32GB',
    storage: '1TB',
    color: 'White',
    price: 45000000,
    quantity: 2,
    status: 'LOW_STOCK',
    active: true,
    lowStock: true,
  },
];

describe('OpsDashboardPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(orderApi.getAllForStaff).mockResolvedValue({ content: [], totalElements: 0 } as never);
    vi.mocked(orderApi.getDashboardSummary).mockResolvedValue({
      totalOrders: 12,
      pendingCount: 3,
      inProgressCount: 4,
      deliveredCount: 5,
      deliveredRevenue: 150000000,
    } as never);
    vi.mocked(orderApi.getDashboardAnalytics).mockResolvedValue({
      revenueSeries: [
        { date: '2026-12-01', revenue: 35000000, orderCount: 1 },
        { date: '2026-12-02', revenue: 65000000, orderCount: 2 },
        { date: '2026-12-03', revenue: 50000000, orderCount: 2 },
      ],
      topSellingProducts: [
        { productId: 1, productName: 'ThinkPad X1 Carbon Gen 12', totalQuantitySold: 12, totalRevenue: 456000000 },
        { productId: 2, productName: 'MacBook Air M3 15"', totalQuantitySold: 8, totalRevenue: 240000000 },
      ],
    } as never);
    vi.mocked(inventoryApi.getLowStockVariants).mockResolvedValue({ data: sampleLowStock } as never);
    vi.mocked(catalogApi.searchProducts).mockResolvedValue({ totalElements: 20 } as never);
  });

  it('ở workspace staff hiển thị lối tắt Lập phiếu nhập, có top bán chạy và tồn kho sắp hết nhưng không có biểu đồ doanh thu', async () => {
    vi.mocked(orderApi.getDashboardSummary).mockResolvedValue({
      totalOrders: 12,
      pendingCount: 3,
      inProgressCount: 4,
      deliveredCount: 5,
      deliveredRevenue: null,
    } as never);
    vi.mocked(orderApi.getDashboardAnalytics).mockResolvedValue({
      revenueSeries: null,
      topSellingProducts: [
        { productId: 1, productName: 'ThinkPad X1 Carbon Gen 12', totalQuantitySold: 12, totalRevenue: null },
        { productId: 2, productName: 'MacBook Air M3 15"', totalQuantitySold: 8, totalRevenue: null },
      ],
    } as never);

    render(
      <MemoryRouter initialEntries={['/staff/dashboard']}>
        <OpsDashboardPage workspace="staff" />
      </MemoryRouter>
    );

    await waitFor(() => {
      expect(screen.getByText('Ca làm việc')).toBeInTheDocument();
      expect(screen.getByLabelText('Biểu đồ top sản phẩm bán chạy')).toBeInTheDocument();
      expect(screen.getByLabelText('Biểu đồ tồn kho sắp hết')).toBeInTheDocument();
    });

    const createPoLink = screen.getByRole('link', { name: /Lập phiếu nhập/i });
    expect(createPoLink).toHaveAttribute('href', '/procurement?new=1');
    expect(screen.queryByText(/Doanh thu đơn đã giao/i)).not.toBeInTheDocument();
    expect(screen.queryByLabelText('Biểu đồ doanh thu theo thời gian')).not.toBeInTheDocument();
    expect(screen.queryByText(/Doanh thu theo thời gian/i)).not.toBeInTheDocument();
    expect(screen.getByText('MacBook Air M3 15"')).toBeInTheDocument();
    expect(screen.getByText('12 máy')).toBeInTheDocument();
    expect(screen.getByText('ROG-G14-32-1T')).toBeInTheDocument();
  });

  it('ở workspace admin hiển thị đủ 3 biểu đồ: doanh thu theo thời gian, top bán chạy và tồn kho sắp hết, hỗ trợ đổi khoảng ngày', async () => {
    render(
      <MemoryRouter initialEntries={['/admin/dashboard']}>
        <OpsDashboardPage workspace="admin" />
      </MemoryRouter>
    );

    await waitFor(() => {
      expect(screen.getByText('Tổng quan quản trị')).toBeInTheDocument();
      expect(screen.getByLabelText('Biểu đồ doanh thu theo thời gian')).toBeInTheDocument();
      expect(screen.getByLabelText('Biểu đồ top sản phẩm bán chạy')).toBeInTheDocument();
      expect(screen.getByLabelText('Biểu đồ tồn kho sắp hết')).toBeInTheDocument();
    });

    expect(orderApi.getDashboardAnalytics).toHaveBeenCalledWith({ days: 30, topLimit: 5 });

    fireEvent.click(screen.getByRole('button', { name: '7 ngày' }));

    await waitFor(() => {
      expect(orderApi.getDashboardAnalytics).toHaveBeenCalledWith({ days: 7, topLimit: 5 });
    });
  });

  it('hiển thị trạng thái rỗng/lỗi an toàn khi API analytics lỗi hoặc không có dữ liệu', async () => {
    vi.mocked(orderApi.getDashboardAnalytics).mockRejectedValue(new Error('Network error'));
    vi.mocked(inventoryApi.getLowStockVariants).mockResolvedValue({ data: [] } as never);

    render(
      <MemoryRouter initialEntries={['/admin/dashboard']}>
        <OpsDashboardPage workspace="admin" />
      </MemoryRouter>
    );

    await waitFor(() => {
      expect(screen.getByText(/Không tải được biểu đồ doanh thu/i)).toBeInTheDocument();
      expect(screen.getByText(/Không tải được dữ liệu sản phẩm bán chạy/i)).toBeInTheDocument();
      expect(screen.getByText(/Tồn kho đang ổn định/i)).toBeInTheDocument();
    });
  });
});
