package org.akira.laptopstore.catalog.service.impl;

import lombok.RequiredArgsConstructor;
import org.akira.laptopstore.catalog.dto.response.DiscoverySuggestionResponse;
import org.akira.laptopstore.catalog.dto.response.DiscoverySuggestionResponse.Mode;
import org.akira.laptopstore.catalog.dto.response.SuggestionProductResponse;
import org.akira.laptopstore.catalog.entity.Product;
import org.akira.laptopstore.catalog.entity.ProductImage;
import org.akira.laptopstore.catalog.entity.ProductVariant;
import org.akira.laptopstore.catalog.repository.ProductDiscoveryRepository;
import org.akira.laptopstore.catalog.repository.ProductRepository;
import org.akira.laptopstore.catalog.service.DiscoveryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DiscoveryServiceImpl implements DiscoveryService {

    private static final int BEST_SELLER_WINDOW_DAYS = 30;
    private static final int PRODUCT_LIMIT = 5;

    private static final List<String> DISCOVERY_QUERIES = List.of(
            "Laptop cho sinh viên",
            "Gaming dưới 25 triệu",
            "Văn phòng",
            "Mỏng nhẹ"
    );

    private final ProductDiscoveryRepository discoveryRepository;
    private final ProductRepository productRepository;

    @Override
    public DiscoverySuggestionResponse suggest(String q) {
        String clean = q == null ? "" : q.trim();
        if (clean.isEmpty()) {
            return suggestOnFocus();
        }
        return suggestForQuery(clean);
    }

    private DiscoverySuggestionResponse suggestOnFocus() {
        List<Long> bestSellerIds = discoveryRepository.findBestSellerProductIds(BEST_SELLER_WINDOW_DAYS, PRODUCT_LIMIT);
        if (!bestSellerIds.isEmpty()) {
            List<SuggestionProductResponse> products = toProducts(bestSellerIds);
            if (!products.isEmpty()) {
                return new DiscoverySuggestionResponse(Mode.BEST_SELLER, DISCOVERY_QUERIES, products);
            }
        }
        List<Long> featuredIds = discoveryRepository.findFeaturedProductIds(PRODUCT_LIMIT);
        return new DiscoverySuggestionResponse(Mode.FEATURED, DISCOVERY_QUERIES, toProducts(featuredIds));
    }

    private DiscoverySuggestionResponse suggestForQuery(String q) {
        String escaped = escapeLike(q);
        String prefix = escaped + "%";
        String contains = "%" + escaped + "%";
        List<Long> ids = discoveryRepository.findSuggestionProductIds(q, prefix, contains, PRODUCT_LIMIT);
        List<SuggestionProductResponse> products = toProducts(ids);
        return new DiscoverySuggestionResponse(
                Mode.SEARCH,
                products.stream().map(SuggestionProductResponse::name).distinct().limit(3).toList(),
                products
        );
    }

    private List<SuggestionProductResponse> toProducts(List<Long> orderedIds) {
        if (orderedIds == null || orderedIds.isEmpty()) {
            return List.of();
        }
        List<Product> fetched = productRepository.findSummariesByIdIn(orderedIds);
        productRepository.findImagesByIdIn(orderedIds);
        Map<Long, Product> byId = fetched.stream()
                .collect(Collectors.toMap(Product::getId, Function.identity(), (first, ignored) -> first));
        List<SuggestionProductResponse> result = new ArrayList<>(orderedIds.size());
        for (Long id : orderedIds) {
            Product product = byId.get(id);
            if (isSellableProduct(product)
                    && activeVariants(product).stream().anyMatch(v -> v.getQuantity() != null && v.getQuantity() > 0)) {
                result.add(toSuggestion(product));
            }
        }
        return result;
    }

    private SuggestionProductResponse toSuggestion(Product product) {
        List<ProductVariant> active = activeVariants(product);
        Comparator<ProductVariant> byPrice = Comparator.comparing(ProductVariant::getEffectivePrice)
                .thenComparing(ProductVariant::getId, Comparator.nullsLast(Long::compareTo));
        Optional<ProductVariant> inStock = active.stream()
                .filter(v -> v.getQuantity() != null && v.getQuantity() > 0)
                .min(byPrice);
        Optional<ProductVariant> display = inStock.isPresent()
                ? inStock
                : active.stream().min(byPrice);
        return new SuggestionProductResponse(
                product.getId(),
                display.map(ProductVariant::getId).orElse(null),
                product.getName(),
                display.map(ProductVariant::getEffectivePrice).orElse(null),
                mainImageUrl(product),
                inStock.isPresent()
        );
    }

    private boolean isSellableProduct(Product product) {
        return product != null
                && product.isActive()
                && (product.getStatus() == null || "ACTIVE".equalsIgnoreCase(product.getStatus()));
    }

    private List<ProductVariant> activeVariants(Product product) {
        if (product.getVariants() == null) {
            return List.of();
        }
        return product.getVariants().stream()
                .filter(v -> v != null && v.isActive()
                        && (v.getStatus() == null || "ACTIVE".equalsIgnoreCase(v.getStatus()))
                        && v.getPrice() != null && v.getPrice().signum() > 0)
                .toList();
    }

    private String mainImageUrl(Product product) {
        if (product.getImages() == null || product.getImages().isEmpty()) {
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

    private String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
