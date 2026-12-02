import { describe, expect, it } from 'vitest';
import { formatMoneyDots, parseMoneyDigits } from './currencyInput';
import { resolveImageUrl } from './image';

describe('currencyInput & media image URL resolution', () => {
  it('định dạng số tiền bằng dấu chấm phân cách hàng nghìn và parse lại chính xác', () => {
    expect(formatMoneyDots(45000000)).toBe('45.000.000');
    expect(formatMoneyDots('125000000')).toBe('125.000.000');
    expect(formatMoneyDots('45.000.000abc')).toBe('45.000.000');
    expect(formatMoneyDots(0)).toBe('');
    expect(formatMoneyDots('')).toBe('');

    expect(parseMoneyDigits('45.000.000')).toBe(45000000);
    expect(parseMoneyDigits('125.000.000 đ')).toBe(125000000);
    expect(parseMoneyDigits('')).toBe(0);
  });

  it('giữ route /api/v1/products/media/* trỏ về API backend thay vì asset CDN', () => {
    const resolved = resolveImageUrl('/api/v1/products/media/15');
    expect(resolved.endsWith('/api/v1/products/media/15')).toBe(true);
    expect(resolved).not.toContain('workers.dev');
  });
});
