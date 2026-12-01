import type { VariantSnapshot } from '../types/catalog';

export const isSellableVariant = (variant: VariantSnapshot) =>
  (!variant.status || variant.status.toUpperCase() === 'ACTIVE') && variant.quantity > 0;

export const hasValidDiscount = (price?: number | null, discountPrice?: number | null): boolean =>
  price != null && discountPrice != null && discountPrice > 0 && discountPrice < price;

export const getEffectivePrice = (variant: Pick<VariantSnapshot, 'price' | 'discountPrice'>): number =>
  hasValidDiscount(variant.price, variant.discountPrice) ? Number(variant.discountPrice) : variant.price;

export const getDiscountPercent = (price?: number | null, discountPrice?: number | null): number | null => {
  if (!hasValidDiscount(price, discountPrice) || !price) return null;
  const pct = Math.round(((price - Number(discountPrice)) / price) * 100);
  return pct > 0 ? pct : null;
};
