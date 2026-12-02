import { describe, expect, it } from 'vitest';
import { formatDateTime } from './index';

describe('formatDateTime', () => {
  it('hiển thị đúng giờ Việt Nam (UTC+7) với chuỗi LocalDateTime UTC không có hậu tố Z', () => {
    const formatted = formatDateTime('2026-12-02T18:35:00');
    expect(formatted).toContain('01:35');
    expect(formatted).toContain('3/12/26');
    expect(formatted).not.toContain('18:35');

    const withFraction = formatDateTime('2026-12-02T18:35:00.987654');
    expect(withFraction).toContain('01:35');
    expect(withFraction).toContain('3/12/26');
  });

  it('hiển thị đúng giờ Việt Nam với chuỗi ISO có hậu tố Z hoặc offset', () => {
    expect(formatDateTime('2026-12-02T18:35:00Z')).toContain('01:35');
    expect(formatDateTime('2026-12-03T01:35:00+07:00')).toContain('01:35');
  });

  it('trả về dấu gạch ngang khi đầu vào rỗng hoặc không hợp lệ', () => {
    expect(formatDateTime(null)).toBe('—');
    expect(formatDateTime(undefined)).toBe('—');
    expect(formatDateTime('')).toBe('—');
    expect(formatDateTime('not-a-date')).toBe('—');
  });
});
