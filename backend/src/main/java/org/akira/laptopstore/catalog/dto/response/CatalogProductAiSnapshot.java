package org.akira.laptopstore.catalog.dto.response;

import java.util.List;

/** Read-only catalog product snapshot for AI embedding indexing and RAG resolution. */
public record CatalogProductAiSnapshot(
        Long productId,
        String name,
        String description,
        Long brandId,
        String brandName,
        Long categoryId,
        String categoryName,
        String cpu,
        String gpu,
        String display,
        String battery,
        String weight,
        String os,
        boolean active,
        String imageUrl,
        List<CatalogVariantAiSnapshot> variants
) {
}
