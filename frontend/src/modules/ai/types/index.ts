export interface AIChatRequest {
  prompt: string;
  systemInstruction?: string;
}

export interface AIChatResponse {
  reply: string;
  model: string;
  executionTimeMs: number;
}

export interface ChatbotProductCard {
  productId: number;
  variantId: number;
  name: string;
  price: number;
  imageUrl: string | null;
}

export interface ContextualChatResponse {
  text: string;
  products: ChatbotProductCard[];
}

export interface ChatMessage {
  id: string;
  sender: 'user' | 'assistant';
  text: string;
  timestamp: string;
  products?: ChatbotProductCard[];
}

export interface EmbeddingStatusResponse {
  vectorStoreReady: boolean;
  activeProductCount: number;
  indexedDocumentCount: number | null;
}
