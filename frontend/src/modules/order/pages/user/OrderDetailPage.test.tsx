import { formatDateTime, ToastProvider } from '@/components/ui';
import { paymentApi } from '@/modules/payment/api/paymentApi';
import { refundApi } from '@/modules/payment/api/refundApi';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { orderApi } from '../../api/orderApi';
import { OrderDetail } from '../../types';
import { OrderDetailPage } from './OrderDetailPage';

vi.mock('@/modules/cart/hooks/useSkuProducts', () => ({
  useSkuProducts: () => ({}),
}));

vi.mock('@/modules/user/components/AccountLayout', () => ({
  AccountLayout: ({ title, actions, children }: { title: string; actions?: React.ReactNode; children: React.ReactNode }) => (
    <div>
      <h1>{title}</h1>
      <div>{actions}</div>
      {children}
    </div>
  ),
}));

vi.mock('../../api/orderApi', () => ({
  orderApi: {
    getMineById: vi.fn(),
    cancelOrder: vi.fn(),
  },
}));

vi.mock('@/modules/payment/api/paymentApi', () => ({
  paymentApi: {
    getByOrder: vi.fn(),
    startPayment: vi.fn(),
    createVnpaySession: vi.fn(),
  },
}));

vi.mock('@/modules/payment/api/refundApi', () => ({
  refundApi: {
    getLatest: vi.fn(),
    submit: vi.fn(),
    getEvidence: vi.fn(),
  },
}));

const sampleOrder = (status: OrderDetail['status']): OrderDetail => ({
  id: 10,
  userId: 42,
  orderCode: 'ORD-10',
  status,
  totalItems: 1,
  subtotal: 25000000,
  discountAmount: 0,
  shippingFee: 0,
  totalAmount: 25000000,
  recipientName: 'Nguyen Van A',
  recipientPhone: '0901234567',
  shippingAddress: '123 Nguyen Trai, Q5, TP.HCM',
  couponCodeSnapshot: null,
  createdAt: '2026-10-15T10:00:00Z',
  updatedAt: '2026-10-15T10:05:00Z',
  items: [
    {
      id: 77,
      productId: 5,
      variantId: 9,
      productName: 'ThinkPad X1 Carbon',
      variantName: '16GB / 512GB',
      sku: 'TP-X1',
      unitPrice: 25000000,
      quantity: 1,
      lineTotal: 25000000,
    },
  ],
  statusHistories: [],
});

const renderDetail = () =>
  render(
    <ToastProvider>
      <MemoryRouter initialEntries={['/orders/10']}>
        <Routes>
          <Route path="/orders/:orderId" element={<OrderDetailPage />} />
        </Routes>
      </MemoryRouter>
    </ToastProvider>
  );

describe('OrderDetailPage', () => {
  beforeEach(() => {
    vi.mocked(paymentApi.getByOrder).mockRejectedValue(new Error('404'));
    vi.mocked(refundApi.getLatest).mockResolvedValue(null);
  });

  it('hiển thị cập nhật Đã giao khi chỉ bước xác nhận có ghi chú', async () => {
    const deliveredAt = '2026-10-15T10:04:00Z';
    const paymentNote = 'Thanh toán trực tuyến VNPay thành công';
    vi.mocked(orderApi.getMineById).mockResolvedValue({
      ...sampleOrder('DELIVERED'),
      statusHistories: [
        { id: 2, fromStatus: 'SHIPPING', toStatus: 'DELIVERED', changedAt: deliveredAt, changedBy: 2, note: null },
        { id: 1, fromStatus: 'PENDING_PAYMENT', toStatus: 'CONFIRMED', changedAt: '2026-10-15T10:02:00Z', changedBy: null, note: paymentNote },
      ],
    });

    renderDetail();

    const latest = await screen.findByText('Cập nhật gần nhất');
    expect(latest.nextElementSibling).toHaveTextContent(`Đã giao · ${formatDateTime(deliveredAt)}`);
    expect(latest.nextElementSibling).not.toHaveTextContent(paymentNote);
    const previousNotes = screen.getByText('Ghi chú trước đó').closest('details');
    expect(previousNotes).not.toHaveAttribute('open');
    await userEvent.click(screen.getByText('Ghi chú trước đó'));
    expect(previousNotes).toHaveAttribute('open');
    expect(previousNotes).toHaveTextContent(paymentNote);
  });

  it('gửi lý do và ảnh minh chứng khi đơn đã thanh toán', async () => {
    const user = userEvent.setup();
    vi.mocked(orderApi.getMineById).mockResolvedValue(sampleOrder('CONFIRMED'));
    vi.mocked(paymentApi.getByOrder).mockResolvedValue({
      id: 50, orderId: 10, method: 'VNPAY', amount: 25000000, status: 'PAID',
      createdAt: '2026-10-15T10:00:00Z', expiresAt: null,
    });
    vi.mocked(refundApi.getLatest).mockResolvedValue(null);
    vi.mocked(refundApi.submit).mockResolvedValue({
      id: 9, orderId: 10, orderStatus: 'CONFIRMED', amount: 25000000, reason: 'Máy bị lỗi', status: 'PENDING',
      createdAt: '2026-10-15T11:00:00Z', reviewedAt: null, reviewedByUserId: null, reviewNote: null,
      creditedToStoreCredit: false, evidenceIds: [5],
    });
    vi.mocked(refundApi.getEvidence).mockRejectedValue(new Error('Không tải được ảnh'));
    renderDetail();

    await user.click(await screen.findByRole('button', { name: 'Yêu cầu hoàn tiền' }));
    expect(screen.getByText(/nếu đơn đã thanh toán/i)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Gửi yêu cầu hoàn tiền' })).toBeDisabled();
    await user.type(screen.getByLabelText('Lý do hoàn tiền'), 'Máy bị lỗi');
    const proof = new File(['proof'], 'minh-chung.png', { type: 'image/png' });
    await user.upload(screen.getByLabelText('Ảnh minh chứng (tùy chọn)'), proof);
    expect(screen.getByText('minh-chung.png')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Gửi yêu cầu hoàn tiền' }));

    expect(await screen.findByText('Chờ duyệt')).toBeInTheDocument();
    expect(screen.getByLabelText('Cây trạng thái đơn hàng')).toHaveTextContent('Chờ duyệt hoàn tiền');
    expect(screen.queryByRole('button', { name: 'Yêu cầu hoàn tiền' })).not.toBeInTheDocument();
    expect(refundApi.submit).toHaveBeenCalledWith(10, 'Máy bị lỗi', [proof]);
    expect(refundApi.getEvidence).toHaveBeenCalledWith(9, 5, 'me');
  });

  it.each(['CONFIRMED', 'PACKING'] as const)(
    'hiển thị nút Hủy đơn (không phải hoàn tiền) ở trạng thái %s với đơn COD chưa thu tiền',
    async (status) => {
      vi.mocked(orderApi.getMineById).mockResolvedValue({ ...sampleOrder(status), paymentMethod: 'COD' });
      vi.mocked(paymentApi.getByOrder).mockResolvedValue({
        id: 51, orderId: 10, method: 'COD', amount: 25000000, status: 'PENDING',
        createdAt: '2026-10-15T10:00:00Z', expiresAt: null, collectedAt: null,
      });

      renderDetail();

      expect(await screen.findByRole('button', { name: 'Hủy đơn' })).toBeInTheDocument();
      expect(screen.queryByRole('button', { name: 'Yêu cầu hoàn tiền' })).not.toBeInTheDocument();
    },
  );

  it.each(['CONFIRMED', 'PACKING'] as const)(
    'hiển thị nút Yêu cầu hoàn tiền ở trạng thái %s với đơn COD đã thu tiền',
    async (status) => {
      vi.mocked(orderApi.getMineById).mockResolvedValue({ ...sampleOrder(status), paymentMethod: 'COD' });
      vi.mocked(paymentApi.getByOrder).mockResolvedValue({
        id: 51, orderId: 10, method: 'COD', amount: 25000000, status: 'PAID',
        createdAt: '2026-10-15T10:00:00Z', expiresAt: null, collectedAt: '2026-10-16T08:00:00Z',
      });

      renderDetail();

      expect(await screen.findByRole('button', { name: 'Yêu cầu hoàn tiền' })).toBeInTheDocument();
      expect(screen.queryByRole('button', { name: 'Hủy đơn' })).not.toBeInTheDocument();
    },
  );

  it.each(['CREATED', 'PENDING_PAYMENT', 'WAITING_CONFIRMATION', 'SHIPPING', 'DELIVERY_FAILED', 'DELIVERED'] as const)(
    'ẩn form yêu cầu hoàn tiền ở trạng thái %s ngay cả khi đã thanh toán',
    async (status) => {
      vi.mocked(orderApi.getMineById).mockResolvedValue(sampleOrder(status));
      vi.mocked(paymentApi.getByOrder).mockResolvedValue({
        id: 52, orderId: 10, method: 'VNPAY', amount: 25000000, status: 'PAID',
        createdAt: '2026-10-15T10:00:00Z', expiresAt: null,
      });

      renderDetail();

      await screen.findByText('Hành trình đơn hàng');
      expect(screen.queryByRole('button', { name: 'Yêu cầu hoàn tiền' })).not.toBeInTheDocument();
      await waitFor(() => expect(screen.queryByRole('heading', { name: 'Hoàn tiền' })).not.toBeInTheDocument());
    },
  );

  it.each(['COD', 'VNPAY', 'STORE_CREDIT'] as const)(
    'cho xem yêu cầu cũ nhưng chặn gửi lại sau khi đã giao đơn %s',
    async (paymentMethod) => {
      vi.mocked(orderApi.getMineById).mockResolvedValue({ ...sampleOrder('DELIVERED'), paymentMethod });
      vi.mocked(refundApi.getLatest).mockResolvedValue({
        id: 9, orderId: 10, orderStatus: 'DELIVERED', amount: 25000000, reason: 'Đổi ý trước khi giao', status: 'REJECTED',
        createdAt: '2026-10-15T10:03:00Z', reviewedAt: '2026-10-15T10:04:00Z', reviewedByUserId: 1,
        reviewNote: 'Không đủ điều kiện', creditedToStoreCredit: false, evidenceIds: [],
      });

      renderDetail();

      expect(await screen.findByText('Không đủ điều kiện', { exact: false })).toBeInTheDocument();
      expect(screen.queryByRole('button', { name: 'Gửi yêu cầu mới' })).not.toBeInTheDocument();
      expect(screen.queryByRole('button', { name: 'Yêu cầu hoàn tiền' })).not.toBeInTheDocument();
    },
  );

  it.each(['PENDING_PAYMENT', 'WAITING_CONFIRMATION'] as const)(
    'cho phép khách hủy trực tiếp đơn ở %s mà không cần lý do',
    async (status) => {
      const user = userEvent.setup();
      const order: OrderDetail = { ...sampleOrder(status), paymentMethod: 'COD' };
      vi.mocked(orderApi.getMineById).mockResolvedValue(order);
      vi.mocked(orderApi.cancelOrder).mockResolvedValue({ ...order, status: 'CANCELLED' });

      renderDetail();

      const cancelBtn = await screen.findByRole('button', { name: 'Hủy đơn hàng' });
      await user.click(cancelBtn);
      const confirmBtn = screen.getByRole('button', { name: 'Xác nhận hủy đơn' });
      expect(confirmBtn).toBeEnabled();
      await user.click(confirmBtn);

      await waitFor(() => {
        expect(orderApi.cancelOrder).toHaveBeenCalledWith(10, undefined);
        expect(screen.getAllByText('Đã hủy').length).toBeGreaterThan(0);
      });
    },
  );

  it.each([
    ['CONFIRMED', 'COD'],
    ['PACKING', 'COD'],
    ['SHIPPING', 'COD'],
    ['DELIVERY_FAILED', 'COD'],
    ['DELIVERED', 'COD'],
    ['SHIPPING', 'VNPAY'],
    ['PACKING', 'VNPAY'],
  ] as const)('ẩn nút hủy đơn trực tiếp ở %s với %s', async (status, paymentMethod) => {
    vi.mocked(orderApi.getMineById).mockResolvedValue({ ...sampleOrder(status), paymentMethod });

    renderDetail();

    await screen.findByText('Hành trình đơn hàng');
    expect(screen.queryByRole('button', { name: /hủy đơn hàng/i })).not.toBeInTheDocument();
  });

  it('hiển thị thông báo refundHold và ẩn nút hủy trực tiếp khi đơn đang giữ hoàn tiền', async () => {
    vi.mocked(orderApi.getMineById).mockResolvedValue({
      ...sampleOrder('WAITING_CONFIRMATION'),
      refundHold: true,
    });

    renderDetail();

    expect(await screen.findByText('Đơn hàng đang chờ duyệt yêu cầu hoàn tiền')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /hủy đơn hàng/i })).not.toBeInTheDocument();
  });

  it('hiển thị badge Đã hoàn tiền khi payment có trạng thái REFUNDED', async () => {
    vi.mocked(orderApi.getMineById).mockResolvedValue(sampleOrder('CANCELLED'));
    vi.mocked(paymentApi.getByOrder).mockResolvedValue({
      id: 50, orderId: 10, method: 'VNPAY', amount: 25000000, status: 'REFUNDED',
      createdAt: '2026-10-15T10:00:00Z', expiresAt: null,
    });

    renderDetail();

    expect(await screen.findByText('Đã hoàn tiền')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Yêu cầu hoàn tiền' })).not.toBeInTheDocument();
  });

  it('hiển thị ghi chú giao hàng và ghi chú lịch sử trạng thái, đồng thời nạp lại payment sau khi hủy đơn', async () => {
    const user = userEvent.setup();
    const initialOrder = {
      ...sampleOrder('PENDING_PAYMENT'),
      note: 'Giao giờ hành chính, gọi trước 15 phút',
      statusHistories: [
        {
          id: 1,
          fromStatus: null,
          toStatus: 'PENDING_PAYMENT' as const,
          changedAt: '2026-10-15T10:00:00Z',
          changedBy: 42,
          note: 'Khởi tạo đơn online',
        },
      ],
    };
    const cancelledOrder = {
      ...initialOrder,
      status: 'CANCELLED' as const,
      statusHistories: [
        {
          id: 2,
          fromStatus: 'PENDING_PAYMENT' as const,
          toStatus: 'CANCELLED' as const,
          changedAt: '2026-10-15T10:05:00Z',
          changedBy: 42,
          note: 'Đổi cấu hình khác',
        },
        ...initialOrder.statusHistories,
      ],
    };
    vi.mocked(orderApi.getMineById).mockResolvedValue(initialOrder);
    vi.mocked(orderApi.cancelOrder).mockResolvedValue(cancelledOrder);
    vi.mocked(paymentApi.getByOrder)
      .mockResolvedValueOnce({
        id: 50,
        orderId: 10,
        method: 'VNPAY',
        amount: 25000000,
        status: 'PENDING',
        createdAt: '2026-10-15T10:00:00Z',
        expiresAt: '2026-10-15T10:15:00Z',
      })
      .mockResolvedValueOnce({
        id: 50,
        orderId: 10,
        method: 'VNPAY',
        amount: 25000000,
        status: 'CANCELLED',
        createdAt: '2026-10-15T10:00:00Z',
        expiresAt: '2026-10-15T10:15:00Z',
      });

    renderDetail();

    expect(await screen.findByText(/Giao giờ hành chính, gọi trước 15 phút/i)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Hủy đơn hàng' }));
    await user.type(screen.getByPlaceholderText(/Đổi cấu hình/i), 'Đổi cấu hình khác');
    await user.click(screen.getByRole('button', { name: 'Xác nhận hủy đơn' }));

    await waitFor(() => {
      expect(screen.getByText('Đã hủy thanh toán')).toBeInTheDocument();
      expect(screen.getAllByText(/Đổi cấu hình khác/i).length).toBeGreaterThan(0);
    });
  });

  it('hiển thị nút Thanh toán VNPay khi đơn đang PENDING_PAYMENT', async () => {
    const user = userEvent.setup();
    const assignSpy = vi.fn();
    Object.defineProperty(window, 'location', {
      value: { ...window.location, assign: assignSpy },
      writable: true,
    });

    vi.mocked(orderApi.getMineById).mockResolvedValue(sampleOrder('PENDING_PAYMENT'));
    vi.mocked(paymentApi.startPayment).mockResolvedValue({
      id: 50,
      orderId: 10,
      method: 'VNPAY',
      amount: 25000000,
      status: 'PENDING',
      createdAt: '2026-10-15T10:00:00Z',
      expiresAt: '2026-10-15T10:15:00Z',
    });
    vi.mocked(paymentApi.createVnpaySession).mockResolvedValue({
      paymentId: 50,
      paymentUrl: 'https://sandbox.vnpayment.vn/pay?test=1',
      expiresAt: '2026-10-15T10:15:00Z',
    });

    renderDetail();

    const payBtn = await screen.findByRole('button', { name: 'Thanh toán VNPay' });
    expect(screen.queryByRole('button', { name: 'Yêu cầu hoàn tiền' })).not.toBeInTheDocument();
    await user.click(payBtn);

    await waitFor(() => {
      expect(paymentApi.startPayment).toHaveBeenCalledWith({ orderId: 10, method: 'VNPAY' });
      expect(paymentApi.createVnpaySession).toHaveBeenCalledWith(50);
      expect(assignSpy).toHaveBeenCalledWith('https://sandbox.vnpayment.vn/pay?test=1');
    });
    expect(screen.getByRole('button', { name: 'Đang mở VNPay...' })).toBeDisabled();
    const tree = screen.getByLabelText('Cây trạng thái đơn hàng');
    expect(tree).toHaveTextContent('Chờ thanh toán');
    expect(tree).not.toHaveTextContent('Chờ xác nhận');
  });

  it('chặn bấm spam nút Thanh toán VNPay nhiều lần liên tiếp', async () => {
    const user = userEvent.setup();
    let resolveSession!: (val: { paymentId: number; paymentUrl: string; expiresAt: string }) => void;
    vi.mocked(orderApi.getMineById).mockResolvedValue({ ...sampleOrder('PENDING_PAYMENT'), paymentMethod: 'VNPAY' });
    vi.mocked(paymentApi.getByOrder).mockResolvedValue({
      id: 50,
      orderId: 10,
      method: 'VNPAY',
      amount: 25000000,
      status: 'PENDING',
      createdAt: '2026-10-15T10:00:00Z',
      expiresAt: '2026-10-15T10:15:00Z',
    });
    vi.mocked(paymentApi.createVnpaySession).mockImplementation(
      () => new Promise((resolve) => { resolveSession = resolve; }),
    );
    Object.defineProperty(window, 'location', {
      value: { ...window.location, assign: vi.fn() },
      writable: true,
    });

    renderDetail();
    const payBtn = await screen.findByRole('button', { name: 'Thanh toán VNPay' });
    await user.click(payBtn);
    await user.click(payBtn);

    expect(paymentApi.createVnpaySession).toHaveBeenCalledTimes(1);
    resolveSession({
      paymentId: 50,
      paymentUrl: 'https://sandbox.vnpayment.vn/pay?test=2',
      expiresAt: '2026-10-15T10:15:00Z',
    });
    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'Đang mở VNPay...' })).toBeDisabled();
    });
  });

  it('hiển thị link Viết đánh giá cho từng dòng hàng khi đơn đã DELIVERED', async () => {
    vi.mocked(orderApi.getMineById).mockResolvedValue(sampleOrder('DELIVERED'));

    renderDetail();

    const reviewLink = await screen.findByRole('link', { name: /Viết đánh giá/i });
    expect(reviewLink).toHaveAttribute('href', '/me/order-items/77/review');
    expect(screen.queryByRole('button', { name: 'Hủy đơn hàng' })).not.toBeInTheDocument();
  });

  it('ẩn nút Thanh toán VNPay và hiển thị xác nhận đã thanh toán khi đơn VNPay đã CONFIRMED & PAID', async () => {
    vi.mocked(orderApi.getMineById).mockResolvedValue({ ...sampleOrder('CONFIRMED'), paymentMethod: 'VNPAY' });
    vi.mocked(paymentApi.getByOrder).mockResolvedValue({
      id: 50,
      orderId: 10,
      method: 'VNPAY',
      amount: 25000000,
      status: 'PAID',
      createdAt: '2026-10-15T10:00:00Z',
      expiresAt: null,
    });

    renderDetail();

    expect(await screen.findByText(/Đã thanh toán qua VNPay/i)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Thanh toán VNPay' })).not.toBeInTheDocument();
    expect(screen.queryByText(/Đơn hàng đang chờ thanh toán online qua VNPay/i)).not.toBeInTheDocument();
  });
});
