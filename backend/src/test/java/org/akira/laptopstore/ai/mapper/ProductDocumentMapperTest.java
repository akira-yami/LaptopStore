package org.akira.laptopstore.ai.mapper;

import org.akira.laptopstore.catalog.dto.response.CatalogProductAiSnapshot;
import org.akira.laptopstore.catalog.dto.response.CatalogVariantAiSnapshot;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ProductDocumentMapperTest {

    private final ProductDocumentMapper mapper = new ProductDocumentMapper();

    @Test
    void documentIdIsDeterministicUuidPerProduct() {
        String first = ProductDocumentMapper.documentId(42L);
        String second = ProductDocumentMapper.documentId(42L);
        String other = ProductDocumentMapper.documentId(43L);

        assertThat(first).isEqualTo(second);
        assertThat(first).isNotEqualTo(other);
        assertThat(UUID.fromString(first)).isNotNull();
    }

    @Test
    void toDocumentIncludesSpecsPriceRangeVariantsAndRichMetadata() {
        CatalogVariantAiSnapshot v1 = new CatalogVariantAiSnapshot(
                101L, 10L, "ASUS ROG Strix G16", "ROG-G16-16",
                "16GB DDR5", "512GB SSD", "Xám",
                BigDecimal.valueOf(34_990_000), 4, true, true,
                "Intel Core i7-13650HX", "RTX 4060 8GB", "16 inch QHD+ 165Hz",
                "90Wh", "2.5 kg", "Windows 11", "/uploads/rog.jpg", BigDecimal.valueOf(34_990_000), null
        );
        CatalogVariantAiSnapshot v2 = new CatalogVariantAiSnapshot(
                102L, 10L, "ASUS ROG Strix G16", "ROG-G16-32",
                "32GB DDR5", "1TB SSD", "Đen",
                BigDecimal.valueOf(39_990_000), 0, true, true,
                "Intel Core i7-13650HX", "RTX 4060 8GB", "16 inch QHD+ 165Hz",
                "90Wh", "2.5 kg", "Windows 11", "/uploads/rog.jpg", BigDecimal.valueOf(39_990_000), null
        );
        CatalogVariantAiSnapshot inactiveVariant = new CatalogVariantAiSnapshot(
                103L, 10L, "ASUS ROG Strix G16", "ROG-G16-OLD",
                "8GB", "256GB", "Bạc",
                BigDecimal.valueOf(29_000_000), 2, false, true,
                "Intel Core i7-13650HX", "RTX 4060 8GB", "16 inch QHD+ 165Hz",
                "90Wh", "2.5 kg", "Windows 11", "/uploads/rog.jpg", BigDecimal.valueOf(29_000_000), null
        );
        CatalogProductAiSnapshot snapshot = new CatalogProductAiSnapshot(
                10L,
                "ASUS ROG Strix G16",
                "Laptop gaming hiệu năng cao",
                3L,
                "ASUS",
                5L,
                "Laptop Gaming",
                "Intel Core i7-13650HX",
                "RTX 4060 8GB",
                "16 inch QHD+ 165Hz",
                "90Wh",
                "2.5 kg",
                "Windows 11",
                true,
                "/uploads/rog.jpg",
                List.of(v1, v2, inactiveVariant)
        );

        Document doc = mapper.toDocument(snapshot);

        assertThat(doc.getId()).isEqualTo(ProductDocumentMapper.documentId(10L));
        assertThat(doc.getMetadata())
                .containsEntry("type", "product")
                .containsEntry("productId", 10L)
                .containsEntry("brandId", 3L)
                .containsEntry("brandName", "ASUS")
                .containsEntry("categoryId", 5L)
                .containsEntry("categoryName", "Laptop Gaming");
        assertThat(doc.getText())
                .contains("ASUS ROG Strix G16")
                .contains("Thương hiệu: ASUS")
                .contains("Danh mục: Laptop Gaming")
                .contains("ROG-G16-16", "ROG-G16-32")
                .contains("16GB DDR5")
                .doesNotContain("34990000", "39990000", "Còn hàng", "Hết hàng")
                .doesNotContain("ROG-G16-OLD");
    }
}
