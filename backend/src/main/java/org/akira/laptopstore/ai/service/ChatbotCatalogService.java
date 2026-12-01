package org.akira.laptopstore.ai.service;

import org.akira.laptopstore.ai.dto.ContextualChatResponse.ProductCard;
import org.akira.laptopstore.ai.service.result.ChatbotContext;
import org.akira.laptopstore.catalog.dto.response.CatalogProductAiSnapshot;
import org.akira.laptopstore.catalog.dto.response.CatalogVariantAiSnapshot;
import org.akira.laptopstore.catalog.dto.response.SuggestionProductResponse;
import org.akira.laptopstore.catalog.service.CatalogAiQueryService;
import org.akira.laptopstore.catalog.service.DiscoveryService;
import org.akira.laptopstore.exception.ValidationException;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Vector search chỉ cung cấp ID ứng viên; dữ liệu catalog hiện tại quyết định SKU, giá và tồn kho. */
@Service
public class ChatbotCatalogService {

    private static final int LIMIT = 5;

    private final ObjectProvider<VectorStore> vectorStoreProvider;
    private final CatalogAiQueryService catalogAiQueryService;
    private final DiscoveryService discoveryService;

    public ChatbotCatalogService(
            ObjectProvider<VectorStore> vectorStoreProvider,
            CatalogAiQueryService catalogAiQueryService,
            DiscoveryService discoveryService
    ) {
        this.vectorStoreProvider = vectorStoreProvider;
        this.catalogAiQueryService = catalogAiQueryService;
        this.discoveryService = discoveryService;
    }

    @Transactional(readOnly = true)
    public ChatbotContext resolve(String query, List<Long> selectedIds) {
        List<CatalogVariantAiSnapshot> variants;
        if (selectedIds != null && !selectedIds.isEmpty()) {
            if (selectedIds.size() > LIMIT || selectedIds.stream().anyMatch(id -> id == null || id <= 0)) {
                throw new ValidationException("Chỉ được chọn tối đa 5 mã cấu hình hợp lệ");
            }
            variants = resolveVariants(new ArrayList<>(new LinkedHashSet<>(selectedIds)));
        } else {
            VectorStore vectorStore = vectorStoreProvider.getIfAvailable();
            variants = vectorStore != null ? retrieve(query, vectorStore) : searchCatalog(query);
        }

        List<ProductCard> cards = new ArrayList<>();
        StringBuilder description = new StringBuilder();
        for (CatalogVariantAiSnapshot variant : variants) {
            cards.add(new ProductCard(
                    variant.productId(),
                    variant.variantId(),
                    variant.productName(),
                    variant.price(),
                    variant.imageUrl()
            ));
            description.append("Cấu hình được xác thực: ").append(variant.variantId()).append('\n');
            append(description, "Tên", variant.productName());
            append(description, "CPU", variant.cpu());
            append(description, "GPU", variant.gpu());
            append(description, "RAM", variant.ram());
            append(description, "Lưu trữ", variant.storage());
            append(description, "Pin", variant.battery());
            append(description, "Trọng lượng", variant.weight());
            description.append("Giá bán hiện tại (VND): ").append(variant.price().toPlainString()).append('\n');
            description.append("Đang được phép bán và còn hàng.\n\n");
        }
        return new ChatbotContext(description.toString(), List.copyOf(cards));
    }

    private List<CatalogVariantAiSnapshot> searchCatalog(String query) {
        List<Long> variantIds = discoveryService.suggest(query).products().stream()
                .map(SuggestionProductResponse::variantId)
                .filter(Objects::nonNull)
                .distinct()
                .limit(LIMIT)
                .toList();
        return variantIds.isEmpty() ? List.of() : resolveVariants(variantIds);
    }

    private List<CatalogVariantAiSnapshot> resolveVariants(List<Long> variantIds) {
        Map<Long, CatalogVariantAiSnapshot> byId = catalogAiQueryService.getVariantsForAiByIds(variantIds).stream()
                .collect(Collectors.toMap(CatalogVariantAiSnapshot::variantId, Function.identity(), (a, b) -> a));
        return variantIds.stream()
                .map(byId::get)
                .filter(Objects::nonNull)
                .filter(this::eligible)
                .toList();
    }

    private List<CatalogVariantAiSnapshot> retrieve(String query, VectorStore vectorStore) {
        List<Document> documents = vectorStore.similaritySearch(SearchRequest.builder().query(query).topK(LIMIT).build());
        if (documents == null || documents.isEmpty()) {
            return searchCatalog(query);
        }
        List<Long> ids = documents.stream()
                .filter(Objects::nonNull)
                .filter(doc -> "product".equals(doc.getMetadata().get("type")))
                .map(doc -> productId(doc.getMetadata().get("productId")))
                .filter(Objects::nonNull)
                .distinct()
                .limit(LIMIT)
                .toList();
        if (ids.isEmpty()) {
            return searchCatalog(query);
        }
        List<CatalogVariantAiSnapshot> variants = pickBestEligibleVariantsForProducts(ids);
        return variants.isEmpty() ? searchCatalog(query) : variants;
    }

    public List<CatalogVariantAiSnapshot> pickBestEligibleVariantsForProducts(List<Long> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return List.of();
        }
        Map<Long, CatalogProductAiSnapshot> products = catalogAiQueryService.getProductsForAiByIds(productIds).stream()
                .collect(Collectors.toMap(CatalogProductAiSnapshot::productId, Function.identity(), (first, ignored) -> first));
        List<CatalogVariantAiSnapshot> result = new ArrayList<>();
        for (Long id : productIds) {
            CatalogProductAiSnapshot product = products.get(id);
            if (product == null || !product.active() || product.variants() == null) {
                continue;
            }
            product.variants().stream()
                    .filter(this::eligible)
                    .min(Comparator.comparing(CatalogVariantAiSnapshot::price)
                            .thenComparing(CatalogVariantAiSnapshot::variantId))
                    .ifPresent(result::add);
        }
        return result;
    }

    public ProductCard toProductCard(CatalogVariantAiSnapshot variant) {
        return new ProductCard(
                variant.productId(),
                variant.variantId(),
                variant.productName(),
                variant.price(),
                variant.imageUrl()
        );
    }

    private boolean eligible(CatalogVariantAiSnapshot variant) {
        return variant.variantId() != null
                && variant.productId() != null
                && variant.active()
                && variant.productActive()
                && variant.quantity() > 0
                && variant.price() != null
                && variant.price().signum() > 0;
    }

    private Long productId(Object value) {
        try {
            if (!(value instanceof Number) && !(value instanceof String text && text.matches("[1-9]\\d{0,18}"))) {
                return null;
            }
            long id = new BigDecimal(value.toString()).longValueExact();
            return id > 0 ? id : null;
        } catch (NumberFormatException | ArithmeticException ignored) {
            return null;
        }
    }

    private void append(StringBuilder description, String label, String value) {
        description.append(label).append(": ")
                .append(value == null || value.isBlank() ? "Chưa đủ dữ liệu" : value)
                .append('\n');
    }
}
