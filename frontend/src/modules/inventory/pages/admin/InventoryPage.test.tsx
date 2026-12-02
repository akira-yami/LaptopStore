import { ToastProvider } from '@/components/ui';
import { catalogApi } from '@/modules/catalog/api/catalogApi';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { inventoryApi } from '../../api/inventoryApi';
import { InventoryPage } from './InventoryPage';

vi.mock('@/app/providers/AuthProvider', () => ({
  useAuth: () => ({
    user: {
      id: 1,
      username: 'admin',
      roles: ['ROLE_ADMIN'],
    },
  }),
}));

vi.mock('@/modules/catalog/api/catalogApi', () => ({
  catalogApi: {
    getAllProducts: vi.fn(),
  },
}));

vi.mock('../../api/inventoryApi', () => ({
  inventoryApi: {
    getAllMovements: vi.fn(),
    getVariantHistory: vi.fn(),
    getLowStockVariants: vi.fn(),
    adjustStock: vi.fn(),
  },
}));

const productsFixture = [
  {
    id: 10,
    name: 'ThinkPad X1 Carbon',
    brandName: 'Lenovo',
    categoryName: 'Ultrabook',
    status: 'ACTIVE',
    images: [],
    variants: [
      {
        id: 201,
        sku: 'TP-X1-16-512',
        ram: '16GB',
        storage: '512GB',
        color: 'Đen',
        price: 35000000,
        quantity: 8,
        status: 'ACTIVE',
        active: true,
      },
    ],
  },
];

const renderPage = () => render(
  <MemoryRouter>
    <ToastProvider>
      <InventoryPage />
    </ToastProvider>
  </MemoryRouter>,
);

describe('InventoryPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(catalogApi.getAllProducts).mockResolvedValue(productsFixture as never);
    vi.mocked(inventoryApi.adjustStock).mockResolvedValue({ data: 'OK' } as never);
  });

  it('sinh idempotencyKey mới mỗi lần mở modal điều chỉnh và gửi kèm adjustStock', async () => {
    renderPage();

    const row = (await screen.findByText('TP-X1-16-512')).closest('tr')!;
    fireEvent.click(within(row).getByRole('button', { name: 'Điều chỉnh' }));

    const dialog1 = await screen.findByRole('dialog', { name: /Điều chỉnh tồn/i });
    fireEvent.change(within(dialog1).getByPlaceholderText(/Ví dụ: 5 hoặc -2/i), { target: { value: '3' } });
    fireEvent.change(within(dialog1).getByPlaceholderText(/Kiểm kê cuối tháng/i), { target: { value: 'Kiểm kê định kỳ' } });
    fireEvent.click(screen.getByRole('button', { name: 'Xác nhận điều chỉnh' }));

    await waitFor(() => {
      expect(inventoryApi.adjustStock).toHaveBeenCalledTimes(1);
    });
    const firstCallPayload = vi.mocked(inventoryApi.adjustStock).mock.calls[0][1];
    expect(firstCallPayload).toMatchObject({
      delta: 3,
      reason: 'Kiểm kê định kỳ',
    });
    expect(typeof firstCallPayload.idempotencyKey).toBe('string');
    expect(firstCallPayload.idempotencyKey.length).toBeGreaterThan(0);

    // Mở modal lần thứ hai phải sinh idempotencyKey mới
    const rowAfterReload = (await screen.findByText('TP-X1-16-512')).closest('tr')!;
    fireEvent.click(within(rowAfterReload).getByRole('button', { name: 'Điều chỉnh' }));

    const dialog2 = await screen.findByRole('dialog', { name: /Điều chỉnh tồn/i });
    fireEvent.change(within(dialog2).getByPlaceholderText(/Ví dụ: 5 hoặc -2/i), { target: { value: '-2' } });
    fireEvent.change(within(dialog2).getByPlaceholderText(/Kiểm kê cuối tháng/i), { target: { value: 'Xuất hủy hàng lỗi' } });
    fireEvent.click(screen.getByRole('button', { name: 'Xác nhận điều chỉnh' }));

    await waitFor(() => {
      expect(inventoryApi.adjustStock).toHaveBeenCalledTimes(2);
    });
    const secondCallPayload = vi.mocked(inventoryApi.adjustStock).mock.calls[1][1];
    expect(secondCallPayload).toMatchObject({
      delta: -2,
      reason: 'Xuất hủy hàng lỗi',
    });
    expect(typeof secondCallPayload.idempotencyKey).toBe('string');
    expect(secondCallPayload.idempotencyKey).not.toBe(firstCallPayload.idempotencyKey);
  });

  it('không gọi adjustStock khi dữ liệu nhập không hợp lệ', async () => {
    renderPage();

    const row = (await screen.findByText('TP-X1-16-512')).closest('tr')!;
    fireEvent.click(within(row).getByRole('button', { name: 'Điều chỉnh' }));

    const dialog = await screen.findByRole('dialog', { name: /Điều chỉnh tồn/i });
    fireEvent.change(within(dialog).getByPlaceholderText(/Ví dụ: 5 hoặc -2/i), { target: { value: '-20' } });
    fireEvent.change(within(dialog).getByPlaceholderText(/Kiểm kê cuối tháng/i), { target: { value: 'Kiểm kê âm kho' } });
    fireEvent.click(screen.getByRole('button', { name: 'Xác nhận điều chỉnh' }));

    expect(await screen.findByText('Điều chỉnh này làm tồn kho âm.')).toBeInTheDocument();
    expect(inventoryApi.adjustStock).not.toHaveBeenCalled();
  });

  it('hiển thị cột Người thực hiện trong modal lịch sử kho của từng SKU và link sang Lịch sử kho', async () => {
    vi.mocked(inventoryApi.getVariantHistory).mockResolvedValue({
      data: {
        content: [
          {
            id: 1,
            variantId: 201,
            sku: 'TP-X1-16-512',
            productName: 'ThinkPad X1 Carbon',
            variantName: '16GB - 512GB',
            type: 'IN',
            delta: 5,
            quantityBefore: 3,
            quantityAfter: 8,
            referenceType: 'MANUAL_ADJUSTMENT',
            referenceId: 'N/A',
            operationKey: 'adj-201-1',
            note: 'Kiểm kê quý 4',
            createdByUserId: 1,
            createdByName: 'Admin Kiệt',
            createdAt: '2026-10-15T10:00:00Z',
          },
        ],
        totalPages: 1,
        totalElements: 1,
        size: 20,
        number: 0,
      },
    } as never);

    renderPage();

    const row = (await screen.findByText('TP-X1-16-512')).closest('tr')!;
    expect(screen.getByRole('link', { name: /Lịch sử kho/i })).toHaveAttribute('href', '/inventory/movements');
    fireEvent.click(within(row).getByRole('button', { name: 'Lịch sử' }));

    const dialog = await screen.findByRole('dialog', { name: /Lịch sử kho/i });
    expect(await within(dialog).findByText('Admin Kiệt')).toBeInTheDocument();
    expect(within(dialog).getByText('Người thực hiện')).toBeInTheDocument();
  });

  it('hiển thị xem trước tồn kho sau điều chỉnh ngay khi nhập delta trong modal', async () => {
    renderPage();

    const row = (await screen.findByText('TP-X1-16-512')).closest('tr')!;
    fireEvent.click(within(row).getByRole('button', { name: 'Điều chỉnh' }));

    const dialog = await screen.findByRole('dialog', { name: /Điều chỉnh tồn/i });
    fireEvent.change(within(dialog).getByPlaceholderText(/Ví dụ: 5 hoặc -2/i), { target: { value: '5' } });
    expect(within(dialog).getByText(/Tồn sau điều chỉnh/i)).toBeInTheDocument();
    expect(within(dialog).getByText('8 → 13')).toBeInTheDocument();
  });
});
