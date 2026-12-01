package org.akira.laptopstore.catalog.repository;

import org.akira.laptopstore.catalog.entity.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Truy vấn phục vụ Tìm kiếm thông minh (Smart Search — Intelligent Discovery).
 * Trả về danh sách ID sản phẩm theo thứ tự xếp hạng từ DB (two-phase fetch).
 */
@Repository
public interface ProductDiscoveryRepository extends JpaRepository<Product, Long> {

    @Query(value = """
            SELECT oi.product_id
            FROM order_status_history osh
            JOIN orders o ON o.id = osh.order_id AND o.status = 'DELIVERED'
            JOIN order_items oi ON oi.order_id = osh.order_id
            JOIN products p ON p.id = oi.product_id AND p.active = true AND p.status = 'ACTIVE'
            WHERE osh.to_status = 'DELIVERED'
              AND osh.changed_at >= NOW() - make_interval(days => :days)
              AND osh.changed_at <= NOW()
              AND NOT EXISTS (
                    SELECT 1 FROM order_status_history earlier
                    WHERE earlier.order_id = osh.order_id AND earlier.to_status = 'DELIVERED'
                      AND (earlier.changed_at < osh.changed_at
                           OR (earlier.changed_at = osh.changed_at AND earlier.id < osh.id))
              )
              AND oi.quantity > 0
              AND oi.product_id IS NOT NULL
              AND EXISTS (
                    SELECT 1 FROM product_variants pv
                    WHERE pv.product_id = p.id AND pv.active = true AND pv.status = 'ACTIVE'
                      AND pv.quantity > 0 AND pv.price > 0
              )
            GROUP BY oi.product_id
            ORDER BY SUM(oi.quantity) DESC, oi.product_id ASC
            LIMIT :limit
            """, nativeQuery = true)
    List<Long> findBestSellerProductIds(@Param("days") int days, @Param("limit") int limit);

    @Query(value = """
            SELECT p.id
            FROM products p
            WHERE p.active = true AND p.status = 'ACTIVE'
              AND EXISTS (
                    SELECT 1 FROM product_variants pv
                    WHERE pv.product_id = p.id AND pv.active = true AND pv.status = 'ACTIVE'
                      AND pv.quantity > 0 AND pv.price > 0
              )
            ORDER BY p.created_at DESC, p.id DESC
            LIMIT :limit
            """, nativeQuery = true)
    List<Long> findFeaturedProductIds(@Param("limit") int limit);

    @Query(value = """
            SELECT p.id
            FROM products p
            WHERE p.active = true AND p.status = 'ACTIVE'
              AND EXISTS (
                    SELECT 1 FROM product_variants pv
                    WHERE pv.product_id = p.id AND pv.active = true AND pv.status = 'ACTIVE'
                      AND pv.quantity > 0 AND pv.price > 0
              )
              AND (
                    lower(p.name) LIKE lower(:prefix)
                    OR lower(p.name) LIKE lower(:contains)
                    OR (length(:q) >= 3 AND word_similarity(lower(:q), lower(p.name)) >= 0.4)
              )
            ORDER BY
                (lower(p.name) = lower(:q)) DESC,
                (lower(p.name) LIKE lower(:prefix)) DESC,
                (lower(p.name) LIKE lower(:contains)) DESC,
                word_similarity(lower(:q), lower(p.name)) DESC,
                p.id ASC
            LIMIT :limit
            """, nativeQuery = true)
    List<Long> findSuggestionProductIds(
            @Param("q") String q,
            @Param("prefix") String prefix,
            @Param("contains") String contains,
            @Param("limit") int limit
    );
}
