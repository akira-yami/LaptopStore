import { ToastProvider } from '@/components/ui';
import { catalogApi } from '@/modules/catalog/api/catalogApi';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { purchaseOrderApi } from '../../api/purchaseOrderApi';
import { supplierApi } from '../../api/supplierApi';
import { PurchaseOrder } from '../../types';
import PurchaseOrderListPage from './PurchaseOrderListPage';

let mockRoles: string[] = ['ROLE_ADMIN'];

vi.mock('@/app/providers/AuthProvider', () => ({
  useAuth: () => ({
    user: {
      id: 1,
      username: 'tester',
      roles: mockRoles,
    },
  }),
}));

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

const renderPage = (initialEntry = '/admin/procurement') => render(
  <MemoryRouter initialEntries={[initialEntry]}>
    <ToastProvider>
      <PurchaseOrderListPage />
    </ToastProvider>
  </MemoryRouter>,
);

describe('PurchaseOrderListPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mockRoles = ['ROLE_ADMIN'];
    vi.mocked(purchaseOrderApi.getAllPurchaseOrders).mockResolvedValue(purchaseOrdersFixture);
    vi.mocked(supplierApi.getAllSuppliers).mockResolvedValue([supplier]);
    vi.mocked(catalogApi.getAllProducts).mockResolvedValue([]);
  });

  it('hiển thị trạng thái Đã đóng và nút Đóng phiếu chỉ cho phiếu PARTIALLY_RECEIVED (ADMIN)', async () => {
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

  it('STAFF được lập phiếu nhập và bấm Nhận hàng, nhưng ẩn Hủy / Đóng phiếu (ADMIN hậu kiểm)', async () => {
    mockRoles = ['ROLE_STAFF'];
    renderPage('/staff/procurement?new=1');

    const draftRow = (await screen.findByText('PN-10')).closest('tr')!;
    expect(screen.getByRole('button', { name: /Lập phiếu nhập/i })).toBeInTheDocument();
    expect(await screen.findByRole('dialog', { name: /Lập phiếu nhập/i })).toBeInTheDocument();

    expect(within(draftRow).getByRole('button', { name: 'Nhận hàng' })).toBeInTheDocument();
    expect(within(draftRow).queryByRole('button', { name: 'Hủy' })).not.toBeInTheDocument();

    const partialRow = screen.getByText('PN-11').closest('tr')!;
    expect(within(partialRow).getByRole('button', { name: 'Nhận hàng' })).toBeInTheDocument();
    expect(within(partialRow).queryByRole('button', { name: 'Đóng phiếu' })).not.toBeInTheDocument();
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

  it('định dạng dấu chấm cho Đơn giá nhập, hiển thị tổng tiền dự kiến và gửi số nguyên khi tạo phiếu', async () => {
    vi.mocked(catalogApi.getAllProducts).mockResolvedValue([
      {
        id: 10,
        name: 'MacBook Pro 14',
        brandName: 'Apple',
        categoryName: 'Đồ họa',
        status: 'ACTIVE',
        variants: [
          {
            id: 501,
            sku: 'APP-MBP14-16G-512G-A1B2',
            ram: '16GB',
            storage: '512GB SSD',
            color: 'Bạc',
            price: 45000000,
            quantity: 2,
            status: 'ACTIVE',
            active: true,
          },
        ],
      } as never,
    ]);
    vi.mocked(purchaseOrderApi.createPurchaseOrder).mockResolvedValue(purchaseOrdersFixture[0]);

    renderPage();

    fireEvent.click(await screen.findByRole('button', { name: /Lập phiếu nhập/i }));
    const dialog = await screen.findByRole('dialog', { name: /Lập phiếu nhập/i });

    fireEvent.change(within(dialog).getByLabelText(/Nhà cung cấp/i), { target: { value: '1' } });
    fireEvent.change(within(dialog).getByLabelText(/Sản phẩm \/ SKU/i), { target: { value: '501' } });

    const qtyInput = within(dialog).getByLabelText(/^Số lượng/i);
    const costInput = within(dialog).getByLabelText(/Đơn giá nhập/i);
    expect(costInput).toHaveValue('36.000.000');

    fireEvent.change(qtyInput, { target: { value: '5' } });
    fireEvent.change(costInput, { target: { value: '20000000' } });
    expect(costInput).toHaveValue('20.000.000');
    expect(within(dialog).getByText(/100\.000\.000/)).toBeInTheDocument();

    fireEvent.click(within(dialog).getByRole('button', { name: /Tạo phiếu nháp/i }));

    await waitFor(() => {
      expect(purchaseOrderApi.createPurchaseOrder).toHaveBeenCalledWith(
        expect.objectContaining({
          supplierId: 1,
          items: [{ variantId: 501, quantity: 5, unitCost: 20000000 }],
        })
      );
    });
  });
});
