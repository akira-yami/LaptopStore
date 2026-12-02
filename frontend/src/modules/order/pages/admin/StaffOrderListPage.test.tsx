import { ToastProvider } from '@/components/ui';
import { paymentApi } from '@/modules/payment/api/paymentApi';
import { refundApi } from '@/modules/payment/api/refundApi';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { orderApi } from '../../api/orderApi';
import type { OrderSummary } from '../../types';
import { StaffOrderListPage } from './StaffOrderListPage';

vi.mock('../../api/orderApi', () => ({
  orderApi: {
    getAllForStaff: vi.fn(),
    getStaffOrderById: vi.fn(),
    updateStatus: vi.fn(),
  },
}));

vi.mock('@/modules/payment/api/paymentApi', () => ({
  paymentApi: {
    getByOrderIdsForStaff: vi.fn(),
    recordCodPayment: vi.fn(),
  },
}));

vi.mock('@/modules/payment/api/refundApi', () => ({
  refundApi: { list: vi.fn() },
}));

describe('StaffOrderListPage', () => {
  it.each([true, false])('giới hạn nút trả hàng theo quyền quản trị (%s) và yêu cầu chờ duyệt', async (admin) => {
    const order: OrderSummary = {
      id: 1, orderCode: 'ORD-RETURN', status: 'DELIVERED', totalItems: 1,
      totalAmount: 20000000, recipientName: 'Khách', createdAt: '2026-10-15T10:00:00Z',
    };
    vi.mocked(orderApi.getAllForStaff).mockResolvedValue({
      content: [order, { ...order, id: 2, orderCode: 'ORD-NO-REFUND' },
        { ...order, id: 3, orderCode: 'ORD-SHIPPING', status: 'SHIPPING' }],
      totalPages: 1, totalElements: 3, number: 0, size: 20,
    });
    vi.mocked(paymentApi.getByOrderIdsForStaff).mockResolvedValue([]);
    vi.mocked(refundApi.list).mockClear().mockResolvedValue({
      content: [{
        id: 9, orderId: 1, orderStatus: 'DELIVERED', amount: order.totalAmount, reason: 'Lỗi màn hình',
        status: 'PENDING', createdAt: order.createdAt, reviewedAt: null, reviewedByUserId: null, reviewNote: null,
        creditedToStoreCredit: false, evidenceIds: [],
      }],
      totalPages: 1, totalElements: 1, number: 0, size: 20,
    });

    render(<ToastProvider><MemoryRouter><StaffOrderListPage canReviewReturns={admin} /></MemoryRouter></ToastProvider>);

    const eligible = (await screen.findByText('#ORD-RETURN')).closest('tr')!;
    const noRefund = screen.getByText('#ORD-NO-REFUND').closest('tr')!;
    expect(within(noRefund).queryByRole('button', { name: 'Trả hàng' })).not.toBeInTheDocument();
    if (admin) {
      expect(refundApi.list).toHaveBeenCalledWith(0, 'PENDING', [1, 2, 3]);
      await userEvent.click(within(eligible).getByRole('button', { name: 'Trả hàng' }));
      expect(within(screen.getByRole('dialog')).getByText('Lỗi màn hình')).toBeInTheDocument();
    } else {
      expect(refundApi.list).not.toHaveBeenCalled();
      expect(within(eligible).queryByRole('button', { name: 'Trả hàng' })).not.toBeInTheDocument();
    }
  });

  it('ẩn nút chuyển trạng thái khi refundHold=true và cho phép admin mở modal duyệt hoàn tiền cho đơn chưa giao', async () => {
    const user = userEvent.setup();
    vi.mocked(orderApi.getAllForStaff).mockResolvedValue({
      content: [{
        id: 12,
        orderCode: 'ORD-HOLD',
        status: 'PACKING',
        totalItems: 1,
        totalAmount: 18000000,
        recipientName: 'Khách COD',
        createdAt: '2026-10-15T09:00:00Z',
        refundHold: true,
      }],
      totalElements: 1,
      totalPages: 1,
      number: 0,
      size: 20,
    });
    vi.mocked(paymentApi.getByOrderIdsForStaff).mockResolvedValue([{
      id: 90,
      orderId: 12,
      method: 'VNPAY',
      amount: 18000000,
      status: 'REFUNDED',
      createdAt: '2026-10-15T09:00:00Z',
      expiresAt: null,
    }]);
    vi.mocked(refundApi.list).mockResolvedValue({
      content: [{
        id: 21,
        orderId: 12,
        orderStatus: 'PACKING',
        amount: 18000000,
        reason: 'Đổi cấu hình',
        status: 'PENDING',
        createdAt: '2026-10-15T09:05:00Z',
        reviewedAt: null,
        reviewedByUserId: null,
        reviewNote: null,
        creditedToStoreCredit: false,
        evidenceIds: [],
      }],
      totalElements: 1,
      totalPages: 1,
      number: 0,
      size: 20,
    });

    render(<ToastProvider><MemoryRouter><StaffOrderListPage canReviewReturns /></MemoryRouter></ToastProvider>);

    const row = (await screen.findByText('#ORD-HOLD')).closest('tr')!;
    expect(row).toHaveTextContent('VNPay · Đã hoàn tiền');
    expect(row).toHaveTextContent('Chờ duyệt hoàn tiền');
    expect(within(row).queryByRole('button', { name: 'Đang giao' })).not.toBeInTheDocument();

    await user.click(within(row).getByRole('button', { name: 'Duyệt hoàn tiền' }));
    const dialog = within(screen.getByRole('dialog'));
    expect(dialog.getByText('Đổi cấu hình')).toBeInTheDocument();
    expect(dialog.getByRole('button', { name: 'Duyệt và hủy đơn' })).toBeInTheDocument();
  });

  it('chỉ hiển thị nút Thu tiền COD cho đơn DELIVERED có payment COD đang PENDING, ẩn với đơn VNPay hoặc COD đã thu', async () => {
    const user = userEvent.setup();
    vi.mocked(orderApi.getAllForStaff).mockResolvedValue({
      content: [
        {
          id: 1,
          orderCode: 'ORD-VNPAY',
          status: 'PENDING_PAYMENT',
          totalItems: 1,
          totalAmount: 20000000,
          recipientName: 'Khach Online',
          createdAt: '2026-10-15T10:00:00Z',
        },
        {
          id: 2,
          orderCode: 'ORD-COD',
          status: 'DELIVERED',
          totalItems: 1,
          totalAmount: 18000000,
          recipientName: 'Khach COD',
          createdAt: '2026-10-15T09:00:00Z',
        },
        {
          id: 3,
          orderCode: 'ORD-VNPAY-DONE',
          status: 'DELIVERED',
          totalItems: 1,
          totalAmount: 25000000,
          recipientName: 'Khach VNPay Da Giao',
          createdAt: '2026-10-15T08:00:00Z',
        },
      ],
      totalElements: 3,
      totalPages: 1,
      number: 0,
      size: 20,
    });
    vi.mocked(paymentApi.getByOrderIdsForStaff).mockResolvedValue([
      {
        id: 87,
        orderId: 1,
        method: 'VNPAY',
        amount: 20000000,
        status: 'PENDING',
        createdAt: '2026-10-15T10:00:00Z',
        expiresAt: '2026-10-15T10:15:00Z',
      },
      {
        id: 88,
        orderId: 2,
        method: 'COD',
        amount: 18000000,
        status: 'PENDING',
        createdAt: '2026-10-15T09:00:00Z',
        expiresAt: null,
      },
      {
        id: 89,
        orderId: 3,
        method: 'VNPAY',
        amount: 25000000,
        status: 'PAID',
        createdAt: '2026-10-15T08:00:00Z',
        expiresAt: null,
      },
    ]);
    vi.mocked(paymentApi.recordCodPayment).mockResolvedValue({
      id: 88,
      orderId: 2,
      method: 'COD',
      amount: 18000000,
      status: 'PAID',
      createdAt: '2026-10-15T09:00:00Z',
      expiresAt: null,
    });

    render(
      <ToastProvider>
        <MemoryRouter>
          <StaffOrderListPage />
        </MemoryRouter>
      </ToastProvider>
    );

    await screen.findByText('#ORD-VNPAY');

    // Không có nút chuyển sang "Đã xác nhận" trong hàng của đơn PENDING_PAYMENT
    const vnpayRow = screen.getByText('#ORD-VNPAY').closest('tr')!;
    expect(vnpayRow).not.toHaveTextContent('Đã xác nhận');
    expect(vnpayRow).toHaveTextContent('Đã hủy');

    // Đơn DELIVERED trả bằng VNPay đã PAID KHÔNG được có nút Thu tiền COD
    const vnpayDeliveredRow = screen.getByText('#ORD-VNPAY-DONE').closest('tr')!;
    expect(vnpayDeliveredRow).toHaveTextContent('VNPay · Đã thanh toán');
    expect(vnpayDeliveredRow).not.toHaveTextContent('Thu tiền COD');

    // Đơn DELIVERED COD PENDING có nút Thu tiền COD và gọi đúng API
    await user.click(screen.getByRole('button', { name: 'Thu tiền COD' }));
    await user.click(screen.getByRole('button', { name: 'Xác nhận đã thu tiền' }));

    await waitFor(() => {
      expect(paymentApi.recordCodPayment).toHaveBeenCalledWith({ orderId: 2 });
    });

    // Bấm chip lọc trạng thái "Đã giao" -> phải gửi status=DELIVERED lên server thay vì chỉ lọc client-side
    await user.click(screen.getByRole('button', { name: 'Đã giao' }));
    await waitFor(() => {
      expect(orderApi.getAllForStaff).toHaveBeenCalledWith(expect.objectContaining({
        page: 0,
        status: 'DELIVERED',
      }));
    });
  });

  it('cho phép bấm mã đơn hoặc nút Xem để mở chi tiết đơn đầy đủ kèm người thực hiện lịch sử trạng thái và breakdown giá', async () => {
    const user = userEvent.setup();
    vi.mocked(orderApi.getAllForStaff).mockResolvedValue({
      content: [{
        id: 77,
        orderCode: 'ORD-DETAIL-77',
        status: 'CONFIRMED',
        totalItems: 2,
        totalAmount: 48000000,
        recipientName: 'Trần Minh Quang',
        createdAt: '2026-10-15T10:00:00Z',
      }],
      totalElements: 1,
      totalPages: 1,
      number: 0,
      size: 20,
    });
    vi.mocked(paymentApi.getByOrderIdsForStaff).mockResolvedValue([{
      id: 5,
      orderId: 77,
      method: 'VNPAY',
      amount: 48000000,
      status: 'PAID',
      createdAt: '2026-10-15T10:00:00Z',
      expiresAt: null,
    }]);
    vi.mocked(orderApi.getStaffOrderById).mockResolvedValue({
      id: 77,
      userId: 42,
      orderCode: 'ORD-DETAIL-77',
      status: 'CONFIRMED',
      totalItems: 2,
      subtotal: 50000000,
      discountAmount: 2000000,
      shippingFee: 0,
      totalAmount: 48000000,
      recipientName: 'Trần Minh Quang',
      recipientPhone: '0901234567',
      shippingAddress: '123 Lê Lợi, Q.1, TP.HCM',
      couponCodeSnapshot: 'LAPTOP2M',
      paymentMethod: 'VNPAY',
      note: 'Giao giờ hành chính',
      items: [{
        id: 1,
        productId: 10,
        variantId: 100,
        productName: 'MacBook Pro 14 M5',
        variantName: '16GB - 1TB SSD',
        sku: 'MBP14-M5-16-1TB',
        unitPrice: 25000000,
        quantity: 2,
        lineTotal: 50000000,
      }],
      statusHistories: [{
        id: 9,
        fromStatus: 'PENDING_PAYMENT',
        toStatus: 'CONFIRMED',
        changedAt: '2026-10-15T10:05:00Z',
        changedBy: 99,
        changedByName: 'Admin Kiệt',
        note: 'VNPay xác nhận',
      }],
      createdAt: '2026-10-15T10:00:00Z',
      updatedAt: '2026-10-15T10:05:00Z',
    });

    render(<ToastProvider><MemoryRouter><StaffOrderListPage /></MemoryRouter></ToastProvider>);

    const codeBtn = await screen.findByRole('button', { name: /#ORD-DETAIL-77/i });
    await user.click(codeBtn);

    const dialog = await screen.findByRole('dialog', { name: /Đơn #ORD-DETAIL-77/i });
    expect(within(dialog).getByText(/LAPTOP2M/)).toBeInTheDocument();
    expect(within(dialog).getByText(/Admin Kiệt/)).toBeInTheDocument();
    expect(within(dialog).getByText(/Tạm tính/)).toBeInTheDocument();
    expect(within(dialog).getByText(/Đơn giá/)).toBeInTheDocument();
  });
});
