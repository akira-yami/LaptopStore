import { describe, expect, it } from 'vitest';
import { isValidVietnamPhone, normalizeVietnamPhone, VIETNAM_PHONE_ERROR } from './phone';

describe('Vietnam phone validation', () => {
  it.each([
    '0901234567',
    '0352060306',
    '0581234567',
    '0771234567',
    '0868123456',
    '+84901234567',
    '84901234567',
    '090 123 4567',
    '090-123-4567',
    '090.123.4567',
  ])('chấp nhận số điện thoại Việt Nam hợp lệ: %s', (phone) => {
    expect(isValidVietnamPhone(phone)).toBe(true);
  });

  it.each([
    '',
    '0123456789',
    '0201234567',
    '090123456',
    '09012345678',
    '1234567890',
    'abc1234567',
    '+840901234567',
  ])('từ chối số điện thoại không hợp lệ: %s', (phone) => {
    expect(isValidVietnamPhone(phone)).toBe(false);
  });

  it('chuẩn hóa +84 / 84 / khoảng trắng về 10 chữ số đầu 0', () => {
    expect(normalizeVietnamPhone('+84 901 234 567')).toBe('0901234567');
    expect(normalizeVietnamPhone('84901234567')).toBe('0901234567');
    expect(normalizeVietnamPhone('090-123.4567')).toBe('0901234567');
    expect(VIETNAM_PHONE_ERROR).toMatch(/10 số|03, 05, 07, 08, 09/i);
  });
});
