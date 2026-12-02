import { expect, test } from '@playwright/test';
import { createInitialMockState, setupMockBackend } from './helpers/mockBackend';

test.describe('Luồng mua hàng E2E của Khách hàng (Customer)', () => {
  test('Đăng nhập → Giỏ hàng → Preview Coupon → Đặt và hủy ngay đơn COD', async ({ page }) => {
    const state = createInitialMockState();
    await setupMockBackend(page, state);

    // 1. Đăng nhập khách hàng
    await page.goto('/login');
    await page.getByLabel('Tên đăng nhập').fill('customer');
    await page.getByPlaceholder('••••••••').fill('Password123!');
    await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click();
    await expect(page).toHaveURL('/');

    // 2. Mở giỏ hàng và đi sang Checkout
    await page.goto('/cart');
    await expect(page.getByText('MacBook Air M3')).toBeVisible();
    await page.getByRole('link', { name: /Thanh toán|Tiến hành thanh toán/i }).click();
    await expect(page).toHaveURL('/checkout');

    // 3. Áp dụng mã giảm giá STUDENT500 (gọi POST /me/orders/preview)
    await page.getByPlaceholder('Nhập mã giảm giá').fill('STUDENT500');
    await page.getByRole('button', { name: 'Áp dụng' }).click();
    await expect(page.getByText(/Đã áp dụng mã STUDENT500/i)).toBeVisible();

    // 4. Đặt hàng COD -> tạo đơn + khởi tạo COD payment -> điều hướng sang chi tiết đơn
    await page.getByRole('button', { name: /Đặt hàng/i }).click();
    await expect(page).toHaveURL(/\/orders\/300$/);
    await expect(page.getByText(/Đơn #ORD-E2E-300/i)).toBeVisible();

    // 5. Khách hàng hủy ngay khi đơn chưa được xác nhận
    await page.getByRole('button', { name: 'Hủy đơn hàng', exact: true }).click();
    await page.getByRole('button', { name: 'Xác nhận hủy đơn' }).click();

    await expect(page.getByText('Đã hủy thanh toán', { exact: true })).toBeVisible();
    await expect(page.getByRole('button', { name: 'Hủy đơn hàng', exact: true })).toHaveCount(0);
    expect(state.orders.find((o) => o.id === 300)).toMatchObject({ status: 'CANCELLED' });
  });

  test('Đơn COD đã xác nhận, chưa thu tiền → Gửi yêu cầu hủy cho cửa hàng duyệt', async ({ page }) => {
    const state = createInitialMockState();
    state.currentUser = state.users[0];
    const order = state.orders.find((o) => o.id === 202)!;
    order.status = 'CONFIRMED';
    state.payments.push({
      id: 902,
      orderId: order.id,
      method: 'COD',
      amount: order.totalAmount,
      status: 'PENDING',
      createdAt: order.createdAt,
      expiresAt: null,
    });
    await setupMockBackend(page, state);

    await page.goto(`/orders/${order.id}`);
    await page.getByRole('button', { name: 'Hủy đơn', exact: true }).click();
    await expect(page.getByRole('button', { name: 'Hủy đơn hàng', exact: true })).toHaveCount(0);
    await expect(page.getByRole('button', { name: 'Yêu cầu hoàn tiền', exact: true })).toHaveCount(0);
    await page.getByLabel('Lý do hủy đơn').fill('Muốn nâng cấp bản 1TB');
    await page.getByRole('button', { name: 'Xác nhận hủy đơn', exact: true }).click();

    const cancellationSection = page.locator('section').filter({ has: page.getByRole('heading', { name: 'Hủy đơn', exact: true }) });
    await expect(cancellationSection).toContainText('Muốn nâng cấp bản 1TB');
    await expect(cancellationSection.getByText('Chờ duyệt', { exact: true })).toBeVisible();
    expect(order).toMatchObject({
      status: 'CONFIRMED',
      refundHold: true,
      refundRequest: { status: 'PENDING', reason: 'Muốn nâng cấp bản 1TB', amount: 0 },
    });
  });

  test('Đặt đơn VNPAY → Redirect sang cổng VNPay → Xác minh trang /payment/vnpay-return', async ({ page }) => {
    const state = createInitialMockState();
    state.currentUser = state.users[0];
    await setupMockBackend(page, state);

    await page.goto('/checkout');
    await page.locator('input[name="paymentMethod"][value="VNPAY"]').check();
    await page.getByRole('button', { name: /Đặt hàng/i }).click();

    // Mock session chuyển thẳng sang /payment/vnpay-return kèm vnp_ResponseCode=00
    await expect(page).toHaveURL(/\/payment\/vnpay-return\?.*vnp_ResponseCode=00/);
    await expect(page.getByText('Thanh toán thành công')).toBeVisible();
    await expect(page.getByText('15008888')).toBeVisible();
  });

  test('Đơn hàng đã giao (DELIVERED) → Bấm Viết đánh giá → Gửi đánh giá 5 sao', async ({ page }) => {
    const state = createInitialMockState();
    state.currentUser = state.users[0];
    await setupMockBackend(page, state);

    await page.goto('/orders/203');
    await expect(page.getByText(/Đơn #ORD-DELIVERED-203/i)).toBeVisible();

    const reviewLink = page.getByRole('link', { name: /Viết đánh giá/i });
    await expect(reviewLink).toBeVisible();
    await reviewLink.click();

    await expect(page).toHaveURL('/me/order-items/503/review');
    await page.getByRole('radio', { name: /5 sao/i }).click();
    await page.getByPlaceholder(/Hiệu năng, màn hình/i).fill('Máy chạy rất mượt, giao hàng nhanh!');
    await page.getByRole('button', { name: 'Gửi đánh giá' }).click();

    await expect(page.getByText('Cảm ơn bạn đã chia sẻ!')).toBeVisible();
    expect(state.reviews).toHaveLength(1);
    expect(state.reviews[0].rating).toBe(5);
  });

  test('Quản lý Loyalty & Coupon (/me/loyalty) → Xem điểm thưởng → Đổi điểm sang Coupon → Hiển thị ở Coupon có thể dùng', async ({ page }) => {
    const state = createInitialMockState();
    state.currentUser = state.users[0];
    await setupMockBackend(page, state);

    await page.goto('/me/loyalty');
    await expect(page.getByRole('heading', { name: 'Điểm thưởng Loyalty & Coupon' })).toBeVisible();
    await expect(page.getByRole('heading', { name: '300 điểm' })).toBeVisible();
    await expect(page.getByText('STUDENT500')).toBeVisible();

    await page.getByTestId('redeem-tier-COUPON_120K').click();

    await expect(page.getByRole('heading', { name: '200 điểm' })).toBeVisible();
    await expect(page.getByText('LYL100-E2E999', { exact: true })).toBeVisible();
  });
});
