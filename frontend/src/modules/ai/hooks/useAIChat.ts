import { useAuth } from '@/app/providers/AuthProvider';
import { useCallback, useEffect, useRef, useState } from 'react';
import { aiApi } from '../api/aiApi';
import { contextVariantIds, RECOMMENDATION_CONTEXT_EVENT } from '../components/chatbotContext';
import { ChatMessage } from '../types';

const now = () => new Date().toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' });
const newConversationId = () => globalThis.crypto?.randomUUID?.()
  ?? `chat-${Date.now()}-${Math.random().toString(36).slice(2)}`;

/** Trạng thái hội thoại tư vấn theo danh mục và ngữ cảnh SmartFit hoặc So sánh. */
export const useAIChat = (welcome: string) => {
  const { user } = useAuth();
  const owner = user?.id ?? null;
  const [conversationOwner, setConversationOwner] = useState(owner);
  const [messages, setMessages] = useState<ChatMessage[]>([
    { id: 'welcome', sender: 'assistant', text: welcome, timestamp: now() },
  ]);
  const [loading, setLoading] = useState(false);
  const [variantIds, setVariantIds] = useState<number[]>([]);
  const [conversationId, setConversationId] = useState(newConversationId);
  const requestRef = useRef<string | null>(null);

  const reset = useCallback(() => {
    requestRef.current = null;
    setConversationId(newConversationId());
    setMessages((prev) => prev.slice(0, 1));
    setVariantIds([]);
    setLoading(false);
  }, []);

  useEffect(() => {
    if (owner !== conversationOwner) {
      reset();
      setConversationOwner(owner);
    }
  }, [owner, conversationOwner, reset]);

  useEffect(() => {
    const onContext = (event: Event) => {
      setVariantIds(contextVariantIds((event as CustomEvent<unknown>).detail));
    };
    window.addEventListener(RECOMMENDATION_CONTEXT_EVENT, onContext);
    return () => window.removeEventListener(RECOMMENDATION_CONTEXT_EVENT, onContext);
  }, []);

  const send = useCallback(async (raw: string) => {
    const text = raw.trim();
    if (!text || text.length > 2000 || requestRef.current !== null || owner !== conversationOwner) return;
    requestRef.current = conversationId;
    setMessages((prev) => [...prev, { id: `user-${Date.now()}`, sender: 'user', text, timestamp: now() }]);
    setLoading(true);
    try {
      const response = await aiApi.contextualChat(text, conversationId, variantIds);
      if (requestRef.current !== conversationId) return;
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
      if (requestRef.current !== conversationId) return;
      setMessages((prev) => [
        ...prev,
        {
          id: `err-${Date.now()}`,
          sender: 'assistant',
          text: 'Ladux đang tạm thời không phản hồi. Bạn thử lại sau nhé!',
          timestamp: now(),
        },
      ]);
    } finally {
      if (requestRef.current === conversationId) {
        requestRef.current = null;
        setLoading(false);
      }
    }
  }, [conversationId, owner, conversationOwner, variantIds]);

  const clearContext = useCallback(() => setVariantIds([]), []);

  const sameOwner = owner === conversationOwner;
  return { messages: sameOwner ? messages : messages.slice(0, 1), loading: sameOwner && loading,
    send, reset, variantIds: sameOwner ? variantIds : [], clearContext };
};
