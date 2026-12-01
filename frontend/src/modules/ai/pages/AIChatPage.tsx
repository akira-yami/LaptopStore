import { formatMoney, Icon, PageHeading } from '@/components/ui';
import { env } from '@/config/env';
import { resolveImageUrl } from '@/utils/image';
import React, { useEffect, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ChatbotMessage } from '../components/ChatbotMessage';
import { useAIChat } from '../hooks/useAIChat';

const SUGGESTIONS = [
  'Mình cần laptop văn phòng mỏng nhẹ dưới 20 triệu, pin tốt.',
  'Cửa hàng hiện có những nhãn hiệu và loại sản phẩm nào?',
  'Kiểm tra trạng thái các đơn hàng gần đây của mình.',
  'Hôm nay có mã giảm giá hoặc chương trình khuyến mãi nào áp dụng được không?',
];

export const AIChatPage: React.FC = () => {
  const navigate = useNavigate();
  const { messages, loading, send, reset, variantIds, clearContext } = useAIChat(
    'Chào bạn! Mình là trợ lý AI của LaptopStore. Mình có thể tra cứu trực tiếp laptop theo nhãn hiệu, loại sản phẩm, kiểm tra đơn hàng của bạn và cập nhật mã khuyến mãi đang hiệu lực.',
  );
  const [input, setInput] = useState('');
  const listRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    listRef.current?.scrollTo({ top: listRef.current.scrollHeight, behavior: 'smooth' });
  }, [messages, loading]);

  const submit = (text: string) => {
    void send(text);
    setInput('');
  };

  return (
    <div className="ls-container section">
      <PageHeading
        eyebrow="Trợ lý thông minh · Spring AI Tool Calling &amp; RAG"
        title="Hỏi đáp sản phẩm, đơn hàng &amp; khuyến mãi."
        sub="Trợ lý kết nối trực tiếp danh mục thương hiệu, loại sản phẩm, tồn kho, khuyến mãi và đơn hàng của chính bạn."
        actions={
          <div className="row gap8">
            <Link to="/smartfit" className="btn soft sm">
              <Icon name="sparkles" /> SmartFit &amp; So sánh
            </Link>
            <button type="button" className="btn sm" onClick={reset}>
              <Icon name="refresh" /> Cuộc trò chuyện mới
            </button>
          </div>
        }
      />

      {variantIds.length > 0 && (
        <div
          className="panel row between"
          style={{ marginBottom: 16, padding: '12px 18px', background: 'var(--soft)', borderColor: 'var(--selected-line)' }}
        >
          <span style={{ fontSize: 13, color: 'var(--orange)', fontWeight: 600 }}>
            Đang tư vấn theo ngữ cảnh {variantIds.length} cấu hình từ SmartFit / So sánh
          </span>
          <button type="button" className="btn sm" onClick={clearContext}>
            Xóa ngữ cảnh
          </button>
        </div>
      )}

      <div className="chat-layout">
        <aside className="panel chat-suggestions">
          <h3>Gợi ý câu hỏi</h3>
          {SUGGESTIONS.map((s) => (
            <button key={s} type="button" disabled={loading} onClick={() => submit(s)}>
              {s}
            </button>
          ))}

          <div style={{ marginTop: 18, paddingTop: 14, borderTop: '1px solid var(--line)' }}>
            <h3 style={{ marginBottom: 10 }}>Kênh hỗ trợ trực tiếp</h3>
            <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
              <a
                href={env.zaloSupportUrl}
                target="_blank"
                rel="noopener noreferrer"
                className="btn sm"
                style={{ justifyContent: 'flex-start', background: '#0068ff', color: '#fff', borderColor: '#0068ff' }}
              >
                Chat qua Zalo
              </a>
              <a
                href={env.telegramSupportUrl}
                target="_blank"
                rel="noopener noreferrer"
                className="btn sm"
                style={{ justifyContent: 'flex-start', background: '#2AABEE', color: '#fff', borderColor: '#2AABEE' }}
              >
                Chat qua Telegram
              </a>
            </div>
          </div>
        </aside>
        <div className="chat-box">
          <div className="chat-messages" ref={listRef} aria-live="polite">
            {messages.map((m) => (
              <div key={m.id} className={`chat-message ${m.sender === 'user' ? 'user' : ''}`}>
                {m.sender === 'assistant' ? <ChatbotMessage text={m.text} /> : <div>{m.text}</div>}

                {m.products && m.products.length > 0 && (
                  <div style={{ marginTop: 10, paddingTop: 8, borderTop: '1px solid var(--line)', display: 'grid', gap: 8 }}>
                    {m.products.map((prod) => (
                      <button
                        type="button"
                        key={`${prod.productId}-${prod.variantId}`}
                        onClick={() => navigate(`/products/${prod.productId}?variantId=${prod.variantId}`)}
                        style={{
                          display: 'flex',
                          alignItems: 'center',
                          gap: 10,
                          width: '100%',
                          padding: 10,
                          borderRadius: 10,
                          border: '1px solid var(--line)',
                          background: 'var(--surface)',
                          textAlign: 'left',
                          cursor: 'pointer',
                        }}
                      >
                        <div style={{ width: 48, height: 38, borderRadius: 8, background: 'var(--photo)', overflow: 'hidden', flexShrink: 0, display: 'flex', alignItems: 'center', justifyContent: 'center' }}>
                          {prod.imageUrl ? (
                            <img src={resolveImageUrl(prod.imageUrl)} alt={prod.name} style={{ width: '100%', height: '100%', objectFit: 'contain' }} />
                          ) : (
                            <Icon name="laptop" />
                          )}
                        </div>
                        <div style={{ flex: 1, minWidth: 0 }}>
                          <div style={{ fontSize: 13, fontWeight: 600, color: 'var(--ink)' }}>{prod.name}</div>
                          <div style={{ fontSize: 13, fontWeight: 700, color: 'var(--orange)' }}>{formatMoney(prod.price)}</div>
                        </div>
                      </button>
                    ))}
                  </div>
                )}
                <time>{m.timestamp}</time>
              </div>
            ))}
            {loading && (
              <div className="chat-message">
                <span className="typing">
                  <span />
                  <span />
                  <span />
                </span>
              </div>
            )}
          </div>
          <form
            className="chat-compose"
            onSubmit={(e) => {
              e.preventDefault();
              submit(input);
            }}
          >
            <input
              className="input"
              maxLength={2000}
              value={input}
              onChange={(e) => setInput(e.target.value)}
              placeholder="Ví dụ: Tư vấn laptop ASUS hoặc kiểm tra đơn hàng của mình..."
              aria-label="Câu hỏi cho trợ lý AI"
              disabled={loading}
            />
            <button type="submit" className="btn primary" disabled={loading || !input.trim()}>
              <Icon name="send" /> Gửi
            </button>
          </form>
        </div>
      </div>
    </div>
  );
};
