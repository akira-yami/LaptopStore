import { randomUUID } from 'node:crypto';
import { expect, test, type Page } from '@playwright/test';

const username = process.env.E2E_STAFF_USERNAME;
const password = process.env.E2E_STAFF_PASSWORD;
const apiOrigin = (process.env.E2E_STAFF_API_ORIGIN ?? '').replace(/\/$/, '');
const api = (path: string) => `${apiOrigin}/api/v1${path}`;

async function signInAsStaff(page: Page) {
  await page.goto('/login');
  await page.getByLabel('Tên đăng nhập').fill(username!);
  await page.getByLabel('Mật khẩu', { exact: true }).fill(password!);
  const login = page.waitForResponse((response) =>
    response.url().endsWith('/api/v1/auth/login') && response.request().method() === 'POST');
  await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click();
  const response = await login;
  expect(response.ok()).toBeTruthy();
  const session = await response.json();
  expect(session.roles).toContain('ROLE_STAFF');
  expect(session.roles).not.toContain('ROLE_ADMIN');
  await expect(page).toHaveURL(/\/staff\/dashboard$/);
  return { Authorization: `Bearer ${session.accessToken}` };
}

test('khách đọc catalog công khai và bị yêu cầu đăng nhập khi vào khu vực vận hành', async ({ page, request }) => {
  await expect(await request.get(api('/products/search?size=1'))).toBeOK();
  for (const path of ['/admin/products?page=0', '/staff/suppliers', '/staff/purchase-orders']) {
    expect((await request.get(api(path))).status(), path).toBe(401);
  }
  await page.goto('/staff/procurement');
  await expect(page).toHaveURL(/\/login$/);
});

test.describe('Phiên STAFF thật', () => {
  test.skip(!username || !password, 'Cần E2E_STAFF_USERNAME và E2E_STAFF_PASSWORD của tài khoản chỉ có quyền STAFF.');

  test('đọc catalog theo trang và bị chặn khi ghi catalog hoặc mở chức năng của ADMIN', async ({ page, request }) => {
    const headers = await signInAsStaff(page);
    for (const resource of ['products', 'brands', 'categories']) {
      const first = await request.get(api(`/admin/${resource}?page=0&size=1`), { headers });
      const second = await request.get(api(`/admin/${resource}?page=1&size=1`), { headers });
      await expect(first).toBeOK();
      await expect(second).toBeOK();
      const a = await first.json();
      const b = await second.json();
      expect(a).toMatchObject({ number: 0, size: 1 });
      expect(b).toMatchObject({ number: 1, size: 1, totalElements: a.totalElements });
      expect(a.content).toHaveLength(1);
      if (a.totalElements > 1) expect(b.content[0].id).not.toBe(a.content[0].id);
      expect((await request.post(api(`/admin/${resource}`), { headers, data: {} })).status()).toBe(403);
    }
    const filtered = await request.get(api('/admin/products?page=0&size=1&keyword=___missing___'), { headers });
    await expect(filtered).toBeOK();
    expect((await filtered.json()).totalElements).toBe(0);
    expect((await request.get(api('/admin/products?page=0&size=101'), { headers })).status()).toBe(400);

    await expect(await request.get(api('/staff/suppliers'), { headers })).toBeOK();
    expect((await request.post(api('/admin/suppliers'), { headers, data: {} })).status()).toBe(403);
    expect((await request.get(api('/admin/users?page=0'), { headers })).status()).toBe(403);

    await page.goto('/staff/procurement');
    await expect(page.getByRole('heading', { name: 'Phiếu nhập hàng' })).toBeVisible();
    await page.getByRole('button', { name: 'Lập phiếu nhập' }).click();
    await expect(page.getByRole('dialog', { name: 'Lập phiếu nhập' })).toBeVisible();
    await page.goto('/admin/products');
    await expect(page).not.toHaveURL(/\/admin\/products$/);
    await expect(page.getByRole('button', { name: 'Thêm sản phẩm' })).toHaveCount(0);
  });

  test('lập phiếu, nhận một phần và trả 403 khi STAFF hủy hoặc đóng phiếu', async ({ page, request }) => {
    test.skip(process.env.E2E_STAFF_WRITE_FIXTURES !== '1', 'Dùng E2E_STAFF_WRITE_FIXTURES=1 với cơ sở dữ liệu kiểm thử có thể xóa.');
    const headers = await signInAsStaff(page);
    const suppliers = await request.get(api('/staff/suppliers'), { headers });
    const catalog = await request.get(api('/admin/products?page=0&size=100'), { headers });
    await expect(suppliers).toBeOK();
    await expect(catalog).toBeOK();
    const supplier = (await suppliers.json()).find((item: { status: string }) => item.status === 'ACTIVE');
    const variant = (await catalog.json()).content
      .flatMap((product: { variants?: { id: number; sku: string; active: boolean }[] }) => product.variants ?? [])
      .find((item: { active: boolean }) => item.active);
    expect(supplier).toBeDefined();
    expect(variant).toBeDefined();

    const search = await request.get(api(`/admin/products?page=0&size=1&keyword=${encodeURIComponent(variant.sku.toLowerCase())}`), { headers });
    await expect(search).toBeOK();
    expect((await search.json()).content[0].variants).toEqual(expect.arrayContaining([expect.objectContaining({ id: variant.id })]));

    const create = await request.post(api('/staff/purchase-orders'), {
      headers,
      data: { supplierId: supplier.id, note: `E2E STAFF ${randomUUID()}`, items: [{ variantId: variant.id, quantity: 2, unitCost: 1000000 }] },
    });
    expect(create.status()).toBe(201);
    const order = await create.json();
    expect(order.status).toBe('DRAFT');
    const orderPath = `/staff/purchase-orders/${order.id}`;
    expect((await request.post(api(`${orderPath}/cancel`), { headers })).status()).toBe(403);

    await page.goto('/staff/procurement');
    const row = page.getByRole('row').filter({ hasText: `PN-${order.id}` });
    await row.getByRole('button', { name: 'Nhận hàng' }).click();
    const receipt = page.getByRole('dialog', { name: `Nhận hàng · PN-${order.id}` });
    await receipt.getByRole('textbox', { name: /Số lượng nhận/ }).fill('1');
    await receipt.getByRole('button', { name: 'Xác nhận nhận hàng' }).click();
    await expect(row.getByText('Nhận một phần')).toBeVisible();
    await expect(row.getByRole('button', { name: 'Đóng phiếu' })).toHaveCount(0);
    expect((await request.post(api(`${orderPath}/close`), { headers })).status()).toBe(403);
  });
});
