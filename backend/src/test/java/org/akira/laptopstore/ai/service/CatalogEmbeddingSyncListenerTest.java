package org.akira.laptopstore.ai.service;

import org.akira.laptopstore.catalog.event.CatalogProductChangedEvent;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class CatalogEmbeddingSyncListenerTest {

    @Test
    void listenerSyncsProductBestEffortOnCatalogChange() {
        ProductEmbeddingService embeddingService = mock(ProductEmbeddingService.class);
        CatalogEmbeddingSyncListener listener = new CatalogEmbeddingSyncListener(embeddingService);

        listener.onCatalogProductChanged(
                new CatalogProductChangedEvent(77L, CatalogProductChangedEvent.ChangeType.UPSERT));

        verify(embeddingService).syncProductBestEffort(77L);
    }
}
