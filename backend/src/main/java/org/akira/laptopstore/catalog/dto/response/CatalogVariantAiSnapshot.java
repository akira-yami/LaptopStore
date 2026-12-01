package org.akira.laptopstore.catalog.dto.response;

import java.math.BigDecimal;

/** Read-only catalog variant snapshot for AI assistant, RAG, and SmartFit recommendation modules. */
public record CatalogVariantAiSnapshot(
        Long variantId,
        Long productId,
        String productName,
        String sku,
        String ram,
        String storage,
        String color,
        BigDecimal price,
        int quantity,
        boolean active,
        boolean productActive,
        String cpu,
        String gpu,
        String display,
        String battery,
        String weight,
        String os,
        String imageUrl,
        BigDecimal listPrice,
        BigDecimal discountPrice
) {
}
