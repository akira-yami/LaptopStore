import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { ChatbotMessage } from './ChatbotMessage';
import { contextVariantIds } from './chatbotContext';

describe('ChatbotMessage & chatbotContext', () => {
  it('render bảng Markdown GFM trong vùng cuộn ngang và bỏ qua HTML thô', () => {
    const md = [
      'So sánh nhanh:',
      '',
      '| Tiêu chí | Máy A | Máy B |',
      '| --- | --- | --- |',
      '| RAM | 16 GB | 32 GB |',
      '',
      '<script>alert(1)</script>',
    ].join('\n');

    const { container } = render(<ChatbotMessage text={md} />);
    expect(container.querySelector('.chatbot-table-scroll table')).not.toBeNull();
    expect(screen.getByText('32 GB')).toBeInTheDocument();
    expect(container.querySelector('script')).toBeNull();
  });

  it('lọc và giới hạn tối đa 5 variantIds hợp lệ từ sự kiện ngữ cảnh', () => {
    expect(contextVariantIds({ variantIds: [10, 10, -1, 0, 'abc', 20, 30, 40, 50, 60] })).toEqual([10, 20, 30, 40, 50]);
    expect(contextVariantIds(null)).toEqual([]);
  });
});
