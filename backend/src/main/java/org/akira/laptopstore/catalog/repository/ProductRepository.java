package org.akira.laptopstore.catalog.repository;

import org.akira.laptopstore.catalog.entity.Product;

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
}