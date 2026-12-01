package org.akira.laptopstore.ai.mapper;

import org.akira.laptopstore.catalog.dto.response.CatalogProductAiSnapshot;
import org.akira.laptopstore.catalog.dto.response.CatalogVariantAiSnapshot;
import org.springframework.ai.document.Document;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Component
public class ProductDocumentMapper {

    public static String documentId(Long productId) {
        if (productId == null || productId <= 0) {
            throw new IllegalArgumentException("productId must be positive");
        }
        return UUID.nameUUIDFromBytes(("laptopstore:product:" + productId).getBytes(StandardCharsets.UTF_8)).toString();
    }

    public Document toDocument(CatalogProductAiSnapshot product) {
        StringBuilder text = new StringBuilder();

        text.append("Tên sản phẩm: ").append(product.name()).append('\n');
        append(text, "Thương hiệu", product.brandName());
        append(text, "Danh mục", product.categoryName());
        append(text, "Mô tả", product.description());
        append(text, "CPU", product.cpu());
        append(text, "GPU", product.gpu());
        append(text, "Màn hình", product.display());
        append(text, "Pin", product.battery());
        append(text, "Trọng lượng", product.weight());
        append(text, "Hệ điều hành", product.os());

        List<CatalogVariantAiSnapshot> activeVariants = product.variants() == null
                ? List.of()
                : product.variants().stream()
                        .filter(v -> v != null && v.active())
                        .toList();

        if (!activeVariants.isEmpty()) {
            List<BigDecimal> prices = activeVariants.stream()
                    .map(CatalogVariantAiSnapshot::price)
                    .filter(p -> p != null && p.signum() > 0)
                    .sorted(Comparator.naturalOrder())
                    .toList();
            if (!prices.isEmpty()) {
                BigDecimal minPrice = prices.getFirst();
                BigDecimal maxPrice = prices.getLast();
                text.append("Khoảng giá (VND): ").append(minPrice.toPlainString());
                if (maxPrice.compareTo(minPrice) > 0) {
                    text.append(" - ").append(maxPrice.toPlainString());
                }
                text.append('\n');
            }

            text.append("Các cấu hình:\n");
            for (CatalogVariantAiSnapshot variant : activeVariants) {
                text.append("- RAM: ").append(variant.ram() != null ? variant.ram() : "N/A")
                        .append(", Ổ cứng: ").append(variant.storage() != null ? variant.storage() : "N/A");
                if (variant.color() != null && !variant.color().isBlank()) {
                    text.append(", màu: ").append(variant.color());
                }
                if (variant.price() != null && variant.price().signum() > 0) {
                    text.append(", giá: ").append(variant.price().toPlainString()).append(" VND");
                }
                text.append(", trạng thái: ").append(variant.quantity() > 0 ? "Còn hàng" : "Hết hàng");
                text.append('\n');
            }
        }

        Document.Builder builder = Document.builder()
                .id(documentId(product.productId()))
                .text(text.toString())
                .metadata("type", "product")
                .metadata("productId", product.productId());
        if (product.brandId() != null) {
            builder.metadata("brandId", product.brandId());
        }
        if (product.brandName() != null && !product.brandName().isBlank()) {
            builder.metadata("brandName", product.brandName());
        }
        if (product.categoryId() != null) {
            builder.metadata("categoryId", product.categoryId());
        }
        if (product.categoryName() != null && !product.categoryName().isBlank()) {
            builder.metadata("categoryName", product.categoryName());
        }
        return builder.build();
    }

    private void append(StringBuilder builder, String field, String value) {
        if (value != null && !value.isBlank()) {
            builder.append(field).append(": ").append(value).append('\n');
        }
    }
}
