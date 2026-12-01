import { useCallback, useEffect, useRef, useState } from 'react';
import { aiApi } from '../api/aiApi';
import { contextVariantIds, RECOMMENDATION_CONTEXT_EVENT } from '../components/chatbotContext';
import { ChatMessage } from '../types';

const now = () => new Date().toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' });

/** Trạng thái hội thoại tư vấn theo danh mục và ngữ cảnh SmartFit hoặc So sánh. */
export const useAIChat = (welcome: string) => {
  const [messages, setMessages] = useState<ChatMessage[]>([
    { id: 'welcome', sender: 'assistant', text: welcome, timestamp: now() },
  ]);
  const [loading, setLoading] = useState(false);
  const [variantIds, setVariantIds] = useState<number[]>([]);
  const conversationIdRef = useRef(`chat-${Date.now()}-${Math.random().toString(36).slice(2)}`);

  useEffect(() => {
    const onContext = (event: Event) => {
      setVariantIds(contextVariantIds((event as CustomEvent<unknown>).detail));
    };
    window.addEventListener(RECOMMENDATION_CONTEXT_EVENT, onContext);
    return () => window.removeEventListener(RECOMMENDATION_CONTEXT_EVENT, onContext);
  }, []);

  const send = useCallback(async (raw: string) => {
    const text = raw.trim();
    if (!text || text.length > 2000 || loading) return;
    setMessages((prev) => [...prev, { id: `user-${Date.now()}`, sender: 'user', text, timestamp: now() }]);
    setLoading(true);
    try {
      const response = await aiApi.contextualChat(text, conversationIdRef.current, variantIds);
      setMessages((prev) => [
        ...prev,
        {
          id: `ai-${Date.now()}`,
          sender: 'assistant',
          text: response.text,
          products: response.products,
          timestamp: now(),
        },
      ]);
    } catch {
      setMessages((prev) => [
        ...prev,
        {
          id: `err-${Date.now()}`,
          sender: 'assistant',
          text: 'Xin lỗi, trợ lý AI đang tạm thời không phản hồi. Bạn vui lòng thử lại sau nhé!',
          timestamp: now(),
        },
      ]);
    } finally {
      setLoading(false);
    }
  }, [loading, variantIds]);

  const reset = useCallback(() => {
    conversationIdRef.current = `chat-${Date.now()}-${Math.random().toString(36).slice(2)}`;
    setMessages((prev) => prev.slice(0, 1));
  }, []);

  const clearContext = useCallback(() => setVariantIds([]), []);

  return { messages, loading, send, reset, variantIds, clearContext };
};
