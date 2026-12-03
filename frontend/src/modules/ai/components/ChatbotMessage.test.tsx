import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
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

  it('chỉ cho phép liên kết nội bộ và kênh hỗ trợ đã cấu hình', () => {
    render(<ChatbotMessage text={
      '[Máy trong shop](/products/10) [Zalo](https://zalo.me/0352060306) '
      + '[Trang lạ](https://example.org) [Phishing](//example.org) '
      + '[Giả nội bộ](' + window.location.origin + '//example.org)'
    } />);

    expect(screen.getByRole('link', { name: 'Máy trong shop' })).toHaveAttribute('href', window.location.origin + '/products/10');
    expect(screen.getByRole('link', { name: 'Zalo' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Trang lạ' })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Phishing' })).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Giả nội bộ' })).toHaveAttribute('href', window.location.origin + '//example.org');
  });

  it('bọc khối mã/JSON trong chatbot-code-block và cấu hình xuống dòng cho pre/code và khung chat', () => {
    const jsonBlock = [
      'Thông tin máy:',
      '',
      '```json',
      '{',
      '  "name": "Acer Gaming Aspire 7 A715-59G-59RD Core 5 210H / RTX 3050 4GB / 16GB / 512GB"',
      '}',
      '```',
    ].join('\n');

    const { container } = render(<ChatbotMessage text={jsonBlock} />);
    const pre = container.querySelector('pre.chatbot-code-block');
    expect(pre).not.toBeNull();
    expect(pre?.querySelector('code')?.textContent).toContain('Acer Gaming Aspire 7 A715-59G-59RD');

    const messageCss = readFileSync(resolve(__dirname, './ChatbotMessage.css'), 'utf8');
    const widgetCss = readFileSync(resolve(__dirname, './AIChatWidget.css'), 'utf8');
    const indexCss = readFileSync(resolve(__dirname, '../../../index.css'), 'utf8');

    expect(messageCss).toMatch(/\.chatbot-code-block[\s\S]*white-space:\s*pre-wrap/);
    expect(messageCss).toMatch(/\.chatbot-code-block[\s\S]*overflow-wrap:\s*anywhere/);
    expect(widgetCss).toMatch(/\.chat-panel-thread[\s\S]*min-width:\s*0/);
    expect(widgetCss).toMatch(/\.chat-panel \.chat-message[\s\S]*min-width:\s*0/);
    expect(indexCss).toMatch(/\.chat-message\s*\{[^}]*min-width:\s*0/);
    expect(indexCss).toMatch(/\.chat-message\s*\{[^}]*overflow-wrap:\s*anywhere/);
  });
});
