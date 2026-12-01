package org.akira.laptopstore.catalog.dto.response;

/** Counts of models, configurations and buyable hardware units from the same catalog read. */
public record CatalogOverview(long activeProducts, long inStockProducts, long activeVariants, long inStockUnits) {
}
