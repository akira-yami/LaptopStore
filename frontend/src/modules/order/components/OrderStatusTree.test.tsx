import { formatDateTime } from '@/components/ui';
import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { OrderDetail } from '../types';
import { OrderStatusTree } from './OrderStatusTree';

const baseOrder = (overrides: Partial<OrderDetail> = {}): OrderDetail => ({
  id: 10,
  userId: 42,
  orderCode: 'ORD-TREE-1',
  status: 'PENDING_PAYMENT',
  totalItems: 1,
  subtotal: 25000000,
  discountAmount: 0,
  shippingFee: 0,
  totalAmount: 25000000,
  recipientName: 'Phan Anh Khang',
  recipientPhone: '0352060306',
  shippingAddress: 'TP.HCM',
  couponCodeSnapshot: null,
  paymentMethod: 'VNPAY',
  createdAt: '2026-12-01T14:07:00Z',
  updatedAt: '2026-12-01T14:07:00Z',
  items: [],
  statusHistories: [],
  ...overrides,
});

describe('OrderStatusTree', () => {
  it('hiển thị bước đầu là Chờ thanh toán (không phải Chờ xác nhận) và không ghi Tiếp theo ở bước hiện tại với đơn VNPay PENDING_PAYMENT', () => {
    const order = baseOrder({
      status: 'PENDING_PAYMENT',
      paymentMethod: 'VNPAY',
      statusHistories: [
        {
          id: 1,
          fromStatus: null,
          toStatus: 'PENDING_PAYMENT',
          changedAt: '2026-12-01T14:07:00Z',
          changedBy: 42,
          note: 'Khởi tạo đơn VNPay',
        },
      ],
    });

    const { container } = render(<OrderStatusTree order={order} />);

    expect(screen.getByText('Chờ thanh toán')).toBeInTheDocument();
    expect(screen.queryByText('Chờ xác nhận')).not.toBeInTheDocument();
    const currentStep = container.querySelector('.timeline-step.current');
    expect(currentStep).not.toBeNull();
    expect(currentStep?.textContent).toContain('Chờ thanh toán');
    expect(currentStep?.textContent).not.toContain('Tiếp theo');
  });

  it('hiển thị bước đầu là Đã thanh toán (done) và bước hiện tại là Đã xác nhận sau khi thanh toán VNPay thành công', () => {
    const order = baseOrder({
      status: 'CONFIRMED',
      paymentMethod: 'VNPAY',
      statusHistories: [
        {
          id: 2,
          fromStatus: 'PENDING_PAYMENT',
          toStatus: 'CONFIRMED',
          changedAt: '2026-12-01T14:08:00Z',
          changedBy: null,
          note: 'Thanh toán trực tuyến VNPay thành công',
        },
        {
          id: 1,
          fromStatus: null,
          toStatus: 'PENDING_PAYMENT',
          changedAt: '2026-12-01T14:07:00Z',
          changedBy: 42,
          note: 'Khởi tạo đơn VNPay',
        },
      ],
    });

    const { container } = render(<OrderStatusTree order={order} />);

    const doneStep = container.querySelector('.timeline-step.done');
    expect(doneStep?.textContent).toContain('Đã thanh toán');
    expect(doneStep).toHaveTextContent(formatDateTime('2026-12-01T14:08:00Z'));
    expect(doneStep).not.toHaveTextContent(formatDateTime('2026-12-01T14:07:00Z'));
    expect(container.querySelector('.timeline-step.current')?.textContent).toContain('Đã xác nhận');
  });

  it('đánh dấu Chưa thanh toán khi đơn VNPay bị hủy trước khi trả tiền', () => {
    const order = baseOrder({
      status: 'CANCELLED',
      statusHistories: [
        { id: 2, fromStatus: 'PENDING_PAYMENT', toStatus: 'CANCELLED', changedAt: '2026-12-01T14:22:00Z', changedBy: null },
        { id: 1, fromStatus: null, toStatus: 'PENDING_PAYMENT', changedAt: '2026-12-01T14:07:00Z', changedBy: 42 },
      ],
    });

    const { container } = render(<OrderStatusTree order={order} />);

    expect(container.querySelector('.timeline-step.skipped')).toHaveTextContent('Chưa thanh toán');
    expect(container.querySelector('.timeline-step.done')).toBeNull();
    expect(screen.queryByText('Đã thanh toán')).not.toBeInTheDocument();
  });

  it('hiển thị tuyến COD bắt đầu từ Chờ xác nhận', () => {
    const order = baseOrder({
      status: 'WAITING_CONFIRMATION',
      paymentMethod: 'COD',
    });

    render(<OrderStatusTree order={order} />);

    expect(screen.getByText('Chờ xác nhận')).toBeInTheDocument();
    expect(screen.queryByText('Chờ thanh toán')).not.toBeInTheDocument();
  });

  it('hiển thị tuyến STORE_CREDIT bắt đầu từ Đã xác nhận', () => {
    const order = baseOrder({
      status: 'CONFIRMED',
      paymentMethod: 'STORE_CREDIT',
    });

    render(<OrderStatusTree order={order} />);

    expect(screen.getByText('Đã xác nhận')).toBeInTheDocument();
    expect(screen.queryByText('Chờ thanh toán')).not.toBeInTheDocument();
    expect(screen.queryByText('Chờ xác nhận')).not.toBeInTheDocument();
  });

  it('giữ hành trình đã qua và hiển thị nhánh rẽ Đã hủy kèm bước bỏ qua khi đơn bị CANCELLED', () => {
    const order = baseOrder({
      status: 'CANCELLED',
      paymentMethod: 'VNPAY',
      updatedAt: '2026-12-01T14:30:00Z',
      statusHistories: [
        { id: 3, fromStatus: 'PACKING', toStatus: 'CANCELLED', changedAt: '2026-12-01T14:30:00Z', changedBy: 1, note: 'Hủy theo yêu cầu' },
        { id: 2, fromStatus: 'CONFIRMED', toStatus: 'PACKING', changedAt: '2026-12-01T14:20:00Z', changedBy: 1, note: null },
        { id: 1, fromStatus: 'PENDING_PAYMENT', toStatus: 'CONFIRMED', changedAt: '2026-12-01T14:10:00Z', changedBy: null, note: null },
      ],
    });

    const { container } = render(<OrderStatusTree order={order} />);

    expect(container.querySelectorAll('.timeline-step.done')).toHaveLength(3);
    expect(container.querySelectorAll('.timeline-step.skipped')).toHaveLength(2);
    const branch = container.querySelector('.timeline-branch.cancelled');
    expect(branch).not.toBeNull();
    expect(branch?.textContent).toContain('Đã hủy');
    expect(branch?.textContent).toContain('Đang chuẩn bị');
    expect(branch?.textContent).toContain('Hủy theo yêu cầu');
  });

  it('hiển thị nhánh Giao thất bại khi đơn có lịch sử DELIVERY_FAILED và tiếp tục tới Đã giao khi giao lại thành công', () => {
    const order = baseOrder({
      status: 'DELIVERED',
      paymentMethod: 'COD',
      statusHistories: [
        { id: 6, fromStatus: 'SHIPPING', toStatus: 'DELIVERED', changedAt: '2026-12-01T16:00:00Z', changedBy: 2, note: null },
        { id: 5, fromStatus: 'DELIVERY_FAILED', toStatus: 'SHIPPING', changedAt: '2026-12-01T15:30:00Z', changedBy: 2, note: 'Giao lại lần 2' },
        { id: 4, fromStatus: 'SHIPPING', toStatus: 'DELIVERY_FAILED', changedAt: '2026-12-01T15:00:00Z', changedBy: 2, note: 'Khách không nghe máy' },
        { id: 3, fromStatus: 'PACKING', toStatus: 'SHIPPING', changedAt: '2026-12-01T14:40:00Z', changedBy: 2, note: null },
        { id: 2, fromStatus: 'CONFIRMED', toStatus: 'PACKING', changedAt: '2026-12-01T14:20:00Z', changedBy: 2, note: null },
        { id: 1, fromStatus: 'WAITING_CONFIRMATION', toStatus: 'CONFIRMED', changedAt: '2026-12-01T14:10:00Z', changedBy: 2, note: null },
      ],
    });

    const { container } = render(<OrderStatusTree order={order} />);

    const delivered = container.querySelector('.timeline-step[aria-current="step"]');
    expect(delivered).toHaveClass('done');
    expect(delivered).toHaveTextContent('Đã giao');
    const failedBranch = container.querySelector('.timeline-branch.failed');
    expect(failedBranch).not.toBeNull();
    expect(failedBranch?.textContent).toContain('Giao thất bại');
    expect(failedBranch?.textContent).toContain('Khách không nghe máy');
  });

  it('giữ bước giao hàng là thất bại nếu cửa hàng hủy đơn sau lần giao lỗi', () => {
    const order = baseOrder({
      status: 'CANCELLED',
      paymentMethod: 'COD',
      statusHistories: [
        { id: 3, fromStatus: 'DELIVERY_FAILED', toStatus: 'CANCELLED', changedAt: '2026-12-01T15:45:00Z', changedBy: 2 },
        { id: 2, fromStatus: 'SHIPPING', toStatus: 'DELIVERY_FAILED', changedAt: '2026-12-01T15:00:00Z', changedBy: 2 },
        { id: 1, fromStatus: 'PACKING', toStatus: 'SHIPPING', changedAt: '2026-12-01T14:30:00Z', changedBy: 2 },
      ],
    });

    const { container } = render(<OrderStatusTree order={order} />);

    expect(container.querySelector('.timeline-step.failed')).toHaveTextContent(formatDateTime('2026-12-01T15:00:00Z'));
    expect(container.querySelector('.timeline-branch.cancelled')).toHaveTextContent('Từ Giao thất bại');
    expect(screen.queryByText(/gửi yêu cầu hoàn tiền|Đã chuyển sang giao lại/)).not.toBeInTheDocument();
  });

  it('hiển thị nhánh Đã trả hàng sau Đã giao và hiển thị nhánh chờ duyệt hoàn tiền khi refundHold = true', () => {
    const returned = baseOrder({
      status: 'RETURNED',
      paymentMethod: 'VNPAY',
      statusHistories: [
        { id: 5, fromStatus: 'DELIVERED', toStatus: 'RETURNED', changedAt: '2026-12-01T17:00:00Z', changedBy: 1, note: 'Đã chấp nhận trả hàng #9' },
        { id: 4, fromStatus: 'SHIPPING', toStatus: 'DELIVERED', changedAt: '2026-12-01T16:00:00Z', changedBy: 2, note: null },
      ],
    });

    const { container, rerender } = render(<OrderStatusTree order={returned} />);
    expect(container.querySelector('.timeline-branch.returned')?.textContent).toContain('Đã trả hàng');

    rerender(<OrderStatusTree order={baseOrder({ status: 'PACKING', paymentMethod: 'COD', refundHold: true })} />);
    expect(screen.getByText(/Chờ duyệt hoàn tiền/i)).toBeInTheDocument();
  });
});
