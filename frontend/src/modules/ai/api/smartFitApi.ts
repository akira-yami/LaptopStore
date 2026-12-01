import { apiClient } from '@/services/api/apiClient';

export type SmartFitPurpose = 'PROGRAMMING' | 'GAMING' | 'DESIGN' | 'OFFICE';
export type SmartFitPriority = 'PERFORMANCE' | 'VALUE' | 'MOBILITY';

export interface SmartFitRequest {
  budgetMax: number;
  purpose: SmartFitPurpose;
  priority: SmartFitPriority;
  minRamGb?: number;
  minSsdGb?: number;
  limit?: number;
}

export interface SmartFitSpecs {
  cpu: string | null;
  gpu: string | null;
  ramGb: number | null;
  ssdGb: number | null;
  weightKg: number | null;
  battery: string | null;
}

export interface SmartFitRecommendation {
  productId: number;
  variantId: number;
  name: string;
  imageUrl: string | null;
  price: number;
  score: number;
  reasons: string[];
  tradeoffs: string[];
  specs: SmartFitSpecs;
}

export interface SmartFitResponse {
  recommendations: SmartFitRecommendation[];
  weights: { purpose: number; budget: number; memory: number; mobility: number };
  disclaimer: string;
}

export const smartFitApi = {
  recommend: async (request: SmartFitRequest, signal?: AbortSignal): Promise<SmartFitResponse> => {
    const response = await apiClient.post<SmartFitResponse>('/smartfit/recommend', request, { signal });
    return response.data;
  },
};
