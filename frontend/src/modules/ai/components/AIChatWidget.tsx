import assistantAvatar from '@/assets/icons/assistant-avatar.svg';
import { formatMoney, Icon } from '@/components/ui';
import { env } from '@/config/env';
import { resolveImageUrl } from '@/utils/image';
import React, { useEffect, useRef, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useAIChat } from '../hooks/useAIChat';
import { OPEN_ASSISTANT_EVENT } from './chatbotContext';
import { ChatbotMessage } from './ChatbotMessage';

const INVITATION_DELAY_MS = 30_000;
const INVITATION_SESSION_KEY = 'laptopstore.chat.invitation-handled';

const QUICK_PROMPTS = [
  'Tư vấn laptop đồ họa hoặc lập trình tầm 25 triệu',
  'Kiểm tra trạng thái đơn hàng của tôi',
  'Cửa hàng đang có những thương hiệu và loại laptop nào?',
  'Hôm nay có mã giảm giá hay khuyến mãi nào không?',
];

export const AIChatWidget: React.FC = () => {
  const navigate = useNavigate();
  const location = useLocation();
  const [isOpen, setIsOpen] = useState(false);
  const [showInvitation, setShowInvitation] = useState(false);
  const [input, setInput] = useState('');
  const { messages, loading, send, variantIds, clearContext } = useAIChat(
    'Xin chào! Mình là trợ lý AI của LaptopStore. Mình có thể tư vấn sản phẩm theo nhãn hiệu, loại máy, kiểm tra đơn hàng của bạn hoặc xem khuyến mãi hôm nay.',
  );
  const endRef = useRef<HTMLDivElement>(null);
  const invitationHandled = useRef(false);
  const canInvite = !/^\/(?:checkout|payment|vnpay|ai-assistant)(?:\/|$)/.test(location.pathname);

  useEffect(() => {
    if (!canInvite || isOpen || invitationHandled.current) return;
    try {
      if (window.sessionStorage.getItem(INVITATION_SESSION_KEY)) return;
    } catch {
      // The ref still limits the invitation when browser storage is unavailable.
    }

    const timer = window.setTimeout(() => {
      invitationHandled.current = true;
      try {
        window.sessionStorage.setItem(INVITATION_SESSION_KEY, '1');
      } catch {
        // The invitation can still be shown for this visit.
      }
      setShowInvitation(true);
    }, INVITATION_DELAY_MS);

    return () => window.clearTimeout(timer);
  }, [canInvite, isOpen]);

  const openChat = React.useCallback(() => {
    invitationHandled.current = true;
    try {
      window.sessionStorage.setItem(INVITATION_SESSION_KEY, '1');
    } catch {
      // The invitation is suppressed for the mounted widget.
    }
    setShowInvitation(false);
    setIsOpen(true);
  }, []);

  useEffect(() => {
    window.addEventListener(OPEN_ASSISTANT_EVENT, openChat);
    return () => window.removeEventListener(OPEN_ASSISTANT_EVENT, openChat);
  }, [openChat]);

  useEffect(() => {
    setIsOpen(false);
    setShowInvitation(false);
  }, [location.pathname]);

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape' && isOpen) setIsOpen(false);
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [isOpen]);

  useEffect(() => {
    if (isOpen) endRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages, isOpen, loading]);

  const submit = (text: string) => {
    void send(text);
    setInput('');
  };

  return (
    <div className="chat-fab">
      {isOpen ? (
        <div className="chat-panel" role="dialog" aria-label="Trợ lý AI LaptopStore">
          <div className="chat-panel-head">
            <img className="assistant-avatar" src={assistantAvatar} alt="" width={40} height={40} />
            <div style={{ flex: 1 }}>
              <strong style={{ display: 'block', fontSize: 13 }}>Trợ lý AI LaptopStore</strong>
              <small className="muted">Spring AI · Sản phẩm, thương hiệu &amp; đơn hàng</small>
            </div>
            <Link to="/ai-assistant" className="icon-btn" aria-label="Mở trang tư vấn" onClick={() => setIsOpen(false)}>
              <Icon name="grid" />
            </Link>
            <button type="button" className="icon-btn" aria-label="Đóng trợ lý" onClick={() => setIsOpen(false)}>
              <Icon name="close" />
            </button>
          </div>

          {variantIds.length > 0 && (
            <div
              className="row between"
              style={{
                padding: '8px 14px',
                background: 'var(--soft)',
                borderBottom: '1px solid var(--line)',
                fontSize: 11,
                color: 'var(--orange)',
              }}
            >
              <span>Đang tư vấn {variantIds.length} cấu hình từ SmartFit / So sánh</span>
              <button
                type="button"
                onClick={clearContext}
                style={{ border: 0, background: 'transparent', color: 'inherit', fontWeight: 700, textDecoration: 'underline', cursor: 'pointer' }}
                aria-label="Xóa ngữ cảnh cấu hình"
              >
                Xóa
              </button>
            </div>
          )}

          <div className="chat-quick">
            {QUICK_PROMPTS.map((q) => (
              <button key={q} type="button" disabled={loading} onClick={() => submit(q)}>
                {q}
              </button>
            ))}
          </div>

          <div className="chat-messages" aria-live="polite">
            {messages.map((m) => (
              <div key={m.id} className={`chat-message ${m.sender === 'user' ? 'user' : ''}`}>
                {m.sender === 'assistant' ? <ChatbotMessage text={m.text} /> : <div>{m.text}</div>}

                {m.products && m.products.length > 0 && (
                  <div style={{ marginTop: 10, paddingTop: 8, borderTop: '1px solid var(--line)', display: 'flex', flexDirection: 'column', gap: 6 }}>
                    {m.products.map((prod) => (
                      <button
                        type="button"
                        key={`${prod.productId}-${prod.variantId}`}
                        onClick={() => {
                          setIsOpen(false);
                          navigate(`/products/${prod.productId}?variantId=${prod.variantId}`);
                        }}
                        style={{
                          display: 'flex',
                          alignItems: 'center',
                          gap: 8,
                          width: '100%',
                          padding: 8,
                          borderRadius: 10,
                          border: '1px solid var(--line)',
                          background: 'var(--surface)',
                          textAlign: 'left',
                          cursor: 'pointer',
                        }}
                      >
                        <div style={{ width: 40, height: 34, borderRadius: 6, background: 'var(--photo)', overflow: 'hidden', flexShrink: 0, display: 'flex', alignItems: 'center', justifyContent: 'center' }}>
                          {prod.imageUrl ? (
                            <img src={resolveImageUrl(prod.imageUrl)} alt={prod.name} style={{ width: '100%', height: '100%', objectFit: 'contain' }} />
                          ) : (
                            <Icon name="laptop" />
                          )}
                        </div>
                        <div style={{ flex: 1, minWidth: 0 }}>
                          <div style={{ fontSize: 12, fontWeight: 600, color: 'var(--ink)', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                            {prod.name}
                          </div>
                          <div style={{ fontSize: 12, fontWeight: 700, color: 'var(--orange)' }}>
                            {formatMoney(prod.price)}
                          </div>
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
            <div ref={endRef} />
          </div>

          <form
            className="chat-compose"
            style={{ padding: 12 }}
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
              placeholder="Hỏi về laptop, nhãn hiệu, đơn hàng..."
              aria-label="Câu hỏi cho trợ lý AI"
              disabled={loading}
            />
            <button type="submit" className="btn primary" disabled={loading || !input.trim()} aria-label="Gửi">
              <Icon name="send" />
            </button>
          </form>
        </div>
      ) : (
        <div className="chat-fab-stack">
          <div className="chat-launcher">
            {canInvite && showInvitation && (
              <div className="chat-invitation">
                <button type="button" className="icon-btn chat-invitation-close" aria-label="Đóng lời mời tư vấn" onClick={() => setShowInvitation(false)}>
                  <Icon name="close" />
                </button>
                <button type="button" className="chat-invitation-message" aria-haspopup="dialog" onClick={openChat}>
                  Mình giúp chọn máy nhé?
                </button>
              </div>
            )}
            <button type="button" className="chat-fab-btn" aria-label="Tư vấn AI" aria-haspopup="dialog" onClick={openChat}>
              <img className="assistant-avatar" src={assistantAvatar} alt="" width={34} height={34} />
            </button>
          </div>

          <a
            href={env.zaloSupportUrl}
            target="_blank"
            rel="noopener noreferrer"
            aria-label="Hỗ trợ qua Zalo"
            title="Hỗ trợ qua Zalo"
            className="chat-social-btn zalo"
          >
            <svg viewBox="0 0 118 60" fill="none" xmlns="http://www.w3.org/2000/svg" width="28" height="28" aria-hidden="true">
              <path
                d="M14 15H38L20 41H38V47H14V41L32 21H14V15Z M53 23C46.5 23 41 28.5 41 35C41 41.5 46.5 47 53 47C56.2 47 59.1 45.7 61 43.6V47H66V23H61V26.4C59.1 24.3 56.2 23 53 23ZM54 28.5C57.6 28.5 60.5 31.4 60.5 35C60.5 38.6 57.6 41.5 54 41.5C50.4 41.5 47.5 38.6 47.5 35C47.5 31.4 50.4 28.5 54 28.5Z M70 15H75.5V47H70V15Z M91 23C84.4 23 79 28.4 79 35C79 41.6 84.4 47 91 47C97.6 47 103 41.6 103 35C103 28.4 97.6 23 91 23ZM91 28.5C94.6 28.5 97.5 31.4 97.5 35C97.5 38.6 94.6 41.5 91 41.5C87.4 41.5 84.5 38.6 84.5 35C84.5 31.4 87.4 28.5 91 28.5Z"
                fill="#FFFFFF"
              />
            </svg>
          </a>

          <a
            href={env.telegramSupportUrl}
            target="_blank"
            rel="noopener noreferrer"
            aria-label="Hỗ trợ qua Telegram"
            title="Hỗ trợ qua Telegram"
            className="chat-social-btn telegram"
          >
            <svg viewBox="0 20 200 220" fill="none" xmlns="http://www.w3.org/2000/svg" width="26" height="26" aria-hidden="true">
              <path
                d="M98 175c-3.887 0-3.227-1.464-4.568-5.17l-11.56-38.016 88.665-52.616c4.077-2.705.882-4.215-3.568-1.576l-109.52 69.176-35.313-11.036c-7.68-2.4-7.808-7.68 1.6-11.36l138.08-53.2c6.4-2.4 12 1.44 9.6 11.2l-23.52 110.88c-1.76 8.32-6.72 10.4-13.6 6.56l-38.88-28.64-18.72 18.08c-2.08 2.08-3.84 3.84-7.84 3.84z"
                fill="#ffffff"
              />
            </svg>
          </a>
        </div>
      )}
    </div>
  );
};
