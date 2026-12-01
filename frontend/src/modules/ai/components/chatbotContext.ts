/** Sự kiện giao tiếp nội bộ giữa SmartFit/SmartCompare và trợ lý Chatbot AI. */
export const RECOMMENDATION_CONTEXT_EVENT = 'laptopstore:recommendation-context';
export const OPEN_ASSISTANT_EVENT = 'laptopstore:open-assistant';

export function contextVariantIds(detail: unknown): number[] {
  if (!detail || typeof detail !== 'object' || !('variantIds' in detail) || !Array.isArray(detail.variantIds)) {
    return [];
  }
  return [
    ...new Set(
      detail.variantIds.filter(
        (value): value is number =>
          typeof value === 'number' && Number.isSafeInteger(value) && value > 0 && value <= 9_007_199_254_740_991,
      ),
    ),
  ].slice(0, 5);
}

export function publishRecommendationContext(variantIds: number[], productIds: number[] = []): void {
  window.dispatchEvent(new CustomEvent(RECOMMENDATION_CONTEXT_EVENT, { detail: { variantIds, productIds } }));
}

export function openAssistant(): void {
  window.dispatchEvent(new CustomEvent(OPEN_ASSISTANT_EVENT));
}
