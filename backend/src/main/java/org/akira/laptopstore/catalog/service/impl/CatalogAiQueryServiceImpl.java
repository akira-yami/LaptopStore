package org.akira.laptopstore.catalog.service.impl;

import lombok.RequiredArgsConstructor;
import org.akira.laptopstore.catalog.dto.response.CatalogOverview;
import org.akira.laptopstore.catalog.dto.response.CatalogProductAiSnapshot;
import org.akira.laptopstore.catalog.dto.response.CatalogVariantAiSnapshot;
import org.akira.laptopstore.catalog.entity.Product;
import org.akira.laptopstore.catalog.entity.ProductImage;
import org.akira.laptopstore.catalog.entity.ProductSpecification;
import org.akira.laptopstore.catalog.entity.ProductVariant;
import org.akira.laptopstore.catalog.repository.ProductRepository;
import org.akira.laptopstore.catalog.repository.ProductVariantRepository;
import org.akira.laptopstore.catalog.service.CatalogAiQueryService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CatalogAiQueryServiceImpl implements CatalogAiQueryService {

    private final ProductRepository productRepository;
    private final ProductVariantRepository productVariantRepository;

    @Override
    public CatalogOverview getCatalogOverview() {
        return productRepository.readCatalogOverview();
    }

    @Override
    public Optional<CatalogProductAiSnapshot> getProductForAi(Long productId) {
        if (productId == null || productId <= 0) {
            return Optional.empty();
        }
        Optional<Product> productOpt = productRepository.findProductAndVariantsById(productId);
        if (productOpt.isEmpty()) {
            return Optional.empty();
        }
        productRepository.findProductImagesById(productId);
        return Optional.of(toProductSnapshot(productOpt.get()));
    }

    @Override
    public List<CatalogProductAiSnapshot> getAllActiveProductsForAi() {
        List<Product> products = productRepository.findAllActiveForAi();
        if (products.isEmpty()) {
            return List.of();
        }
        productRepository.findAllActiveImagesForAi();
        return products.stream().map(this::toProductSnapshot).toList();
    }

    @Override
    public List<CatalogProductAiSnapshot> getProductsForAiByIds(Collection<Long> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return List.of();
        }
        List<Product> products = productRepository.findSummariesByIdIn(productIds);
        if (products.isEmpty()) {
            return List.of();
        }
        productRepository.findImagesByIdIn(productIds);
        return products.stream().map(this::toProductSnapshot).toList();
    }

    @Override
    public List<CatalogVariantAiSnapshot> getVariantsForAiByIds(Collection<Long> variantIds) {
        if (variantIds == null || variantIds.isEmpty()) {
            return List.of();
        }
        List<ProductVariant> variants = productVariantRepository.findAllByIdInWithProductAndSpec(variantIds);
        if (variants.isEmpty()) {
            return List.of();
        }
        List<Long> productIds = variants.stream()
                .map(v -> v.getProduct().getId())
                .distinct()
                .toList();
        Map<Long, String> primaryImages = loadPrimaryImageMap(productIds);
        return variants.stream()
                .map(v -> toVariantSnapshot(v, v.getProduct(), primaryImages.get(v.getProduct().getId())))
                .toList();
    }

    @Override
    public List<CatalogVariantAiSnapshot> getEligibleCandidatesForSmartFit(BigDecimal budgetMax, long afterVariantId, int limit) {
        if (budgetMax == null || budgetMax.signum() <= 0 || limit <= 0) {
            return List.of();
        }
        List<ProductVariant> variants = productVariantRepository.findEligibleSmartFitCandidates(
                budgetMax,
                afterVariantId,
                PageRequest.of(0, limit)
        );
        if (variants.isEmpty()) {
            return List.of();
        }
        List<Long> productIds = variants.stream()
                .map(v -> v.getProduct().getId())
                .distinct()
                .toList();
        Map<Long, String> primaryImages = loadPrimaryImageMap(productIds);
        return variants.stream()
                .map(v -> toVariantSnapshot(v, v.getProduct(), primaryImages.get(v.getProduct().getId())))
                .toList();
    }

    private Map<Long, String> loadPrimaryImageMap(Collection<Long> productIds) {
        if (productIds.isEmpty()) {
            return Map.of();
        }
        return productRepository.findImagesByIdIn(productIds).stream()
                .collect(Collectors.toMap(
                        Product::getId,
                        product -> {
                            String url = primaryImageUrl(product);
                            return url == null ? "" : url;
                        },
                        (first, ignored) -> first
                ));
    }

    private CatalogProductAiSnapshot toProductSnapshot(Product product) {
        ProductSpecification spec = product.getSpecification();
        String imageUrl = primaryImageUrl(product);
        String display = formatDisplay(spec);
        List<CatalogVariantAiSnapshot> variantSnapshots = product.getVariants() == null
                ? List.of()
                : product.getVariants().stream()
                        .map(v -> toVariantSnapshot(v, product, imageUrl))
                        .toList();
        return new CatalogProductAiSnapshot(
                product.getId(),
                product.getName(),
                product.getDescription(),
                product.getBrand() != null ? product.getBrand().getId() : null,
                product.getBrand() != null ? product.getBrand().getName() : null,
                product.getCategory() != null ? product.getCategory().getId() : null,
                product.getCategory() != null ? product.getCategory().getName() : null,
                spec != null ? spec.getCpu() : null,
                spec != null ? spec.getGpu() : null,
                display,
                spec != null ? spec.getBattery() : null,
                spec != null ? spec.getWeight() : null,
                spec != null ? spec.getOs() : null,
                product.isActive() && (product.getStatus() == null || "ACTIVE".equalsIgnoreCase(product.getStatus())),
                imageUrl,
                variantSnapshots
        );
    }

    private CatalogVariantAiSnapshot toVariantSnapshot(ProductVariant variant, Product product, String imageUrl) {
        ProductSpecification spec = product != null ? product.getSpecification() : null;
        String resolvedImage = imageUrl != null && !imageUrl.isBlank() ? imageUrl : null;
        boolean productActive = product != null
                && product.isActive()
                && (product.getStatus() == null || "ACTIVE".equalsIgnoreCase(product.getStatus()));
        boolean variantActive = variant.isActive()
                && (variant.getStatus() == null || "ACTIVE".equalsIgnoreCase(variant.getStatus()));
        return new CatalogVariantAiSnapshot(
                variant.getId(),
                product != null ? product.getId() : null,
                product != null ? product.getName() : null,
                variant.getSku(),
                variant.getRam(),
                variant.getStorage(),
                variant.getColor(),
                variant.getEffectivePrice(),
                variant.getQuantity() == null ? 0 : variant.getQuantity(),
                variantActive,
                productActive,
                spec != null ? spec.getCpu() : null,
                spec != null ? spec.getGpu() : null,
                formatDisplay(spec),
                spec != null ? spec.getBattery() : null,
                spec != null ? spec.getWeight() : null,
                spec != null ? spec.getOs() : null,
                resolvedImage,
                variant.getPrice(),
                variant.hasValidDiscount() ? variant.getDiscountPrice() : null
        );
    }

    private String formatDisplay(ProductSpecification spec) {
        if (spec == null) {
            return null;
        }
        List<String> parts = java.util.stream.Stream.of(
                        spec.getScreenSize(),
                        spec.getScreenResolution(),
                        spec.getRefreshRate()
                )
                .filter(s -> s != null && !s.isBlank())
                .toList();
        return parts.isEmpty() ? null : String.join(" ", parts);
    }

    private String primaryImageUrl(Product product) {
        if (product == null || product.getImages() == null || product.getImages().isEmpty()) {
            return null;
        }
        return product.getImages().stream()
                .filter(img -> img != null && img.getImageUrl() != null && !img.getImageUrl().isBlank())
                .sorted(Comparator.comparing((ProductImage img) -> Boolean.TRUE.equals(img.getIsPrimary())).reversed()
                        .thenComparing(ProductImage::getId, Comparator.nullsLast(Long::compareTo)))
                .map(ProductImage::getImageUrl)
                .findFirst()
                .orElse(null);
    }
}
