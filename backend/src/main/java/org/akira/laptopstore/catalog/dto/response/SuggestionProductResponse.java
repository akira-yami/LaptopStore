package org.akira.laptopstore.catalog.dto.response;

import java.io.Serializable;
import java.math.BigDecimal;

public record SuggestionProductResponse(
        Long productId,
        Long variantId,
        String name,
        BigDecimal price,
        String imageUrl,
        boolean available
) implements Serializable {
}
