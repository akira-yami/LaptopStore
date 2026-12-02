package org.akira.laptopstore.catalog.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

public record CreateProductWithVariantRequest(
        @NotNull @Valid CreateProductRequest product,
        @NotNull @Valid InitialVariant initialVariant,
        @Valid UpdateProductSpecificationRequest specification,
        List<@NotNull @Valid UpdateProductImageRequest> images
) {
    public record InitialVariant(
            @NotBlank String ram,
            @NotBlank String storage,
            @NotBlank String color,
            @Min(value = 1, message = "Giá khuyến mãi phải lớn hơn 0") BigDecimal discountPrice
    ) {
    }
}
