import { ToastProvider } from '@/components/ui';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { expect, it, vi } from 'vitest';
import { supplierApi } from '../../api/supplierApi';
import SupplierListPage from './SupplierListPage';

vi.mock('@/app/providers/AuthProvider', () => ({
  useAuth: () => ({ user: { roles: ['ROLE_ADMIN'] } }),
}));

vi.mock('../../api/supplierApi', () => ({
  supplierApi: { getAllSuppliers: vi.fn(), createSupplier: vi.fn() },
}));

it('báo lỗi cạnh ô số điện thoại và lưu được số tổng đài hợp lệ', async () => {
  vi.mocked(supplierApi.getAllSuppliers).mockResolvedValue([]);
  render(<ToastProvider><SupplierListPage /></ToastProvider>);

  fireEvent.click(screen.getByRole('button', { name: 'Thêm nhà cung cấp' }));
  const dialog = screen.getByRole('dialog', { name: 'Thêm nhà cung cấp' });
  fireEvent.change(within(dialog).getByLabelText(/Tên nhà cung cấp/), { target: { value: 'Nhà cung cấp A' } });
  const phone = within(dialog).getByRole('textbox', { name: 'Số điện thoại' });
  const save = within(dialog).getByRole('button', { name: 'Lưu' });
  fireEvent.change(phone, { target: { value: '123abc' } });
  fireEvent.click(save);
  expect(phone).toHaveAttribute('aria-invalid', 'true');
  expect(within(dialog).getByRole('alert')).toHaveTextContent('8–15 chữ số');
  expect(supplierApi.createSupplier).not.toHaveBeenCalled();

  fireEvent.change(phone, { target: { value: '028 3822 1234' } });
  fireEvent.click(save);
  await waitFor(() => expect(supplierApi.createSupplier).toHaveBeenCalledWith(expect.objectContaining({ phone: '028 3822 1234' })));
});
