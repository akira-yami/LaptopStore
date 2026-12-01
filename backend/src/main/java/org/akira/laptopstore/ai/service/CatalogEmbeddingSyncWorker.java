package org.akira.laptopstore.ai.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

@Component
public class CatalogEmbeddingSyncWorker {

    private static final Logger log = LoggerFactory.getLogger(CatalogEmbeddingSyncWorker.class);
    private static final int BATCH_SIZE = 8;

    private final JdbcTemplate jdbc;
    private final ProductEmbeddingService embeddings;
    private final TransactionTemplate transaction;

    public CatalogEmbeddingSyncWorker(JdbcTemplate jdbc, ProductEmbeddingService embeddings,
                                      PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.embeddings = embeddings;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    @Scheduled(fixedDelayString = "${app.ai.embedding.sync-delay-ms:10000}", initialDelay = 5000,
            scheduler = "laduxEmbeddingScheduler")
    public void synchronize() {
        if (!embeddings.isVectorStoreAvailable()) {
            return;
        }
        var jobs = jdbc.query("""
                SELECT product_id, revision, failed_attempts
                FROM ai_catalog_embedding_jobs WHERE available_at <= now()
                ORDER BY available_at, product_id LIMIT ?
                """, (row, index) -> new Job(row.getLong(1), row.getObject(2, UUID.class), row.getInt(3)), BATCH_SIZE);
        jobs.forEach(this::synchronizeJob);
    }

    private void synchronizeJob(Job job) {
        try {
            transaction.executeWithoutResult(status -> {
                // Serialize vector writes across replicas without holding a lock on catalog rows or the queue row.
                boolean acquired = Boolean.TRUE.equals(jdbc.queryForObject("""
                        SELECT pg_try_advisory_xact_lock(hashtextextended('ladux-embedding:' || CAST(? AS text), 0))
                        """, Boolean.class, job.productId()));
                if (!acquired || !isCurrent(job)) {
                    return;
                }
                embeddings.synchronizeProduct(job.productId());
                jdbc.update("DELETE FROM ai_catalog_embedding_jobs WHERE product_id = ? AND revision = ?",
                        job.productId(), job.revision());
            });
        } catch (RuntimeException ex) {
            int delaySeconds = Math.min(900, 10 << Math.min(job.failedAttempts(), 7));
            jdbc.update("""
                    UPDATE ai_catalog_embedding_jobs
                    SET failed_attempts = failed_attempts + 1, available_at = now() + make_interval(secs => ?)
                    WHERE product_id = ? AND revision = ? AND failed_attempts = ?
                    """, delaySeconds, job.productId(), job.revision(), job.failedAttempts());
            log.warn("Ladux embedding retry for product {} ({})", job.productId(), ex.getClass().getSimpleName());
        }
    }

    private boolean isCurrent(Job job) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM ai_catalog_embedding_jobs
                    WHERE product_id = ? AND revision = ? AND available_at <= now())
                """, Boolean.class, job.productId(), job.revision()));
    }

    private record Job(long productId, UUID revision, int failedAttempts) {}
}
