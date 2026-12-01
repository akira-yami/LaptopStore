package org.akira.laptopstore.ai.dto;

import java.math.BigDecimal;
import java.util.List;

public record ContextualChatResponse(String text, List<ProductCard> products) {
    public record ProductCard(Long productId, Long variantId, String name, BigDecimal price, String imageUrl) {
    }
}
