package org.akira.laptopstore.ai.dto;

public record EmbeddingStatusResponse(
        boolean vectorStoreReady,
        long activeProductCount,
        Long indexedDocumentCount
) {
}
