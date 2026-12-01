package org.akira.laptopstore.ai.service;

import org.akira.laptopstore.ai.dto.EmbeddingStatusResponse;
import org.akira.laptopstore.ai.mapper.ProductDocumentMapper;
import org.akira.laptopstore.catalog.dto.response.CatalogProductAiSnapshot;
import org.akira.laptopstore.catalog.service.CatalogAiQueryService;
import org.akira.laptopstore.exception.BusinessException;
import org.akira.laptopstore.exception.ResourceNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ProductEmbeddingServiceTest {

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> providerOf(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    private CatalogProductAiSnapshot activeProduct(long id) {
        return new CatalogProductAiSnapshot(
                id, "Laptop " + id, "Desc", 1L, "Dell", 2L, "Văn phòng",
                "Core i5", "Intel Iris", "14 inch", "54Wh", "1.4 kg", "Windows 11",
                true, "/uploads/" + id + ".jpg", List.of()
        );
    }

    private CatalogProductAiSnapshot inactiveProduct(long id) {
        return new CatalogProductAiSnapshot(
                id, "Laptop " + id, "Desc", 1L, "Dell", 2L, "Văn phòng",
                "Core i5", "Intel Iris", "14 inch", "54Wh", "1.4 kg", "Windows 11",
                false, "/uploads/" + id + ".jpg", List.of()
        );
    }

    @Test
    void indexProductAddsDeterministicDocumentForActiveAndDeletesForInactive() {
        CatalogAiQueryService catalog = mock(CatalogAiQueryService.class);
        VectorStore vectorStore = mock(VectorStore.class);
        when(catalog.getProductForAi(10L)).thenReturn(Optional.of(activeProduct(10L)));
        when(catalog.getProductForAi(11L)).thenReturn(Optional.of(inactiveProduct(11L)));
        when(catalog.getProductForAi(99L)).thenReturn(Optional.empty());

        ProductEmbeddingService service = new ProductEmbeddingService(
                catalog, new ProductDocumentMapper(), providerOf(vectorStore), providerOf(null), 20);

        service.indexProduct(10L);
        verify(vectorStore).add(argThat(docs ->
                docs.size() == 1 && ProductDocumentMapper.documentId(10L).equals(docs.getFirst().getId())));

        service.indexProduct(11L);
        verify(vectorStore).delete(List.of(ProductDocumentMapper.documentId(11L)));

        assertThatThrownBy(() -> service.indexProduct(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void indexProductThrows503WhenVectorStoreUnavailable() {
        CatalogAiQueryService catalog = mock(CatalogAiQueryService.class);
        ProductEmbeddingService service = new ProductEmbeddingService(
                catalog, new ProductDocumentMapper(), providerOf(null), providerOf(null), 20);

        assertThatThrownBy(() -> service.indexProduct(1L))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getStatus())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void indexAllProductsProcessesInConfiguredBatches() {
        CatalogAiQueryService catalog = mock(CatalogAiQueryService.class);
        VectorStore vectorStore = mock(VectorStore.class);
        List<CatalogProductAiSnapshot> products = List.of(
                activeProduct(1L), activeProduct(2L), activeProduct(3L), activeProduct(4L), activeProduct(5L));
        when(catalog.getAllActiveProductsForAi()).thenReturn(products);

        List<Integer> batchSizes = new ArrayList<>();
        doAnswer(inv -> {
            List<Document> batch = inv.getArgument(0);
            batchSizes.add(batch.size());
            return null;
        }).when(vectorStore).add(anyList());

        ProductEmbeddingService service = new ProductEmbeddingService(
                catalog, new ProductDocumentMapper(), providerOf(vectorStore), providerOf(null), 2);

        int indexed = service.indexAllProducts();

        assertThat(indexed).isEqualTo(5);
        assertThat(batchSizes).containsExactly(2, 2, 1);
    }

    @Test
    void synchronizationDeletesMissingProductsAndLetsTheQueueRetryProviderFailures() {
        CatalogAiQueryService catalog = mock(CatalogAiQueryService.class);
        ProductEmbeddingService withoutStore = new ProductEmbeddingService(
                catalog, new ProductDocumentMapper(), providerOf(null), providerOf(null), 20);

        assertThat(withoutStore.isVectorStoreAvailable()).isFalse();
        verifyNoInteractions(catalog);

        VectorStore vectorStore = mock(VectorStore.class);
        when(catalog.getProductForAi(10L)).thenReturn(Optional.of(activeProduct(10L)));
        doThrow(new RuntimeException("Gemini embedding timeout")).when(vectorStore).add(anyList());
        ProductEmbeddingService failingStore = new ProductEmbeddingService(
                catalog, new ProductDocumentMapper(), providerOf(vectorStore), providerOf(null), 20);

        when(catalog.getProductForAi(11L)).thenReturn(Optional.empty());
        failingStore.synchronizeProduct(11L);
        verify(vectorStore).delete(List.of(ProductDocumentMapper.documentId(11L)));
        assertThatThrownBy(() -> failingStore.synchronizeProduct(10L)).hasMessage("Gemini embedding timeout");
    }

    @Test
    void getEmbeddingStatusReturnsCountsAndHandlesMissingTable() {
        CatalogAiQueryService catalog = mock(CatalogAiQueryService.class);
        VectorStore vectorStore = mock(VectorStore.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(catalog.getAllActiveProductsForAi()).thenReturn(List.of(activeProduct(1L), activeProduct(2L)));
        when(jdbc.queryForObject(anyString(), eq(Long.class))).thenReturn(2L);

        ProductEmbeddingService service = new ProductEmbeddingService(
                catalog, new ProductDocumentMapper(), providerOf(vectorStore), providerOf(jdbc), 20);

        EmbeddingStatusResponse status = service.getEmbeddingStatus();
        assertThat(status.vectorStoreReady()).isTrue();
        assertThat(status.activeProductCount()).isEqualTo(2L);
        assertThat(status.indexedDocumentCount()).isEqualTo(2L);

        when(jdbc.queryForObject(anyString(), eq(Long.class))).thenThrow(new RuntimeException("relation missing"));
        EmbeddingStatusResponse fallbackStatus = service.getEmbeddingStatus();
        assertThat(fallbackStatus.indexedDocumentCount()).isNull();
    }
}
