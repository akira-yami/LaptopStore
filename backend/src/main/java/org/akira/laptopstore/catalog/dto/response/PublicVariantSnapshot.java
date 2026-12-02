package org.akira.laptopstore.catalog.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;

/*
 * =========================================================================
 * [PublicVariantSnapshot]:
 * - Biến thể hiển thị ở kênh công khai (storefront).
 * - KHÔNG expose tồn kho nội bộ (quantity) và trạng thái kinh doanh (status/active).
 * - Chỉ phơi ra cờ `inStock` được suy diễn từ quantity > 0, đủ để UI hiển thị còn/hết hàng.
 * =========================================================================
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PublicVariantSnapshot {
    private Long id;
    private String sku, ram, storage, color;
    private BigDecimal price;
    private BigDecimal discountPrice;
    private boolean inStock;
}
