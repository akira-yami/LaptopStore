import { render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { paymentApi } from '../../api/paymentApi';
import { VnPayReturnPage } from './VnPayReturnPage';

vi.mock('../../api/paymentApi', () => ({
  paymentApi: {
    inspectVnpayReturn: vi.fn(),
  },
}));

const renderReturnPage = (url: string) =>
  render(
    <MemoryRouter initialEntries={[url]}>
      <Routes>
        <Route path="/payment/vnpay-return" element={<VnPayReturnPage />} />
      </Routes>
    </MemoryRouter>
  );

describe('VnPayReturnPage', () => {
  it('hiển thị thanh toán thành công khi chữ ký hợp lệ và mã phản hồi 00', async () => {
    vi.mocked(paymentApi.inspectVnpayReturn).mockResolvedValue({
      signatureValid: true,
      successful: true,
      transactionRef: 'REF-123',
      responseCode: '00',
      transactionStatus: '00',
      transactionNo: '15009999',
      message: 'Payment successful',
    });

    renderReturnPage('/payment/vnpay-return?vnp_ResponseCode=00&vnp_TxnRef=REF-123');

    await waitFor(() => {
      expect(screen.getByText('Thanh toán thành công')).toBeInTheDocument();
    });
    expect(screen.getByText('REF-123')).toBeInTheDocument();
    expect(screen.getByText('15009999')).toBeInTheDocument();
    expect(screen.getByText(/Đã xác nhận thanh toán đơn hàng/i)).toBeInTheDocument();
    expect(paymentApi.inspectVnpayReturn).toHaveBeenCalledWith({
      vnp_ResponseCode: '00',
      vnp_TxnRef: 'REF-123',
    });
  });

  it('hiển thị cảnh báo khi thanh toán đến trễ sau lúc đơn đã bị hủy', async () => {
    vi.mocked(paymentApi.inspectVnpayReturn).mockResolvedValue({
      signatureValid: true,
      successful: true,
      transactionRef: 'REF-LATE',
      responseCode: '00',
      transactionStatus: '00',
      transactionNo: '15009998',
      orderId: 10,
      orderConfirmed: false,
      message: 'Đơn hàng đã hết hạn hủy trước khi nhận callback.',
    });

    renderReturnPage('/payment/vnpay-return?vnp_ResponseCode=00&vnp_TxnRef=REF-LATE');

    await waitFor(() => {
      expect(screen.getByText(/đơn hàng đã hết hạn hoặc đã hủy trước đó/i)).toBeInTheDocument();
    });
  });

  it('hiển thị thông báo lỗi khi thiếu tham số VNPay trên URL', async () => {
    renderReturnPage('/payment/vnpay-return');

    await waitFor(() => {
      expect(screen.getByText('Không thể xác minh giao dịch VNPay')).toBeInTheDocument();
    });
    expect(paymentApi.inspectVnpayReturn).not.toHaveBeenCalled();
  });
});
