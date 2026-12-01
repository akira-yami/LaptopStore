import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeAll, describe, expect, it, vi } from 'vitest';
import { aiApi } from '../api/aiApi';
import { AIChatWidget } from './AIChatWidget';

const account = vi.hoisted(() => ({ user: null as { id: number } | null }));
vi.mock('@/app/providers/AuthProvider', () => ({ useAuth: () => ({ user: account.user }) }));

vi.mock('../api/aiApi', () => ({
  aiApi: {
    contextualChat: vi.fn(),
  },
}));

describe('AIChatWidget', () => {
  beforeAll(() => {
    Element.prototype.scrollIntoView = vi.fn();
  });

  const renderWidget = () =>
    render(
      <MemoryRouter>
        <AIChatWidget />
      </MemoryRouter>,
    );

  it('hiển thị nút mở AI Chatbot cùng nút hỗ trợ Zalo và Telegram từ Ladux khi đang đóng', () => {
    renderWidget();

    expect(screen.getByRole('button', { name: 'Chat với Ladux' })).toBeInTheDocument();

    const zaloLink = screen.getByRole('link', { name: /zalo/i });
    expect(zaloLink).toHaveAttribute('href', 'https://zalo.me/0352060306');
    expect(zaloLink).toHaveAttribute('target', '_blank');
    expect(zaloLink).toHaveAttribute('rel', 'noopener noreferrer');

    const telegramLink = screen.getByRole('link', { name: /telegram/i });
    expect(telegramLink).toHaveAttribute('href', 'https://t.me/phananhkhang');
    expect(telegramLink).toHaveAttribute('target', '_blank');
    expect(telegramLink).toHaveAttribute('rel', 'noopener noreferrer');
  });

  it('mở hộp thoại chat ẩn cụm nút nổi, gửi câu hỏi và hiển thị thẻ sản phẩm rồi đóng bằng Escape', async () => {
    vi.mocked(aiApi.contextualChat).mockResolvedValueOnce({
      text: '**ASUS ROG Strix G16** rất phù hợp cho gaming.',
      products: [
        {
          productId: 10,
          variantId: 101,
          name: 'ASUS ROG Strix G16',
          price: 34990000,
          imageUrl: '/uploads/rog.jpg',
        },
      ],
    });

    renderWidget();

    fireEvent.click(screen.getByRole('button', { name: 'Chat với Ladux' }));

    expect(screen.getByRole('dialog', { name: 'Ladux, trợ lý AI của LaptopStore' })).toBeInTheDocument();
    expect(screen.getByText(/mình là Ladux/i)).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /zalo/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /telegram/i })).not.toBeInTheDocument();

    expect(screen.getByRole('button', { name: /đơn hàng/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /nhãn hiệu|thương hiệu/i })).toBeInTheDocument();

    const input = screen.getByLabelText('Câu hỏi cho Ladux');
    fireEvent.change(input, { target: { value: 'Tư vấn laptop gaming RTX 4060' } });
    fireEvent.click(screen.getByRole('button', { name: 'Gửi' }));

    await waitFor(() => {
      expect(aiApi.contextualChat).toHaveBeenCalledWith(
        'Tư vấn laptop gaming RTX 4060',
        expect.any(String),
        [],
      );
    });

    expect(await screen.findByText(/rất phù hợp cho gaming/i)).toBeInTheDocument();
    expect(screen.getAllByText('ASUS ROG Strix G16')).toHaveLength(2);

    fireEvent.keyDown(window, { key: 'Escape' });
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: /zalo/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /telegram/i })).toBeInTheDocument();
  });

  it('ẩn lịch sử và bỏ phản hồi đang chờ khi tài khoản thay đổi', async () => {
    account.user = { id: 1 };
    try {
      let resolveResponse!: (response: Awaited<ReturnType<typeof aiApi.contextualChat>>) => void;
      vi.mocked(aiApi.contextualChat).mockImplementationOnce(() => new Promise((resolve) => { resolveResponse = resolve; }));
      const widget = renderWidget();
      fireEvent.click(screen.getByRole('button', { name: 'Chat với Ladux' }));
      fireEvent.change(screen.getByLabelText('Câu hỏi cho Ladux'), { target: { value: 'Đơn của tài khoản cũ' } });
      fireEvent.click(screen.getByRole('button', { name: 'Gửi' }));
      expect(screen.getByText('Đơn của tài khoản cũ')).toBeInTheDocument();

      account.user = { id: 2 };
      widget.rerender(<MemoryRouter><AIChatWidget /></MemoryRouter>);
      await act(async () => resolveResponse({ text: 'Phản hồi riêng tư cũ', products: [] }));

      expect(screen.queryByText('Đơn của tài khoản cũ')).not.toBeInTheDocument();
      expect(screen.queryByText('Phản hồi riêng tư cũ')).not.toBeInTheDocument();
    } finally {
      account.user = null;
    }
  });
});
