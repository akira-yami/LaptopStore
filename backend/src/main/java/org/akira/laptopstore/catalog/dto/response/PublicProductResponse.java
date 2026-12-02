package org.akira.laptopstore.catalog.dto.response;

import lombok.Builder;
import lombok.Data;

import java.util.List;

/*
 * =========================================================================
 * [PublicProductResponse]:
 * - Phiên bản công khai của ProductResponse dùng cho /api/v1/products.
 * - Chỉ chứa biến thể ACTIVE qua PublicVariantSnapshot (không tồn kho, không status).
 * =========================================================================
 */
@Data
@Builder
public class PublicProductResponse {
    private Long id;
    private String name, description, status, brandName, categoryName;
    private ProductSpecificationDto specification;
    private List<ProductImageDto> images;
    private List<PublicVariantSnapshot> variants;
}
