import { randomUUID } from 'node:crypto';
import { expect, test } from '@playwright/test';

test('Ladux hiển thị tên và đếm danh mục theo dữ liệu thật', async ({ page, request }) => {
  const catalog = await request.get('/api/v1/products/search?status=ACTIVE&size=1');
  await expect(catalog).toBeOK();
  const { totalElements } = await catalog.json();
  expect(totalElements).toBeGreaterThan(0);

  await page.goto('/ai-assistant');
  await expect(page.getByText('Ladux · Trợ lý AI', { exact: true })).toBeVisible();
  const input = page.getByRole('textbox', { name: 'Câu hỏi cho Ladux' });
  await input.fill('Bạn tên gì?');
  const identityResponse = page.waitForResponse((response) =>
    response.url().endsWith('/api/v1/chatbot/contextual-chat') && response.request().method() === 'POST');
  await input.press('Enter');
  expect((await identityResponse).ok()).toBeTruthy();
  await expect(page.locator('.chat-box .chat-message').filter({ hasText: 'Mình là Ladux, trợ lý AI của LaptopStore.' }).last())
    .toBeVisible();

  await input.fill('Hiện tại shop có bao nhiêu sản phẩm laptop?');
  await input.press('Enter');
  await expect(page.getByText(`${totalElements} mẫu laptop`, { exact: true })).toBeVisible();
});

test('API Ladux yêu cầu khách đăng nhập trước khi tra đơn cá nhân', async ({ request }) => {
  const answer = await request.post('/api/v1/chatbot/contextual-chat', {
    data: { query: 'Kiểm tra trạng thái đơn hàng của tôi', conversationId: randomUUID(), variantIds: [] },
  });
  await expect(answer).toBeOK();
  const body = await answer.json();
  expect(body.text).toContain('đăng nhập');
  expect(body.products).toEqual([]);
});
