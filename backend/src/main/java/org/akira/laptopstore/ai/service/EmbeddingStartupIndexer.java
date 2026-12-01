package org.akira.laptopstore.ai.service;

import org.akira.laptopstore.ai.dto.EmbeddingStatusResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.ai.embedding.auto-index-on-startup", havingValue = "true")
public class EmbeddingStartupIndexer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(EmbeddingStartupIndexer.class);

    private final ProductEmbeddingService productEmbeddingService;

    public EmbeddingStartupIndexer(ProductEmbeddingService productEmbeddingService) {
        this.productEmbeddingService = productEmbeddingService;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            EmbeddingStatusResponse status = productEmbeddingService.getEmbeddingStatus();
            if (status.vectorStoreReady()
                    && status.activeProductCount() > 0
                    && status.indexedDocumentCount() != null
                    && status.indexedDocumentCount() == 0L) {
                int count = productEmbeddingService.indexAllProducts();
                log.info("Auto-indexed {} active products into vector_store on startup.", count);
            }
        } catch (RuntimeException ex) {
            log.warn("Startup embedding auto-index skipped due to error: {}", ex.getMessage());
        }
    }
}
