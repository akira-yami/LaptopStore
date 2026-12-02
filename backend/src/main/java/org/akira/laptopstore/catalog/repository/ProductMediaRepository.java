package org.akira.laptopstore.catalog.repository;

import jakarta.persistence.LockModeType;
import org.akira.laptopstore.catalog.entity.ProductMedia;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Optional;

public interface ProductMediaRepository extends JpaRepository<ProductMedia, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select media from ProductMedia media where media.id = :id")
    Optional<ProductMedia> findByIdForUpdate(Long id);

    @Modifying
    @Query(value = """
            DELETE FROM product_media WHERE id IN (
                SELECT m.id FROM product_media m
                WHERE m.staged_for_r2 AND m.created_at < :cutoff
                  AND NOT EXISTS (
                      SELECT 1 FROM product_images p
                      WHERE p.image_url LIKE CONCAT('%/api/v1/products/media/', m.id)
                         OR p.image_url LIKE CONCAT('%/api/v1/products/media/', m.id, '?%')
                  )
                  AND NOT EXISTS (
                      SELECT 1 FROM brands b
                      WHERE b.logo_url LIKE CONCAT('%/api/v1/products/media/', m.id)
                         OR b.logo_url LIKE CONCAT('%/api/v1/products/media/', m.id, '?%')
                  )
                ORDER BY m.created_at
                LIMIT 200
                FOR UPDATE OF m SKIP LOCKED
            )
            """, nativeQuery = true)
    int deleteExpiredR2Drafts(Instant cutoff);
}
