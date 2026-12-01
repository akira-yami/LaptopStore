import { ToastProvider } from '@/components/ui';
import { catalogApi } from '@/modules/catalog/api/catalogApi';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { purchaseOrderApi } from '../../api/purchaseOrderApi';
import { supplierApi } from '../../api/supplierApi';
import { PurchaseOrder } from '../../types';
import PurchaseOrderListPage from './PurchaseOrderListPage';

vi.mock('../../api/purchaseOrderApi', () => ({
  purchaseOrderApi: {
    getAllPurchaseOrders: vi.fn(),
    getPurchaseOrderById: vi.fn(),
    createPurchaseOrder: vi.fn(),
    receivePurchaseOrder: vi.fn(),
    cancelPurchaseOrder: vi.fn(),
    closePurchaseOrder: vi.fn(),
  },
}));

vi.mock('../../api/supplierApi', () => ({
  supplierApi: {
    getAllSuppliers: vi.fn(),
  },
}));

vi.mock('@/modules/catalog/api/catalogApi', () => ({
  catalogApi: {
    getAllProducts: vi.fn(),
  },
}));

const supplier = {
  id: 1,
  name: 'ASUS Việt Nam',
  phone: '0901234567',
  email: 'ncc@asus.vn',
  address: 'HCM',
  status: 'ACTIVE',
};

const purchaseOrdersFixture: PurchaseOrder[] = [
  {
    id: 10,
    supplier,
    createdByUserId: 1,
    status: 'DRAFT',
    createdAt: '2026-10-01T08:00:00Z',
    items: [{ id: 1, variantId: 101, quantity: 5, receivedQuantity: 0, unitCost: 20000000 }],
  },
  {
    id: 11,
    supplier,
    createdByUserId: 1,
    status: 'PARTIALLY_RECEIVED',
    createdAt: '2026-10-02T08:00:00Z',
    items: [{ id: 2, variantId: 101, quantity: 10, receivedQuantity: 4, unitCost: 20000000 }],
  },
  {
    id: 12,
    supplier,
    createdByUserId: 1,
    status: 'CLOSED',
    createdAt: '2026-10-03T08:00:00Z',
    items: [{ id: 3, variantId: 101, quantity: 10, receivedQuantity: 6, unitCost: 20000000 }],
  },
];

const renderPage = () => render(
  <MemoryRouter>
    <ToastProvider>
      <PurchaseOrderListPage />
    </ToastProvider>
  </MemoryRouter>,
);

describe('PurchaseOrderListPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(purchaseOrderApi.getAllPurchaseOrders).mockResolvedValue(purchaseOrdersFixture);
    vi.mocked(supplierApi.getAllSuppliers).mockResolvedValue([supplier]);
    vi.mocked(catalogApi.getAllProducts).mockResolvedValue([]);
  });

  it('hiển thị trạng thái Đã đóng và nút Đóng phiếu chỉ cho phiếu PARTIALLY_RECEIVED', async () => {
    renderPage();

    const draftRow = (await screen.findByText('PN-10')).closest('tr')!;
    expect(within(draftRow).getByRole('button', { name: 'Nhận hàng' })).toBeInTheDocument();
    expect(within(draftRow).getByRole('button', { name: 'Hủy' })).toBeInTheDocument();
    expect(within(draftRow).queryByRole('button', { name: 'Đóng phiếu' })).not.toBeInTheDocument();

    const partialRow = screen.getByText('PN-11').closest('tr')!;
    expect(within(partialRow).getByText('Nhận một phần')).toBeInTheDocument();
    expect(within(partialRow).getByRole('button', { name: 'Nhận hàng' })).toBeInTheDocument();
    expect(within(partialRow).getByRole('button', { name: 'Đóng phiếu' })).toBeInTheDocument();
    expect(within(partialRow).queryByRole('button', { name: 'Hủy' })).not.toBeInTheDocument();

    const closedRow = screen.getByText('PN-12').closest('tr')!;
    expect(within(closedRow).getByText('Đã đóng')).toBeInTheDocument();
    expect(within(closedRow).queryByRole('button', { name: 'Nhận hàng' })).not.toBeInTheDocument();
    expect(within(closedRow).queryByRole('button', { name: 'Đóng phiếu' })).not.toBeInTheDocument();
  });

  it('mở modal xác nhận và gọi closePurchaseOrder khi bấm Đóng phiếu', async () => {
    vi.mocked(purchaseOrderApi.closePurchaseOrder).mockResolvedValue({
      ...purchaseOrdersFixture[1],
      status: 'CLOSED',
    });

    renderPage();

    const partialRow = (await screen.findByText('PN-11')).closest('tr')!;
    fireEvent.click(within(partialRow).getByRole('button', { name: 'Đóng phiếu' }));

    const dialog = await screen.findByRole('dialog', { name: /Đóng phiếu PN-11/i });
    fireEvent.click(within(dialog).getByRole('button', { name: /Xác nhận|Đóng phiếu/i }));

    await waitFor(() => {
      expect(purchaseOrderApi.closePurchaseOrder).toHaveBeenCalledWith(11);
      expect(purchaseOrderApi.getAllPurchaseOrders).toHaveBeenCalledTimes(2);
    });
  });

  it('hiển thị thông báo lỗi khi closePurchaseOrder thất bại', async () => {
    vi.mocked(purchaseOrderApi.closePurchaseOrder).mockRejectedValue({
      response: { data: { message: 'Không thể đóng phiếu lúc này' } },
    });

    renderPage();

    const partialRow = (await screen.findByText('PN-11')).closest('tr')!;
    fireEvent.click(within(partialRow).getByRole('button', { name: 'Đóng phiếu' }));

    const dialog = await screen.findByRole('dialog', { name: /Đóng phiếu PN-11/i });
    fireEvent.click(within(dialog).getByRole('button', { name: /Xác nhận|Đóng phiếu/i }));

    await waitFor(() => {
      expect(screen.getByText('Không thể đóng phiếu lúc này')).toBeInTheDocument();
    });
  });
});
