import { ToastProvider } from '@/components/ui';
import { cartApi } from '@/modules/cart/api/cartApi';
import { paymentApi } from '@/modules/payment/api/paymentApi';
import { storeCreditApi } from '@/modules/payment/api/storeCreditApi';
import { userApi } from '@/modules/user/api/userApi';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { orderApi } from '../../api/orderApi';
import { CheckoutPage } from './CheckoutPage';

const refreshCartMock = vi.fn().mockResolvedValue(undefined);
const navigateMock = vi.fn();

vi.mock('react-router-dom', async () => {
  const actual = await vi.importActual<typeof import('react-router-dom')>('react-router-dom');
  return {
    ...actual,
    useNavigate: () => navigateMock,
  };
});

vi.mock('@/app/providers/CartProvider', () => ({
  useCart: () => ({ refresh: refreshCartMock }),
}));

vi.mock('@/modules/cart/hooks/useSkuProducts', () => ({
  useSkuProducts: () => ({}),
}));

vi.mock('@/modules/cart/api/cartApi', () => ({
  cartApi: {
    get: vi.fn(),
  },
}));

vi.mock('@/modules/user/api/userApi', () => ({
  userApi: {
    getAddresses: vi.fn(),
    getAvailableCoupons: vi.fn().mockResolvedValue([]),
  },
}));

vi.mock('../../api/orderApi', () => ({
  orderApi: {
    previewCheckout: vi.fn(),
    createOrder: vi.fn(),
  },
}));

vi.mock('@/modules/payment/api/paymentApi', () => ({
  paymentApi: {
    startPayment: vi.fn(),
    createVnpaySession: vi.fn(),
  },
}));

vi.mock('@/modules/payment/api/storeCreditApi', () => ({
  storeCreditApi: { getWallet: vi.fn() },
}));

describe('CheckoutPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(userApi.getAvailableCoupons).mockResolvedValue([]);
    vi.mocked(storeCreditApi.getWallet).mockResolvedValue({ balance: 0, entries: [] });
    vi.mocked(cartApi.get).mockResolvedValue({
      id: 1,
      totalItems: 1,
      totalAmount: 20000000,
      items: [
        {
          cartItemId: 11,
          variantId: 7,
          productName: 'MacBook Air M3',
          sku: 'MBA-M3',
          variantName: '16GB / 512GB',
          quantity: 1,
          unitPrice: 20000000,
          lineTotal: 20000000,
        },
      ],
    });
    vi.mocked(userApi.getAddresses).mockResolvedValue([
      {
        id: 15,
        userId: 42,
        recipientName: 'Phan Anh Khang',
        phone: '0901234567',
        street: '123 Nguyen Trai',
        ward: 'P2',
        district: 'Q5',
        city: 'TP.HCM',
        isDefault: true,
        createdAt: '2026-10-01T00:00:00Z',
      },
    ]);
  });

  it('thanh toán trực tiếp bằng StoreCredit khi số dư đủ', async () => {
    const user = userEvent.setup();
    vi.mocked(storeCreditApi.getWallet).mockResolvedValue({ balance: 20000000, entries: [] });
    vi.mocked(paymentApi.startPayment).mockClear();
    vi.mocked(orderApi.createOrder).mockResolvedValue({
      id: 126, userId: 42, orderCode: 'ORD-126', status: 'CONFIRMED', paymentMethod: 'STORE_CREDIT',
      totalItems: 1, subtotal: 20000000, discountAmount: 0, shippingFee: 0, totalAmount: 20000000,
      recipientName: 'Phan Anh Khang', recipientPhone: '0901234567', shippingAddress: '123 Nguyen Trai',
      couponCodeSnapshot: null, items: [], statusHistories: [],
      createdAt: '2026-10-15T10:00:00Z', updatedAt: '2026-10-15T10:00:00Z',
    });
    render(<ToastProvider><MemoryRouter><CheckoutPage /></MemoryRouter></ToastProvider>);

    await user.click(await screen.findByRole('radio', { name: /StoreCredit/ }));
    await user.click(screen.getByRole('button', { name: /Đặt hàng/i }));

    await waitFor(() => expect(navigateMock).toHaveBeenCalledWith('/orders/126'));
    expect(orderApi.createOrder).toHaveBeenCalledWith(
      expect.objectContaining({ paymentMethod: 'STORE_CREDIT' }), expect.any(String),
    );
    expect(paymentApi.startPayment).not.toHaveBeenCalled();
  });

  it('hiển thị số dư thiếu và vô hiệu hóa lựa chọn StoreCredit', async () => {
    vi.mocked(storeCreditApi.getWallet).mockResolvedValue({ balance: 15000000, entries: [] });
    render(<ToastProvider><MemoryRouter><CheckoutPage /></MemoryRouter></ToastProvider>);

    expect(await screen.findByText(/Chưa đủ để thanh toán/)).toBeInTheDocument();
    expect(screen.getByRole('radio', { name: /StoreCredit/ })).toBeDisabled();
  });

  it('khởi tạo payment COD và điều hướng sang chi tiết đơn khi đặt hàng COD', async () => {
    const user = userEvent.setup();
    vi.mocked(orderApi.createOrder).mockResolvedValue({
      id: 125,
      userId: 42,
      orderCode: 'ORD-125',
      status: 'WAITING_CONFIRMATION',
      totalItems: 1,
      subtotal: 20000000,
      discountAmount: 0,
      shippingFee: 0,
      totalAmount: 20000000,
      recipientName: 'Phan Anh Khang',
      recipientPhone: '0901234567',
      shippingAddress: '123 Nguyen Trai, P2, Q5, TP.HCM',
      couponCodeSnapshot: null,
      items: [],
      statusHistories: [],
      createdAt: '2026-10-15T10:00:00Z',
      updatedAt: '2026-10-15T10:00:00Z',
    });
    vi.mocked(paymentApi.startPayment).mockResolvedValue({
      id: 30,
      orderId: 125,
      method: 'COD',
      amount: 20000000,
      status: 'PENDING',
      createdAt: '2026-10-15T10:00:00Z',
      expiresAt: null,
    });

    render(
      <ToastProvider>
        <MemoryRouter>
          <CheckoutPage />
        </MemoryRouter>
      </ToastProvider>
    );

    const submitBtn = await screen.findByRole('button', { name: /Đặt hàng/i });
    await user.click(submitBtn);

    await waitFor(() => {
      expect(orderApi.createOrder).toHaveBeenCalled();
      expect(paymentApi.startPayment).toHaveBeenCalledWith({ orderId: 125, method: 'COD' });
      expect(navigateMock).toHaveBeenCalledWith('/orders/125');
    });
  });

  it('sao chép riêng từng trường thẻ test khi chọn VNPay', async () => {
    const user = userEvent.setup();

    render(
      <ToastProvider>
        <MemoryRouter>
          <CheckoutPage />
        </MemoryRouter>
      </ToastProvider>
    );

    const vnpayRadio = await screen.findByDisplayValue('VNPAY');
    const heading = { name: 'Thẻ test VNPay' };
    expect(screen.queryByRole('heading', heading)).not.toBeInTheDocument();
    await user.click(vnpayRadio);
    expect(screen.getByRole('heading', heading)).toBeInTheDocument();

    for (const [label, value] of [
      ['ngân hàng', 'NCB'],
      ['số thẻ', '9704198526191432198'],
      ['tên chủ thẻ', 'NGUYEN VAN A'],
      ['ngày phát hành', '07/15'],
      ['mật khẩu otp', '123456'],
    ]) {
      await user.click(screen.getByRole('button', { name: `Sao chép ${label}` }));
      expect(await navigator.clipboard.readText()).toBe(value);
    }

    expect(orderApi.createOrder).not.toHaveBeenCalled();
    await user.click(screen.getByDisplayValue('COD'));
    expect(screen.queryByRole('heading', heading)).not.toBeInTheDocument();
  });

  it('mở phiên thanh toán VNPay và chuyển hướng sang URL cổng VNPay khi chọn VNPAY', async () => {
    const user = userEvent.setup();
    const assignSpy = vi.fn();
    Object.defineProperty(window, 'location', {
      value: { ...window.location, assign: assignSpy },
      writable: true,
    });

    vi.mocked(orderApi.createOrder).mockResolvedValue({
      id: 126,
      userId: 42,
      orderCode: 'ORD-126',
      status: 'PENDING_PAYMENT',
      totalItems: 1,
      subtotal: 20000000,
      discountAmount: 0,
      shippingFee: 0,
      totalAmount: 20000000,
      recipientName: 'Phan Anh Khang',
      recipientPhone: '0901234567',
      shippingAddress: '123 Nguyen Trai, P2, Q5, TP.HCM',
      couponCodeSnapshot: null,
      items: [],
      statusHistories: [],
      createdAt: '2026-10-15T10:00:00Z',
      updatedAt: '2026-10-15T10:00:00Z',
    });
    vi.mocked(paymentApi.startPayment).mockResolvedValue({
      id: 31,
      orderId: 126,
      method: 'VNPAY',
      amount: 20000000,
      status: 'PENDING',
      createdAt: '2026-10-15T10:00:00Z',
      expiresAt: '2026-10-15T10:15:00Z',
    });
    vi.mocked(paymentApi.createVnpaySession).mockResolvedValue({
      paymentId: 31,
      paymentUrl: 'https://sandbox.vnpayment.vn/checkout?ref=126',
      expiresAt: '2026-10-15T10:15:00Z',
    });

    render(
      <ToastProvider>
        <MemoryRouter>
          <CheckoutPage />
        </MemoryRouter>
      </ToastProvider>
    );

    const vnpayRadio = await screen.findByDisplayValue('VNPAY');
    await user.click(vnpayRadio);
    await user.click(screen.getByRole('button', { name: /Đặt hàng/i }));

    await waitFor(() => {
      expect(paymentApi.startPayment).toHaveBeenCalledWith({ orderId: 126, method: 'VNPAY' });
      expect(paymentApi.createVnpaySession).toHaveBeenCalledWith(31);
      expect(assignSpy).toHaveBeenCalledWith('https://sandbox.vnpayment.vn/checkout?ref=126');
    });
  });

  it('hiển thị cảnh báo lỗi thay vì nuốt lỗi khi khởi tạo thanh toán COD thất bại', async () => {
    const user = userEvent.setup();
    vi.mocked(orderApi.createOrder).mockResolvedValue({
      id: 127,
      userId: 42,
      orderCode: 'ORD-127',
      status: 'WAITING_CONFIRMATION',
      totalItems: 1,
      subtotal: 20000000,
      discountAmount: 0,
      shippingFee: 0,
      totalAmount: 20000000,
      recipientName: 'Phan Anh Khang',
      recipientPhone: '0901234567',
      shippingAddress: '123 Nguyen Trai, P2, Q5, TP.HCM',
      couponCodeSnapshot: null,
      items: [],
      statusHistories: [],
      createdAt: '2026-10-15T10:00:00Z',
      updatedAt: '2026-10-15T10:00:00Z',
    });
    vi.mocked(paymentApi.startPayment).mockRejectedValue(new Error('Network error'));

    render(
      <ToastProvider>
        <MemoryRouter>
          <CheckoutPage />
        </MemoryRouter>
      </ToastProvider>
    );

    const submitBtn = await screen.findByRole('button', { name: /Đặt hàng/i });
    await user.click(submitBtn);

    await waitFor(() => {
      expect(screen.getByText(/chưa đồng bộ trạng thái thanh toán COD/i)).toBeInTheDocument();
      expect(navigateMock).toHaveBeenCalledWith('/orders/127');
    });
  });

  it('hiển thị phí ship rõ ràng, chỉ gửi coupon đã bấm Áp dụng và làm mới Idempotency-Key khi đổi phương thức thanh toán', async () => {
    const user = userEvent.setup();
    vi.mocked(orderApi.createOrder)
      .mockRejectedValueOnce(new Error('Lỗi tạm thời'))
      .mockResolvedValueOnce({
        id: 128,
        userId: 42,
        orderCode: 'ORD-128',
        status: 'PENDING_PAYMENT',
        totalItems: 1,
        subtotal: 20000000,
        discountAmount: 0,
        shippingFee: 0,
        totalAmount: 20000000,
        recipientName: 'Phan Anh Khang',
        recipientPhone: '0901234567',
        shippingAddress: '123 Nguyen Trai, P2, Q5, TP.HCM',
        couponCodeSnapshot: null,
        items: [],
        statusHistories: [],
        createdAt: '2026-10-15T10:00:00Z',
        updatedAt: '2026-10-15T10:00:00Z',
      });
    vi.mocked(paymentApi.startPayment).mockResolvedValue({
      id: 32,
      orderId: 128,
      method: 'VNPAY',
      amount: 20000000,
      status: 'PENDING',
      createdAt: '2026-10-15T10:00:00Z',
      expiresAt: '2026-10-15T10:15:00Z',
    });
    vi.mocked(paymentApi.createVnpaySession).mockRejectedValue(new Error('skip redirect'));

    render(
      <ToastProvider>
        <MemoryRouter>
          <CheckoutPage />
        </MemoryRouter>
      </ToastProvider>
    );

    await screen.findByRole('button', { name: /Đặt hàng/i });
    expect(screen.queryByText(/Bấm “Áp dụng” để tính/i)).not.toBeInTheDocument();
    expect(screen.getByText('Miễn phí')).toBeInTheDocument();

    // Gõ mã giảm giá nhưng KHÔNG bấm Áp dụng -> không được tự gửi couponCode làm lệch giá hiển thị
    await user.type(screen.getByPlaceholderText('Nhập mã giảm giá'), 'UNAPPLIED10');
    await user.click(screen.getByRole('button', { name: /Đặt hàng/i }));

    await waitFor(() => {
      expect(orderApi.createOrder).toHaveBeenCalledTimes(1);
    });
    const [firstPayload, firstKey] = vi.mocked(orderApi.createOrder).mock.calls[0];
    expect(firstPayload.couponCode).toBeUndefined();

    // Đổi phương thức thanh toán sang VNPAY -> Idempotency-Key phải được tạo mới
    await user.click(screen.getByDisplayValue('VNPAY'));
    await user.click(screen.getByRole('button', { name: /Đặt hàng/i }));

    await waitFor(() => {
      expect(orderApi.createOrder).toHaveBeenCalledTimes(2);
    });
    const [, secondKey] = vi.mocked(orderApi.createOrder).mock.calls[1];
    expect(secondKey).not.toBe(firstKey);
  });

  it('chỉ thanh toán các sản phẩm được chọn khi điều hướng kèm ?items=11', async () => {
    const user = userEvent.setup();
    vi.mocked(cartApi.get).mockResolvedValue({
      id: 1,
      totalItems: 2,
      totalAmount: 45000000,
      items: [
        {
          cartItemId: 11,
          productId: 50,
          variantId: 7,
          productName: 'MacBook Air M3',
          sku: 'MBA-M3',
          variantName: '16GB / 512GB',
          quantity: 1,
          availableStock: 5,
          sellable: true,
          unitPrice: 20000000,
          lineTotal: 20000000,
        },
        {
          cartItemId: 12,
          productId: 51,
          variantId: 8,
          productName: 'ThinkPad X1',
          sku: 'TP-X1',
          variantName: '16GB / 1TB',
          quantity: 1,
          availableStock: 5,
          sellable: true,
          unitPrice: 25000000,
          lineTotal: 25000000,
        },
      ],
    });
    vi.mocked(orderApi.createOrder).mockResolvedValue({
      id: 129,
      userId: 42,
      orderCode: 'ORD-129',
      status: 'WAITING_CONFIRMATION',
      totalItems: 1,
      subtotal: 20000000,
      discountAmount: 0,
      shippingFee: 0,
      totalAmount: 20000000,
      recipientName: 'Phan Anh Khang',
      recipientPhone: '0901234567',
      shippingAddress: '123 Nguyen Trai, P2, Q5, TP.HCM',
      couponCodeSnapshot: null,
      items: [],
      statusHistories: [],
      createdAt: '2026-10-15T10:00:00Z',
      updatedAt: '2026-10-15T10:00:00Z',
    });
    vi.mocked(paymentApi.startPayment).mockResolvedValue({
      id: 33,
      orderId: 129,
      method: 'COD',
      amount: 20000000,
      status: 'PENDING',
      createdAt: '2026-10-15T10:00:00Z',
      expiresAt: null,
    });

    render(
      <ToastProvider>
        <MemoryRouter initialEntries={['/checkout?items=11']}>
          <CheckoutPage />
        </MemoryRouter>
      </ToastProvider>
    );

    expect(await screen.findByText('MacBook Air M3')).toBeInTheDocument();
    expect(screen.queryByText('ThinkPad X1')).not.toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Đặt hàng/i }));

    await waitFor(() => {
      expect(orderApi.createOrder).toHaveBeenCalledWith(
        expect.objectContaining({ cartItemIds: [11] }),
        expect.any(String)
      );
    });
  });

  it('tự động chuyển phương thức về COD khi gỡ coupon khiến StoreCredit không còn đủ số dư', async () => {
    const user = userEvent.setup();
    vi.mocked(storeCreditApi.getWallet).mockResolvedValue({ balance: 18000000, entries: [] });
    vi.mocked(orderApi.previewCheckout).mockResolvedValue({
      addressId: 15,
      recipientName: 'Phan Anh Khang',
      recipientPhone: '0901234567',
      shippingAddress: '123 Nguyen Trai, P2, Q5, TP.HCM',
      paymentMethod: 'COD',
      subtotal: 20000000,
      discountAmount: 3000000,
      shippingFee: 0,
      totalAmount: 17000000,
      totalItems: 1,
      couponCode: 'GIAM3TR',
      items: [],
    });

    render(
      <ToastProvider>
        <MemoryRouter>
          <CheckoutPage />
        </MemoryRouter>
      </ToastProvider>
    );

    const couponInput = await screen.findByPlaceholderText('Nhập mã giảm giá');
    await user.type(couponInput, 'giam3tr');
    await user.click(screen.getByRole('button', { name: 'Áp dụng' }));

    const storeCreditRadio = await screen.findByRole('radio', { name: /StoreCredit/i });
    await waitFor(() => expect(storeCreditRadio).not.toBeDisabled());
    await user.click(storeCreditRadio);
    expect(storeCreditRadio).toBeChecked();

    await user.clear(couponInput);

    await waitFor(() => {
      expect(storeCreditRadio).toBeDisabled();
      expect(screen.getByRole('radio', { name: /Thanh toán khi nhận hàng/i })).toBeChecked();
    });
    expect(screen.getByRole('button', { name: /Đặt hàng/i })).not.toBeDisabled();
  });

  it('hiển thị các mã giảm giá khả dụng để chọn nhanh tại Checkout', async () => {
    const user = userEvent.setup();
    vi.mocked(userApi.getAvailableCoupons).mockResolvedValue([
      {
        id: 1,
        code: 'LOYALTY500',
        discountType: 'FIXED',
        discountValue: 500000,
        personal: true,
      },
    ]);
    vi.mocked(orderApi.previewCheckout).mockResolvedValue({
      addressId: 15,
      recipientName: 'Phan Anh Khang',
      recipientPhone: '0901234567',
      shippingAddress: '123 Nguyen Trai, P2, Q5, TP.HCM',
      paymentMethod: 'COD',
      subtotal: 20000000,
      discountAmount: 500000,
      shippingFee: 0,
      totalAmount: 19500000,
      totalItems: 1,
      couponCode: 'LOYALTY500',
      items: [],
    });

    render(
      <ToastProvider>
        <MemoryRouter>
          <CheckoutPage />
        </MemoryRouter>
      </ToastProvider>
    );

    const chip = await screen.findByRole('button', { name: /LOYALTY500/i });
    await user.click(chip);

    await waitFor(() => {
      expect(orderApi.previewCheckout).toHaveBeenCalledWith(
        expect.objectContaining({ couponCode: 'LOYALTY500' })
      );
    });
  });

  it('cảnh báo và khóa nút Đặt hàng khi giỏ hàng có sản phẩm hết hàng/vượt tồn kho', async () => {
    vi.mocked(cartApi.get).mockResolvedValue({
      id: 1,
      totalItems: 2,
      totalAmount: 40000000,
      items: [
        {
          cartItemId: 11,
          variantId: 7,
          productName: 'MacBook Air M3',
          sku: 'MBA-M3',
          variantName: '16GB / 512GB',
          quantity: 2,
          availableStock: 1,
          sellable: true,
          unitPrice: 20000000,
          lineTotal: 40000000,
        },
      ],
    });

    render(
      <ToastProvider>
        <MemoryRouter>
          <CheckoutPage />
        </MemoryRouter>
      </ToastProvider>
    );

    expect(await screen.findByText(/Vượt tồn kho \(còn 1\)/i)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Đặt hàng/i })).toBeDisabled();
  });
});
