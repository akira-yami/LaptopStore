import { apiClient } from '@/services/api/apiClient';

export type DiscoveryMode = 'BEST_SELLER' | 'FEATURED' | 'SEARCH';

export interface SuggestionProduct {
  productId: number;
  variantId: number | null;
  name: string;
  price: number | null;
  imageUrl: string | null;
  available: boolean;
}

export interface DiscoverySuggestions {
  mode: DiscoveryMode;
  suggestedQueries: string[];
  products: SuggestionProduct[];
}

export type SuggestionLoader = (query: string, signal: AbortSignal) => Promise<DiscoverySuggestions>;

export const discoveryApi = {
  suggest: async (q: string, signal?: AbortSignal): Promise<DiscoverySuggestions> => {
    const response = await apiClient.get<DiscoverySuggestions>('/discovery/suggestions', {
      params: q.trim() ? { q: q.trim() } : {},
      signal,
    });
    return response.data;
  },
};
