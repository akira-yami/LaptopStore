import { formatMoney, Icon } from '@/components/ui';
import { env } from '@/config/env';
import { assistantAvatarUrl, resolveImageUrl } from '@/utils/image';
import React, { useEffect, useRef, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useAIChat } from '../hooks/useAIChat';
import { OPEN_ASSISTANT_EVENT } from './chatbotContext';
import { ChatbotMessage } from './ChatbotMessage';
import './AIChatWidget.css';

const INVITATION_DELAY_MS = 30_000;
const INVITATION_SESSION_KEY = 'laptopstore.chat.invitation-handled';

const QUICK_PROMPTS = [
  { label: 'Chọn laptop', icon: 'laptop', text: 'Tư vấn laptop đồ họa hoặc lập trình tầm 25 triệu' },
  { label: 'Tra đơn hàng', icon: 'orders', text: 'Kiểm tra trạng thái đơn hàng của tôi' },
  { label: 'Thương hiệu', icon: 'box', text: 'Cửa hàng đang có những thương hiệu và loại laptop nào?' },
  { label: 'Khuyến mãi', icon: 'tag', text: 'Hôm nay có mã giảm giá hay khuyến mãi nào không?' },
] as const;

export const AIChatWidget: React.FC = () => {
  const navigate = useNavigate();
  const location = useLocation();
  const [isOpen, setIsOpen] = useState(false);
  const [showInvitation, setShowInvitation] = useState(false);
  const [input, setInput] = useState('');
  const { messages, loading, send, variantIds, clearContext } = useAIChat(
    'Chào bạn nha! Mình là Ladux — bạn cứ nói tầm giá hoặc việc cần làm, để mình lọc kèo laptop chân ái ngon nhất cho bạn nhé!',
  );
  const panelRef = useRef<HTMLDivElement>(null);
  const launcherRef = useRef<HTMLButtonElement>(null);
  const restoreFocus = useRef(false);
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
    if (isOpen) {
      panelRef.current?.focus({ preventScroll: true });
    } else if (restoreFocus.current) {
      launcherRef.current?.focus({ preventScroll: true });
      restoreFocus.current = false;
    }
  }, [isOpen]);

  const closeChat = React.useCallback(() => {
    restoreFocus.current = true;
    setIsOpen(false);
  }, []);

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape' && isOpen) closeChat();
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [closeChat, isOpen]);

  useEffect(() => {
    if (isOpen && messages.length > 1) {
      const reduceMotion = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
      endRef.current?.scrollIntoView({ behavior: reduceMotion ? 'auto' : 'smooth', block: 'nearest' });
    }
  }, [messages, isOpen, loading]);

  const submit = (text: string) => {
    void send(text);
    setInput('');
  };

  return (
    <div className="chat-fab">
      {isOpen ? (
        <div className="chat-panel" role="dialog" aria-label="Ladux, trợ lý AI của LaptopStore" tabIndex={-1} ref={panelRef}>
          <div className="chat-panel-head">
            <img className="assistant-avatar" src={assistantAvatarUrl} alt="" width={40} height={40} />
            <div className="chat-panel-title">
              <strong>Ladux</strong>
              <small>Trợ lý AI của LaptopStore</small>
            </div>
            <Link to="/ai-assistant" className="chat-panel-action" aria-label="Mở trang tư vấn" title="Mở trang tư vấn" onClick={() => setIsOpen(false)}>
              <Icon name="grid" />
            </Link>
            <button type="button" className="chat-panel-action" aria-label="Đóng trợ lý" title="Đóng trợ lý" onClick={closeChat}>
              <Icon name="close" />
            </button>
          </div>

          {variantIds.length > 0 && (
            <div className="chat-panel-context">
              <span>Đang tư vấn {variantIds.length} cấu hình</span>
              <button
                type="button"
                onClick={clearContext}
                aria-label="Xóa ngữ cảnh cấu hình"
              >
                Xóa
              </button>
            </div>
          )}

          <div className="chat-messages">
            <div className="chat-panel-welcome">
              <h2>Mình có thể giúp gì?</h2>
              <p>{messages[0].text}</p>
              <div className="chat-quick" role="group" aria-label="Câu hỏi gợi ý">
                {QUICK_PROMPTS.map(({ label, icon, text }) => (
                  <button key={label} type="button" disabled={loading} onClick={() => submit(text)}>
                    <Icon name={icon} />
                    {label}
                  </button>
                ))}
              </div>
            </div>
            <div className="chat-panel-thread" role="log" aria-label="Tin nhắn">
              {messages.slice(1).map((m) => (
                <div key={m.id} className={`chat-message ${m.sender === 'user' ? 'user' : ''}`}>
                  {m.sender === 'assistant' ? <ChatbotMessage text={m.text} /> : <div>{m.text}</div>}

                  {m.products && m.products.length > 0 && (
                    <div className="chat-panel-products">
                      {m.products.map((prod) => (
                        <button
                          type="button"
                          key={`${prod.productId}-${prod.variantId}`}
                          onClick={() => {
                            setIsOpen(false);
                            navigate(`/products/${prod.productId}?variantId=${prod.variantId}`);
                          }}
                          className="chat-panel-product"
                        >
                          <span className="chat-panel-product-image">
                            {prod.imageUrl ? (
                              <img src={resolveImageUrl(prod.imageUrl)} alt="" />
                            ) : (
                              <Icon name="laptop" />
                            )}
                          </span>
                          <span className="chat-panel-product-details">
                            <strong>{prod.name}</strong>
                            <span>{formatMoney(prod.price)}</span>
                          </span>
                        </button>
                      ))}
                    </div>
                  )}
                  <time>{m.timestamp}</time>
                </div>
              ))}
              {loading && (
                <div className="chat-panel-loading">
                  <span className="typing" aria-hidden="true">
                    <span />
                    <span />
                    <span />
                  </span>
                  Đang soạn câu trả lời…
                </div>
              )}
              <div ref={endRef} />
            </div>
          </div>

          <form
            className="chat-panel-compose"
            onSubmit={(e) => {
              e.preventDefault();
              submit(input);
            }}
          >
            <input
              maxLength={2000}
              value={input}
              onChange={(e) => setInput(e.target.value)}
              placeholder="Nhập câu hỏi của bạn…"
              aria-label="Câu hỏi cho Ladux"
              disabled={loading}
            />
            <button type="submit" disabled={loading || !input.trim()} aria-label="Gửi">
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
            <button ref={launcherRef} type="button" className="chat-fab-btn" aria-label="Chat với Ladux" aria-haspopup="dialog" onClick={openChat}>
              <img className="assistant-avatar" src={assistantAvatarUrl} alt="" width={34} height={34} />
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
