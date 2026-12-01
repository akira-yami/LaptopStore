import { apiClient } from '@/services/api/apiClient';
import { AIChatRequest, AIChatResponse, ContextualChatResponse, EmbeddingStatusResponse } from '../types';

export const aiApi = {
  chat: async (request: AIChatRequest): Promise<AIChatResponse> => {
    const response = await apiClient.post<AIChatResponse>('/ai/chat', request);
    return response.data;
  },

  contextualChat: async (
    query: string,
    conversationId: string,
    variantIds: number[] = [],
  ): Promise<ContextualChatResponse> => {
    const response = await apiClient.post<ContextualChatResponse>('/chatbot/contextual-chat', {
      query,
      conversationId,
      variantIds,
    });
    return response.data;
  },

  indexProduct: async (productId: number): Promise<void> => {
    await apiClient.post(`/admin/chatbot/index-product/${productId}`);
  },

  deleteProductEmbedding: async (productId: number): Promise<void> => {
    await apiClient.delete(`/admin/chatbot/index-product/${productId}`);
  },

  indexAllProducts: async (): Promise<number> => {
    const response = await apiClient.post<number>('/admin/chatbot/index-all');
    return response.data;
  },

  getEmbeddingStatus: async (): Promise<EmbeddingStatusResponse> => {
    const response = await apiClient.get<EmbeddingStatusResponse>('/admin/chatbot/embedding-status');
    return response.data;
  },
};
