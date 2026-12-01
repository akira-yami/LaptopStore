import { ToastProvider } from '@/components/ui';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { refundApi } from '../../api/refundApi';
import type { RefundRequest } from '../../types';
import { AdminRefundRequestsPage } from './AdminRefundRequestsPage';

vi.mock('../../api/refundApi', () => ({
  refundApi: {
    list: vi.fn(),
    review: vi.fn(),
    getEvidence: vi.fn(),
  },
}));

const request: RefundRequest = {
  id: 9, orderId: 10, orderStatus: 'DELIVERED', amount: 25000000, reason: 'Máy bị lỗi', status: 'PENDING',
  createdAt: '2026-10-15T11:00:00Z', reviewedAt: null, reviewedByUserId: null, reviewNote: null,
  creditedToStoreCredit: false, evidenceIds: [5],
};

describe('AdminRefundRequestsPage', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it.each([true, false])('xem ảnh minh chứng trước khi quyết định duyệt %s', async (approved) => {
    vi.stubGlobal('URL', class extends URL {
      static createObjectURL = () => 'blob:test-image';
      static revokeObjectURL = vi.fn();
    });
    const user = userEvent.setup();
    vi.mocked(refundApi.list).mockResolvedValue({ content: [request], totalPages: 1, totalElements: 1, number: 0, size: 20 });
    vi.mocked(refundApi.getEvidence).mockResolvedValue(new Blob(['image'], { type: 'image/png' }));
    vi.mocked(refundApi.review).mockResolvedValue({
      ...request, orderStatus: approved ? 'RETURNED' : 'DELIVERED',
      status: approved ? 'APPROVED' : 'REJECTED', creditedToStoreCredit: approved,
    });

    render(<ToastProvider><AdminRefundRequestsPage /></ToastProvider>);
    await user.click(await screen.findByRole('button', { name: 'Trả hàng' }));
    const dialog = within(screen.getByRole('dialog'));
    expect(dialog.getByText('Máy bị lỗi')).toBeInTheDocument();
    expect(await dialog.findByRole('img', { name: 'Ảnh minh chứng 1' })).toHaveAttribute('src', 'blob:test-image');
    expect(refundApi.getEvidence).toHaveBeenCalledWith(9, 5, 'admin');

    const reject = dialog.getByRole('button', { name: 'Từ chối' });
    expect(reject).toBeDisabled();
    if (!approved) {
      await user.type(dialog.getByLabelText(/Ghi chú xử lý/), 'Cần xác minh thêm');
    }
    await user.click(approved ? dialog.getByRole('button', { name: 'Chấp nhận trả hàng' }) : reject);
    await waitFor(() => expect(refundApi.review).toHaveBeenCalledWith(
      9, approved, approved ? undefined : 'Cần xác minh thêm',
    ));
  });

  it('cho phép duyệt và hủy đơn chưa giao ở trạng thái CONFIRMED', async () => {
    const user = userEvent.setup();
    const preDeliveryRequest: RefundRequest = {
      ...request,
      id: 12,
      orderId: 22,
      orderStatus: 'CONFIRMED',
      reason: 'Khách muốn hủy đơn',
      evidenceIds: [],
    };
    vi.mocked(refundApi.list).mockResolvedValue({
      content: [preDeliveryRequest], totalPages: 1, totalElements: 1, number: 0, size: 20,
    });
    vi.mocked(refundApi.review).mockResolvedValue({
      ...preDeliveryRequest,
      orderStatus: 'CANCELLED',
      status: 'APPROVED',
      creditedToStoreCredit: false,
    });

    render(<ToastProvider><AdminRefundRequestsPage /></ToastProvider>);
    await user.click(await screen.findByRole('button', { name: 'Xem và xử lý' }));
    const dialog = within(screen.getByRole('dialog'));
    expect(dialog.getByText(/Việc duyệt sẽ hủy đơn hàng, nhập lại kho/i)).toBeInTheDocument();
    expect(dialog.getByText(/nếu đơn đã thanh toán/i)).toBeInTheDocument();

    await user.click(dialog.getByRole('button', { name: 'Duyệt và hủy đơn' }));
    await waitFor(() => expect(refundApi.review).toHaveBeenCalledWith(12, true, undefined));
  });

  it('hiển thị thông báo rõ ràng khi đơn COD chưa thanh toán được duyệt hủy qua hoàn tiền', async () => {
    const user = userEvent.setup();
    const approvedCodRequest: RefundRequest = {
      ...request,
      id: 15,
      orderId: 30,
      orderStatus: 'CANCELLED',
      status: 'APPROVED',
      reviewedAt: '2026-10-15T12:00:00Z',
      reviewedByUserId: 1,
      creditedToStoreCredit: false,
      evidenceIds: [],
    };
    vi.mocked(refundApi.list).mockResolvedValue({
      content: [approvedCodRequest], totalPages: 1, totalElements: 1, number: 0, size: 20,
    });

    render(<ToastProvider><AdminRefundRequestsPage /></ToastProvider>);
    await user.click(await screen.findByRole('button', { name: 'Xem chi tiết' }));
    const dialog = within(screen.getByRole('dialog'));
    expect(dialog.getByText(/Yêu cầu đã được duyệt và hủy đơn \(không phát sinh hoàn tiền StoreCredit vì đơn chưa thanh toán\)\./i)).toBeInTheDocument();
  });
});
