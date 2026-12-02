package org.akira.laptopstore.catalog.repository;

import org.akira.laptopstore.catalog.dto.response.CatalogOverview;
import org.akira.laptopstore.catalog.entity.Product;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.repository.query.Param;

import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {
    boolean existsByName(String name);

    @Query("""
            SELECT p FROM Product p
            WHERE :keyword = '' OR LOCATE(LOWER(:keyword), LOWER(p.name)) > 0
               OR EXISTS (SELECT 1 FROM ProductVariant v
                          WHERE v.product = p AND LOCATE(LOWER(:keyword), LOWER(v.sku)) > 0)
            ORDER BY p.id DESC
            """)
    Page<Product> searchForAdmin(@Param("keyword") String keyword, Pageable pageable);

    // Bước 1: Fetch Brand, Category, Specification và Variants
    @EntityGraph(attributePaths = {"brand", "category", "specification", "variants"})
    @Query("SELECT p FROM Product p WHERE p.id = :id")
    Optional<Product> findProductAndVariantsById(Long id);

    // Bước 2: Fetch riêng Images cho Product đó
    @EntityGraph(attributePaths = {"images"})
    @Query("SELECT p FROM Product p WHERE p.id = :id")
    Optional<Product> findProductImagesById(Long id);

    @EntityGraph(attributePaths = {"brand", "category", "specification", "variants"})
    @Query("SELECT p FROM Product p WHERE p.id IN :ids")
    List<Product> findSummariesByIdIn(@Param("ids") Collection<Long> ids);

    @EntityGraph(attributePaths = {"images"})
    @Query("SELECT p FROM Product p WHERE p.id IN :ids")
    List<Product> findImagesByIdIn(@Param("ids") Collection<Long> ids);

    @EntityGraph(attributePaths = {"brand", "category", "specification", "variants"})
    @Query("SELECT p FROM Product p WHERE p.active = true AND p.status = 'ACTIVE'")
    List<Product> findAllActiveForAi();

    @EntityGraph(attributePaths = {"images"})
    @Query("SELECT p FROM Product p WHERE p.active = true AND p.status = 'ACTIVE'")
    List<Product> findAllActiveImagesForAi();

    @Query("""
            SELECT new org.akira.laptopstore.catalog.dto.response.CatalogOverview(
                COUNT(DISTINCT p.id),
                COUNT(DISTINCT CASE WHEN v.quantity > 0 AND v.price > 0 THEN p.id ELSE NULL END),
                COUNT(v.id),
                COALESCE(SUM(CASE WHEN v.quantity > 0 AND v.price > 0 THEN v.quantity ELSE 0 END), 0L))
            FROM Product p
            JOIN p.brand
            JOIN p.category
            LEFT JOIN p.variants v ON v.status = 'ACTIVE'
            WHERE p.status = 'ACTIVE'
            """)
    CatalogOverview readCatalogOverview();

    @Query("SELECT COUNT(p) > 0 FROM Product p WHERE p.brand.id = :brandId AND p.active = true")
    boolean existsActiveByBrandId(@Param("brandId") Long brandId);

    @Query("SELECT COUNT(p) > 0 FROM Product p WHERE p.category.id = :categoryId AND p.active = true")
    boolean existsActiveByCategoryId(@Param("categoryId") Long categoryId);

    @Query(value = """
            SELECT oi.product_id, ROUND(AVG(r.rating)::numeric, 1) AS avg_rating, COUNT(r.id) AS review_count
            FROM reviews r
            JOIN order_items oi ON oi.id = r.order_item_id
            WHERE r.visible = true
              AND oi.product_id IN (:productIds)
            GROUP BY oi.product_id
            """, nativeQuery = true)
    List<Object[]> findReviewStatsByProductIds(@Param("productIds") Collection<Long> productIds);
}
