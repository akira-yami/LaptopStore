package org.akira.laptopstore.ai.service;

import org.akira.laptopstore.catalog.dto.response.CatalogProductAiSnapshot;
import org.akira.laptopstore.catalog.dto.response.CatalogVariantAiSnapshot;
import org.akira.laptopstore.catalog.dto.response.DiscoverySuggestionResponse;
import org.akira.laptopstore.catalog.dto.response.SuggestionProductResponse;
import org.akira.laptopstore.catalog.service.CatalogAiQueryService;
import org.akira.laptopstore.catalog.service.DiscoveryService;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ChatbotCatalogServiceTest {
    @Test
    @SuppressWarnings("unchecked")
    void hybridRanksSharedMatchesFirstAndUsesOnlyLiveFacts() {
        ObjectProvider<VectorStore> provider = mock(ObjectProvider.class);
        VectorStore vectors = mock(VectorStore.class);
        DiscoveryService discovery = mock(DiscoveryService.class);
        CatalogAiQueryService catalog = mock(CatalogAiQueryService.class);
        when(provider.getIfAvailable()).thenReturn(vectors);
        when(discovery.suggest("laptop")).thenReturn(new DiscoverySuggestionResponse(
                DiscoverySuggestionResponse.Mode.SEARCH, List.of(), List.of(
                new SuggestionProductResponse(1L, 101L, "Lexical", BigDecimal.ONE, null, true),
                new SuggestionProductResponse(2L, 102L, "Both", BigDecimal.ONE, null, true))));
        when(vectors.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(doc(3), doc(2), doc(4)));
        when(catalog.getProductsForAiByIds(any())).thenReturn(List.of(
                product(1, 2), product(2, 3), product(3, 1), product(4, 0)));
        ChatbotCatalogService service = new ChatbotCatalogService(provider, catalog, discovery);

        var context = service.resolve("laptop", List.of());
        assertThat(context.products()).extracting(card -> card.productId()).containsExactly(2L, 1L, 3L);
        assertThat(context.description()).contains("9.99", "Tồn kho của cấu hình: 3").doesNotContain("stale");

        when(vectors.similaritySearch(any(SearchRequest.class))).thenThrow(new IllegalStateException("offline"));
        assertThat(service.resolve("laptop", List.of()).products())
                .extracting(card -> card.productId()).containsExactly(1L, 2L);
    }

    private static Document doc(long id) {
        return Document.builder().text("stale").metadata("type", "product").metadata("productId", id).build();
    }

    private static CatalogProductAiSnapshot product(long id, int quantity) {
        BigDecimal currentPrice = new BigDecimal("9.99");
        var variant = new CatalogVariantAiSnapshot(100 + id, id, "Live " + id, "SKU-" + id,
                "16 GB", "1 TB", "Bạc", currentPrice, quantity, true, true,
                "CPU", "GPU", "Màn hình", null, null, null, null, currentPrice, null);
        return new CatalogProductAiSnapshot(id, variant.productName(), null, null, null, null, null,
                null, null, null, null, null, null, true, null, List.of(variant));
    }
}
