package org.akira.laptopstore.ai.service;

import org.akira.laptopstore.catalog.event.CatalogProductChangedEvent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class CatalogEmbeddingSyncListener {

    private final ProductEmbeddingService productEmbeddingService;

    public CatalogEmbeddingSyncListener(ProductEmbeddingService productEmbeddingService) {
        this.productEmbeddingService = productEmbeddingService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onCatalogProductChanged(CatalogProductChangedEvent event) {
        if (event != null && event.productId() != null) {
            productEmbeddingService.syncProductBestEffort(event.productId());
        }
    }
}
