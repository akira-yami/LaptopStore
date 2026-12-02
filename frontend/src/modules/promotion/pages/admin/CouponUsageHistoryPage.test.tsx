import { ToastProvider } from '@/components/ui';
import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { couponApi } from '../../api/couponApi';
import { Coupon, CouponUsage } from '../../types';
import CouponUsageHistoryPage from './CouponUsageHistoryPage';

vi.mock('../../api/couponApi', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../../api/couponApi')>();
  return {
    ...actual,
    couponApi: {
      ...actual.couponApi,
      getCouponById: vi.fn(),
      getUsagesByCoupon: vi.fn(),
    },
  };
});

const couponFixture: Coupon = {
  id: 5,
  code: 'SUMMER500',
  discountType: 'FIXED',
  discountValue: 500000,
  maxDiscount: null,
  minOrderAmount: 10000000,
  usageLimit: 50,
  usagePerUser: 1,
  startsAt: '2026-10-01T00:00:00Z',
  endsAt: '2026-12-31T23:59:59Z',
  active: true,
  featured: false,
  personal: false,
};

const usagesFixture: CouponUsage[] = [
  {
    id: 1,
    couponId: 5,
    couponCode: 'SUMMER500',
    userId: 7,
    orderId: 1001,
    discountAmount: 500000,
    status: 'ACTIVE',
    createdAt: '2026-10-10T10:00:00Z',
  },
  {
    id: 2,
    couponId: 5,
    couponCode: 'SUMMER500',
    userId: 8,
    orderId: 1002,
    discountAmount: 500000,
    status: 'RELEASED',
    createdAt: '2026-10-11T10:00:00Z',
  },
];

const renderPage = () => render(
  <ToastProvider>
    <MemoryRouter initialEntries={['/admin/promotions/5/usages']}>
      <Routes>
        <Route path="/admin/promotions/:id/usages" element={<CouponUsageHistoryPage />} />
      </Routes>
    </MemoryRouter>
  </ToastProvider>,
);

describe('CouponUsageHistoryPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(couponApi.getCouponById).mockResolvedValue(couponFixture);
    vi.mocked(couponApi.getUsagesByCoupon).mockResolvedValue(usagesFixture);
  });

  it('hiển thị lịch sử sử dụng mã giảm giá và không còn cột Thao tác hay nút Hoàn lượt', async () => {
    renderPage();

    expect(await screen.findByText('Lượt sử dụng SUMMER500')).toBeInTheDocument();
    expect(screen.getByText('Đơn #1001')).toBeInTheDocument();
    expect(screen.getByText('Đơn #1002')).toBeInTheDocument();

    expect(screen.queryByRole('columnheader', { name: 'Thao tác' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Hoàn lượt/i })).not.toBeInTheDocument();
    expect('releaseUsage' in couponApi).toBe(false);
  });

  it('vẫn hỗ trợ lọc theo từ khóa và trạng thái', async () => {
    renderPage();

    await screen.findByText('Đơn #1001');

    fireEvent.change(screen.getByPlaceholderText('Tìm theo mã đơn hoặc user ID'), {
      target: { value: '1002' },
    });

    expect(screen.queryByText('Đơn #1001')).not.toBeInTheDocument();
    expect(screen.getByText('Đơn #1002')).toBeInTheDocument();
  });
});
