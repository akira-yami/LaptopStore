package org.akira.laptopstore.ai.service.result;

import org.akira.laptopstore.ai.dto.ContextualChatResponse.ProductCard;

import java.util.List;

public record ChatbotContext(String description, List<ProductCard> products) {
}
