import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import { SmartCompare } from './SmartCompare';
import type { SmartFitRecommendation } from '../api/smartFitApi';

const item = (id: number, overrides: Partial<SmartFitRecommendation> = {}): SmartFitRecommendation => ({
  productId: id,
  variantId: id * 100,
  name: `Laptop Model ${id}`,
  imageUrl: `/uploads/products/${id}.jpg`,
  price: 20_000_000 + id * 1_000_000,
  score: 85.5,
  reasons: ['Cấu hình đạt mốc RAM khuyến nghị.'],
  tradeoffs: ['Trọng lượng chưa thuộc nhóm siêu nhẹ.'],
  specs: {
    cpu: 'Intel Core i7-13700H',
    gpu: 'RTX 4060',
    ramGb: 16,
    ssdGb: 512,
    weightKg: 1.8,
    battery: '70 Wh',
  },
  ...overrides,
});

describe('SmartCompare', () => {
  it('không hiển thị khi chọn ít hơn 2 hoặc nhiều hơn 3 cấu hình', () => {
    const { container: c1 } = render(
      <MemoryRouter>
        <SmartCompare items={[item(1)]} purpose="Lập trình" priority="Giá trị / giá tiền" />
      </MemoryRouter>,
    );
    expect(c1.firstChild).toBeNull();

    const { container: c4 } = render(
      <MemoryRouter>
        <SmartCompare items={[item(1), item(2), item(3), item(4)]} purpose="Lập trình" priority="Giá trị / giá tiền" />
      </MemoryRouter>,
    );
    expect(c4.firstChild).toBeNull();
  });

  it('hiển thị bảng so sánh 2 cấu hình kèm link tới đúng variantId và nhãn Chưa đủ dữ liệu khi thiếu thông số', () => {
    const missingSpecItem = item(2, {
      specs: { cpu: null, gpu: null, ramGb: null, ssdGb: null, weightKg: null, battery: null },
      tradeoffs: [],
    });

    render(
      <MemoryRouter>
        <SmartCompare items={[item(1), missingSpecItem]} purpose="Lập trình" priority="Hiệu năng" />
      </MemoryRouter>,
    );

    expect(screen.getByText('Cân nhắc cùng một nhu cầu')).toBeInTheDocument();
    const link1 = screen.getByRole('link', { name: 'Laptop Model 1' });
    expect(link1).toHaveAttribute('href', '/products/1?variantId=100');
    expect(screen.getAllByText('Chưa đủ dữ liệu').length).toBeGreaterThanOrEqual(4);
  });
});
