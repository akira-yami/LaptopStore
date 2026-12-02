package org.akira.laptopstore.catalog.mapper;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import org.akira.laptopstore.catalog.dto.response.ProductImageDto;
import org.akira.laptopstore.catalog.dto.response.ProductResponse;
import org.akira.laptopstore.catalog.dto.response.ProductSpecificationDto;
import org.akira.laptopstore.catalog.dto.response.ProductSummaryResponse;
import org.akira.laptopstore.catalog.dto.response.PublicProductResponse;
import org.akira.laptopstore.catalog.dto.response.PublicVariantSnapshot;
import org.akira.laptopstore.catalog.dto.response.VariantSnapshot;
import org.akira.laptopstore.catalog.entity.Product;
import org.akira.laptopstore.catalog.entity.ProductImage;
import org.akira.laptopstore.catalog.entity.ProductSpecification;
import org.akira.laptopstore.catalog.entity.ProductVariant;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface ProductMapper {

    @Mapping(source = "brand.name", target = "brandName")
    @Mapping(source = "category.name", target = "categoryName")
    @Mapping(target = "thumbnailImage", expression = "java(this.getThumbnail(product))")
    @Mapping(target = "imageUrls", expression = "java(this.getImageUrls(product))")
    @Mapping(target = "startingPrice", expression = "java(this.getStartingPrice(product))")
    @Mapping(target = "originalPrice", expression = "java(this.getOriginalPrice(product))")
    @Mapping(target = "discountPercent", expression = "java(this.getDiscountPercent(product))")
    @Mapping(source = "specification.cpu", target = "cpu")
    @Mapping(source = "specification.gpu", target = "gpu")
    @Mapping(source = "specification.screenSize", target = "screenSize")
    @Mapping(source = "specification.screenResolution", target = "screenResolution")
    @Mapping(source = "specification.refreshRate", target = "refreshRate")
    @Mapping(source = "specification.battery", target = "battery")
    @Mapping(target = "averageRating", ignore = true)
    @Mapping(target = "reviewCount", ignore = true)
    @Mapping(target = "bestSeller", ignore = true)
    @Mapping(target = "availableConfiguration", expression = "java(this.getAvailableConfiguration(product))")
    ProductSummaryResponse toProductSummaryResponse(Product product);

    // THÊM ĐOẠN NÀY VÀO ĐỂ FIX LỖI Ở CONTROLLER
    @Mapping(source = "brand.name", target = "brandName")
    @Mapping(source = "category.name", target = "categoryName")
    ProductResponse toResponse(Product product);

    List<ProductResponse> toProductResponseList(List<Product> products);

    // ---- Public (storefront) mappings: chỉ ACTIVE variant, không expose tồn
    // kho/status ----

    default PublicProductResponse toPublicProductResponse(Product product) {
        if (product == null) {
            return null;
        }
        return PublicProductResponse.builder()
                .id(product.getId())
                .name(product.getName())
                .description(product.getDescription())
                .status(product.getStatus())
                .brandName(product.getBrand() != null ? product.getBrand().getName() : null)
                .categoryName(product.getCategory() != null ? product.getCategory().getName() : null)
                .specification(toProductSpecificationDto(product.getSpecification()))
                .images(toProductImageDtoList(product.getImages()))
                .variants(toPublicVariantSnapshots(product.getVariants()))
                .build();
    }

    default List<PublicProductResponse> toPublicProductResponseList(List<Product> products) {
        if (products == null) {
            return List.of();
        }
        return products.stream()
                .map(this::toPublicProductResponse)
                .toList();
    }

    default List<PublicVariantSnapshot> toPublicVariantSnapshots(List<ProductVariant> variants) {
        if (variants == null) {
            return List.of();
        }
        return variants.stream()
                .filter(Objects::nonNull)
                .filter(v -> v.isActive() && "ACTIVE".equalsIgnoreCase(v.getStatus()))
                .map(v -> PublicVariantSnapshot.builder()
                        .id(v.getId())
                        .sku(v.getSku())
                        .ram(v.getRam())
                        .storage(v.getStorage())
                        .color(v.getColor())
                        .price(v.getPrice())
                        .discountPrice(v.getDiscountPrice())
                        .inStock(v.getQuantity() != null && v.getQuantity() > 0)
                        .build())
                .toList();
    }

    ProductImageDto toProductImageDto(ProductImage image);

    List<ProductImageDto> toProductImageDtoList(List<ProductImage> images);

    ProductSpecificationDto toProductSpecificationDto(ProductSpecification spec);

    VariantSnapshot toVariantSnapshot(ProductVariant variant);

    default String getThumbnail(Product product) {
        if (product == null || product.getImages() == null || product.getImages().isEmpty()) {
            return null;
        }

        return product.getImages().stream()
                .filter(java.util.Objects::nonNull)
                .filter(image -> Boolean.TRUE.equals(image.getIsPrimary()))
                .map(image -> image.getImageUrl())
                .findFirst()
                .orElseGet(() -> product.getImages().stream()
                        .filter(java.util.Objects::nonNull)
                        .map(image -> image.getImageUrl())
                        .findFirst()
                        .orElse(null));
    }

    default List<String> getImageUrls(Product product) {
        if (product == null || product.getImages() == null || product.getImages().isEmpty()) {
            return List.of();
        }
        return product.getImages().stream()
                .filter(Objects::nonNull)
                .filter(img -> img.getImageUrl() != null && !img.getImageUrl().isBlank())
                .sorted(Comparator.comparing((ProductImage img) -> Boolean.TRUE.equals(img.getIsPrimary())).reversed()
                        .thenComparing(ProductImage::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(ProductImage::getImageUrl)
                .distinct()
                .limit(5)
                .toList();
    }

    default ProductVariant resolveRepresentativeVariant(Product product) {
        if (product == null || product.getVariants() == null || product.getVariants().isEmpty()) {
            return null;
        }
        Comparator<ProductVariant> byEffectivePrice = Comparator
                .comparing(ProductVariant::getEffectivePrice, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(ProductVariant::getId, Comparator.nullsLast(Comparator.naturalOrder()));

        return product.getVariants().stream()
                .filter(Objects::nonNull)
                .filter(v -> v.getEffectivePrice() != null)
                .filter(v -> v.isActive() && "ACTIVE".equalsIgnoreCase(v.getStatus()) && v.getQuantity() != null
                        && v.getQuantity() > 0)
                .min(byEffectivePrice)
                .orElseGet(() -> product.getVariants().stream()
                        .filter(Objects::nonNull)
                        .filter(v -> v.getEffectivePrice() != null)
                        .min(byEffectivePrice)
                        .orElse(null));
    }

    default BigDecimal getStartingPrice(Product product) {
        ProductVariant rep = resolveRepresentativeVariant(product);
        return rep != null ? rep.getEffectivePrice() : null;
    }

    default BigDecimal getOriginalPrice(Product product) {
        ProductVariant rep = resolveRepresentativeVariant(product);
        return (rep != null && rep.hasValidDiscount()) ? rep.getPrice() : null;
    }

    default Integer getDiscountPercent(Product product) {
        ProductVariant rep = resolveRepresentativeVariant(product);
        return rep != null ? rep.getDiscountPercent() : null;
    }

    default ProductSummaryResponse.AvailableConfiguration getAvailableConfiguration(Product product) {
        if (product == null || !product.isActive() || !"ACTIVE".equalsIgnoreCase(product.getStatus())
                || product.getVariants() == null) {
            return null;
        }

        return product.getVariants().stream()
                .filter(Objects::nonNull)
                .filter(variant -> variant.isActive() && "ACTIVE".equalsIgnoreCase(variant.getStatus()))
                .filter(variant -> variant.getQuantity() != null && variant.getQuantity() > 0
                        && variant.getEffectivePrice() != null)
                .min(Comparator.comparing(ProductVariant::getEffectivePrice).thenComparing(ProductVariant::getId,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .map(variant -> new ProductSummaryResponse.AvailableConfiguration(
                        variant.getRam(),
                        variant.getStorage(),
                        variant.getEffectivePrice(),
                        variant.hasValidDiscount() ? variant.getPrice() : null,
                        variant.getDiscountPercent()))
                .orElse(null);
    }
}
