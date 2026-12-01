package org.akira.laptopstore.catalog.dto.response;

import lombok.Data;
import java.math.BigDecimal;
import java.util.List;

@Data
public class ProductSummaryResponse {
    private Long id;
    private String name, brandName, categoryName, status, thumbnailImage;
    private List<String> imageUrls;
    private boolean active;
    private BigDecimal startingPrice;
    private BigDecimal originalPrice;
    private Integer discountPercent;
    private String cpu, gpu, screenSize, screenResolution, refreshRate, battery;
    private Double averageRating;
    private Long reviewCount;
    private Boolean bestSeller;
    private AvailableConfiguration availableConfiguration;

    public record AvailableConfiguration(
            String ram,
            String storage,
            BigDecimal price,
            BigDecimal originalPrice,
            Integer discountPercent
    ) {}
}
