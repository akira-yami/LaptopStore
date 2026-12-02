package org.akira.laptopstore.catalog.service;

import lombok.RequiredArgsConstructor;
import org.akira.laptopstore.catalog.dto.request.CreateProductWithVariantRequest;
import org.akira.laptopstore.catalog.dto.request.CreateVariantRequest;
import org.akira.laptopstore.catalog.dto.response.ProductResponse;
import org.akira.laptopstore.catalog.dto.response.VariantSnapshot;
import org.akira.laptopstore.catalog.entity.Product;
import org.akira.laptopstore.catalog.mapper.ProductMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ProductCreationService {

    private final ProductService productService;
    private final ProductVariantService productVariantService;
    private final ProductMapper productMapper;

    @Transactional
    public ProductResponse createWithVariant(CreateProductWithVariantRequest request) {
        Product product = productService.createProduct(request.product());
        Long productId = product.getId();
        var initialVariant = request.initialVariant();
        VariantSnapshot variant = productVariantService.createVariant(productId, CreateVariantRequest.builder()
                .productId(productId)
                .sku(request.product().getSku())
                .variantName(initialVariant.ram() + " - " + initialVariant.storage())
                .price(request.product().getPrice())
                .discountPrice(initialVariant.discountPrice())
                .status("ACTIVE")
                .ram(initialVariant.ram())
                .storage(initialVariant.storage())
                .color(initialVariant.color())
                .build());

        ProductResponse response = productMapper.toResponse(product);
        response.setVariants(List.of(variant));
        if (request.specification() != null) {
            response.setSpecification(productService.upsertProductSpecification(productId, request.specification()));
        }
        response.setImages(request.images() == null || request.images().isEmpty()
                ? List.of()
                : productService.updateProductImages(productId, request.images()));
        return response;
    }
}
