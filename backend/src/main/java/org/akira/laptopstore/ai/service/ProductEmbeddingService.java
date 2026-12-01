package org.akira.laptopstore.ai.service;

import org.akira.laptopstore.ai.dto.EmbeddingStatusResponse;
import org.akira.laptopstore.ai.mapper.ProductDocumentMapper;
import org.akira.laptopstore.catalog.dto.response.CatalogProductAiSnapshot;
import org.akira.laptopstore.catalog.service.CatalogAiQueryService;
import org.akira.laptopstore.exception.BusinessException;
import org.akira.laptopstore.exception.ResourceNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class ProductEmbeddingService {

    private static final Logger log = LoggerFactory.getLogger(ProductEmbeddingService.class);
    private static final int DEFAULT_BATCH_SIZE = 20;

    private final CatalogAiQueryService catalogAiQueryService;
    private final ProductDocumentMapper productDocumentMapper;
    private final ObjectProvider<VectorStore> vectorStoreProvider;
    private final ObjectProvider<JdbcTemplate> jdbcTemplateProvider;
    private final int batchSize;

    public ProductEmbeddingService(
            CatalogAiQueryService catalogAiQueryService,
            ProductDocumentMapper productDocumentMapper,
            ObjectProvider<VectorStore> vectorStoreProvider
    ) {
        this(catalogAiQueryService, productDocumentMapper, vectorStoreProvider, null, DEFAULT_BATCH_SIZE);
    }

    @Autowired
    public ProductEmbeddingService(
            CatalogAiQueryService catalogAiQueryService,
            ProductDocumentMapper productDocumentMapper,
            ObjectProvider<VectorStore> vectorStoreProvider,
            ObjectProvider<JdbcTemplate> jdbcTemplateProvider,
            @Value("${app.ai.embedding.batch-size:20}") int batchSize
    ) {
        this.catalogAiQueryService = catalogAiQueryService;
        this.productDocumentMapper = productDocumentMapper;
        this.vectorStoreProvider = vectorStoreProvider;
        this.jdbcTemplateProvider = jdbcTemplateProvider;
        this.batchSize = Math.max(1, batchSize);
    }

    @Transactional(readOnly = true)
    public void indexProduct(Long id) {
        VectorStore vectorStore = requireVectorStore();
        CatalogProductAiSnapshot product = catalogAiQueryService.getProductForAi(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy sản phẩm với id = " + id));
        if (!product.active()) {
            vectorStore.delete(List.of(ProductDocumentMapper.documentId(id)));
            return;
        }
        vectorStore.add(List.of(productDocumentMapper.toDocument(product)));
    }

    public void deleteProductEmbedding(Long id) {
        VectorStore vectorStore = requireVectorStore();
        vectorStore.delete(List.of(ProductDocumentMapper.documentId(id)));
    }

    @Transactional(readOnly = true)
    public int indexAllProducts() {
        VectorStore vectorStore = requireVectorStore();
        List<Document> documents = catalogAiQueryService.getAllActiveProductsForAi().stream()
                .map(productDocumentMapper::toDocument)
                .toList();
        for (int start = 0; start < documents.size(); start += batchSize) {
            int end = Math.min(start + batchSize, documents.size());
            vectorStore.add(documents.subList(start, end));
        }
        return documents.size();
    }

    @Transactional(readOnly = true)
    public void syncProductBestEffort(Long productId) {
        if (productId == null || productId <= 0) {
            return;
        }
        VectorStore vectorStore = vectorStoreProvider.getIfAvailable();
        if (vectorStore == null) {
            return;
        }
        try {
            Optional<CatalogProductAiSnapshot> productOpt = catalogAiQueryService.getProductForAi(productId);
            if (productOpt.isEmpty() || !productOpt.get().active()) {
                vectorStore.delete(List.of(ProductDocumentMapper.documentId(productId)));
                return;
            }
            vectorStore.add(List.of(productDocumentMapper.toDocument(productOpt.get())));
        } catch (RuntimeException ex) {
            log.warn("Best-effort embedding sync failed for productId={}: {}", productId, ex.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public EmbeddingStatusResponse getEmbeddingStatus() {
        boolean ready = vectorStoreProvider.getIfAvailable() != null;
        long activeCount = catalogAiQueryService.getAllActiveProductsForAi().size();
        Long indexedCount = null;
        if (ready && jdbcTemplateProvider != null) {
            JdbcTemplate jdbc = jdbcTemplateProvider.getIfAvailable();
            if (jdbc != null) {
                try {
                    indexedCount = jdbc.queryForObject("SELECT COUNT(*) FROM vector_store", Long.class);
                } catch (RuntimeException ex) {
                    log.debug("Could not query vector_store count: {}", ex.getMessage());
                }
            }
        }
        return new EmbeddingStatusResponse(ready, activeCount, indexedCount);
    }

    private VectorStore requireVectorStore() {
        VectorStore vectorStore = vectorStoreProvider.getIfAvailable();
        if (vectorStore == null) {
            throw new BusinessException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "VECTOR_STORE_UNAVAILABLE",
                    "VectorStore (pgvector + Gemini embedding) chưa sẵn sàng."
            );
        }
        return vectorStore;
    }
}
