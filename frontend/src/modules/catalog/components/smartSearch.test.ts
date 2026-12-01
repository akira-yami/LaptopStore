import { describe, expect, it, vi } from 'vitest';
import {
  discoveryPath,
  nextSuggestionIndex,
  SEARCH_DEBOUNCE_MS,
  SuggestionRequests,
  suggestionsHeading,
  type SuggestionState,
} from './smartSearch';
import type { DiscoverySuggestions } from '../api/discoveryApi';

const sample: DiscoverySuggestions = {
  mode: 'SEARCH',
  suggestedQueries: ['ThinkPad T14'],
  products: [
    {
      productId: 1,
      variantId: 10,
      name: 'ThinkPad T14',
      price: 22500000,
      imageUrl: '/uploads/products/1.jpg',
      available: true,
    },
  ],
};

describe('smartSearch helpers', () => {
  it('điều hướng chỉ mục bàn phím xoay vòng đúng theo hướng mũi tên', () => {
    expect(nextSuggestionIndex(-1, 3, 1)).toBe(0);
    expect(nextSuggestionIndex(-1, 3, -1)).toBe(2);
    expect(nextSuggestionIndex(2, 3, 1)).toBe(0);
    expect(nextSuggestionIndex(0, 3, -1)).toBe(2);
    expect(nextSuggestionIndex(0, 0, 1)).toBe(-1);
  });

  it('ánh xạ nhãn khám phá nhanh sang đường dẫn /smartfit tương ứng', () => {
    expect(discoveryPath('Gaming dưới 25 triệu')).toBe('/smartfit?purpose=GAMING&budgetMax=25000000');
    expect(discoveryPath('Laptop cho sinh viên')).toBe('/smartfit?purpose=OFFICE');
    expect(discoveryPath('Mỏng nhẹ')).toBe('/smartfit?priority=MOBILITY');
    expect(discoveryPath('Dell XPS')).toBeNull();
  });

  it('trả về tiêu đề phù hợp cho từng chế độ gợi ý', () => {
    expect(suggestionsHeading('BEST_SELLER')).toContain('Bán chạy');
    expect(suggestionsHeading('FEATURED')).toContain('nổi bật');
    expect(suggestionsHeading('SEARCH')).toContain('phù hợp');
  });

  it('hủy request cũ khi gõ từ khóa mới trong khoảng debounce', async () => {
    vi.useFakeTimers();
    const loader = vi.fn().mockResolvedValue(sample);
    const reqs = new SuggestionRequests(loader);
    const states: SuggestionState[] = [];

    reqs.search('as', (s) => states.push(s));
    vi.advanceTimersByTime(SEARCH_DEBOUNCE_MS - 50);
    reqs.search('asus', (s) => states.push(s));
    await vi.advanceTimersByTimeAsync(SEARCH_DEBOUNCE_MS + 20);

    expect(loader).toHaveBeenCalledTimes(1);
    expect(loader.mock.calls[0][0]).toBe('asus');
    expect(states[states.length - 1]).toEqual({ query: 'asus', status: 'ready', data: sample });
    vi.useRealTimers();
  });
});
