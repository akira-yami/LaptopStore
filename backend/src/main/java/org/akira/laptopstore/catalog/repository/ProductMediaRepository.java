package org.akira.laptopstore.catalog.repository;

import org.akira.laptopstore.catalog.entity.ProductMedia;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductMediaRepository extends JpaRepository<ProductMedia, Long> {
}
