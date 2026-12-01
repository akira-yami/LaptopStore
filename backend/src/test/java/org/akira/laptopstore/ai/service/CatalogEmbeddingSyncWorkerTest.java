package org.akira.laptopstore.ai.service;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.sql.ResultSet;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CatalogEmbeddingSyncWorkerTest {
    @Test
    @SuppressWarnings("unchecked")
    void providerFailureRetriesTheSameRevisionAndSuccessAcknowledgesOnlyThatRevision() throws Exception {
        ProductEmbeddingService embeddings = mock(ProductEmbeddingService.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
        UUID revision = UUID.randomUUID();
        ResultSet row = mock(ResultSet.class);
        when(row.getLong(1)).thenReturn(20L);
        when(row.getObject(2, UUID.class)).thenReturn(revision);
        when(row.getInt(3)).thenReturn(0, 1);
        when(embeddings.isVectorStoreAvailable()).thenReturn(true);
        when(transactionManager.getTransaction(any())).thenAnswer(invocation -> new SimpleTransactionStatus());
        when(jdbc.query(contains("SELECT product_id"), any(RowMapper.class), eq(8))).thenAnswer(invocation ->
                List.of(((RowMapper<?>) invocation.getArgument(1)).mapRow(row, 0)));
        when(jdbc.queryForObject(contains("pg_try_advisory_xact_lock"), eq(Boolean.class), eq(20L))).thenReturn(true);
        when(jdbc.queryForObject(contains("SELECT EXISTS"), eq(Boolean.class), eq(20L), eq(revision))).thenReturn(true);
        doThrow(new IllegalStateException("provider unavailable")).doNothing()
                .when(embeddings).synchronizeProduct(20L);

        var worker = new CatalogEmbeddingSyncWorker(jdbc, embeddings, transactionManager);
        worker.synchronize();
        verify(jdbc).update(contains("failed_attempts = failed_attempts + 1"), eq(10), eq(20L), eq(revision), eq(0));
        verify(jdbc, never()).update(startsWith("DELETE"), eq(20L), eq(revision));
        worker.synchronize();
        verify(jdbc).update(startsWith("DELETE FROM ai_catalog_embedding_jobs"), eq(20L), eq(revision));
    }
}
