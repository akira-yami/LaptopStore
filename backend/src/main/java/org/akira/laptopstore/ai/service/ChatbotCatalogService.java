package org.akira.laptopstore.ai.service;

import org.akira.laptopstore.ai.dto.ContextualChatResponse.ProductCard;
import org.akira.laptopstore.ai.service.result.ChatbotContext;
import org.akira.laptopstore.catalog.dto.response.CatalogProductAiSnapshot;
import org.akira.laptopstore.catalog.dto.response.CatalogVariantAiSnapshot;
import org.akira.laptopstore.catalog.dto.response.SuggestionProductResponse;
import org.akira.laptopstore.catalog.service.CatalogAiQueryService;
import org.akira.laptopstore.catalog.service.DiscoveryService;
import org.akira.laptopstore.exception.ValidationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Vector search chỉ cung cấp ID ứng viên; dữ liệu catalog hiện tại quyết định SKU, giá và tồn kho. */
@Service
public class ChatbotCatalogService {

    private static final Logger log = LoggerFactory.getLogger(ChatbotCatalogService.class);
    private static final int LIMIT = 5;
    private static final int VECTOR_CANDIDATES = 15;
    private static final int RANK_OFFSET = 10;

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

    public ChatbotContext resolve(String query, List<Long> selectedIds) {
        List<CatalogVariantAiSnapshot> variants;
        if (selectedIds != null && !selectedIds.isEmpty()) {
            if (selectedIds.size() > LIMIT || selectedIds.stream().anyMatch(id -> id == null || id <= 0)) {
                throw new ValidationException("Chỉ được chọn tối đa 5 mã cấu hình hợp lệ");
            }
            variants = resolveVariants(new ArrayList<>(new LinkedHashSet<>(selectedIds)));
        } else {
            variants = retrieveHybrid(query);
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
            append(description, "SKU", variant.sku());
            append(description, "CPU", variant.cpu());
            append(description, "GPU", variant.gpu());
            append(description, "RAM", variant.ram());
            append(description, "Lưu trữ", variant.storage());
            append(description, "Màu", variant.color());
            append(description, "Màn hình", variant.display());
            append(description, "Pin", variant.battery());
            append(description, "Trọng lượng", variant.weight());
            append(description, "Hệ điều hành", variant.os());
            description.append("Giá bán hiện tại (VND): ").append(variant.price().toPlainString()).append('\n');
            if (variant.discountPrice() != null && variant.listPrice() != null) {
                description.append("Giá niêm yết (VND): ").append(variant.listPrice().toPlainString()).append('\n');
            }
            description.append("Tồn kho của cấu hình: ").append(variant.quantity()).append("\n\n");
        }
        return new ChatbotContext(description.toString(), List.copyOf(cards));
    }

    private List<CatalogVariantAiSnapshot> retrieveHybrid(String query) {
        List<Long> lexical = discoveryService.suggest(query).products().stream()
                .map(SuggestionProductResponse::productId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        List<Long> semantic = vectorProductIds(query);

        Map<Long, Double> scores = new HashMap<>();
        addRanks(scores, lexical, 1.25);
        addRanks(scores, semantic, 1.0);
        List<Long> ranked = scores.keySet().stream()
                .sorted(Comparator.<Long, Double>comparing(scores::get).reversed().thenComparing(Long::compareTo))
                .toList();
        // Only current PostgreSQL snapshots can make a candidate eligible for a recommendation.
        return pickBestEligibleVariantsForProducts(ranked).stream().limit(LIMIT).toList();
    }

    private void addRanks(Map<Long, Double> scores, List<Long> ranking, double weight) {
        for (int index = 0; index < ranking.size(); index++) {
            scores.merge(ranking.get(index), weight / (RANK_OFFSET + index + 1), Double::sum);
        }
    }

    private List<CatalogVariantAiSnapshot> resolveVariants(List<Long> variantIds) {
        Map<Long, CatalogVariantAiSnapshot> byId = catalogAiQueryService.getVariantsForAiByIds(variantIds).stream()
                .collect(Collectors.toMap(CatalogVariantAiSnapshot::variantId, Function.identity(), (a, b) -> a));
        return variantIds.stream()
                .map(byId::get)
                .filter(Objects::nonNull)
                .filter(this::visible)
                .toList();
    }

    private List<Long> vectorProductIds(String query) {
        try {
            VectorStore vectorStore = vectorStoreProvider.getIfAvailable();
            if (vectorStore == null) {
                return List.of();
            }
            List<Document> documents = vectorStore.similaritySearch(
                    SearchRequest.builder().query(query).topK(VECTOR_CANDIDATES).build());
            return documents == null ? List.of() : documents.stream()
                    .filter(Objects::nonNull)
                    .filter(doc -> "product".equals(doc.getMetadata().get("type")))
                    .map(doc -> productId(doc.getMetadata().get("productId")))
                    .filter(Objects::nonNull)
                    .distinct()
                    .limit(VECTOR_CANDIDATES)
                    .toList();
        } catch (RuntimeException ex) {
            log.warn("Ladux vector retrieval unavailable; using lexical catalog search ({})", ex.getClass().getSimpleName());
            return List.of();
        }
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
                    .filter(this::visible)
                    .filter(variant -> variant.quantity() > 0)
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

    private boolean visible(CatalogVariantAiSnapshot variant) {
        return variant != null && variant.variantId() != null
                && variant.productId() != null
                && variant.active()
                && variant.productActive()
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
