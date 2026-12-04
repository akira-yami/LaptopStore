package org.akira.laptopstore.catalog.service;

import org.akira.laptopstore.catalog.dto.response.CatalogOverview;
import org.akira.laptopstore.catalog.dto.response.CatalogProductAiSnapshot;
import org.akira.laptopstore.catalog.dto.response.CatalogVariantAiSnapshot;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CatalogAiQueryService {
    CatalogOverview getCatalogOverview();

    Optional<CatalogProductAiSnapshot> getProductForAi(Long productId);

    List<CatalogProductAiSnapshot> getAllActiveProductsForAi();

    List<CatalogProductAiSnapshot> getProductsForAiByIds(Collection<Long> productIds);

    List<CatalogVariantAiSnapshot> getVariantsForAiByIds(Collection<Long> variantIds);

    List<CatalogVariantAiSnapshot> getEligibleCandidatesForSmartFit(BigDecimal budgetMax, long afterVariantId, int limit);
}
