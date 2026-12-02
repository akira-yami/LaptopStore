package org.akira.laptopstore.catalog.service.impl;

// 1. Import các thư viện của Spring Framework và Lombok
import lombok.extern.slf4j.Slf4j;
import org.akira.laptopstore.catalog.event.CatalogProductChangedEvent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.util.StringUtils;

// 2. Import các Entity và Repository của em
import org.akira.laptopstore.catalog.entity.Product;
import org.akira.laptopstore.catalog.entity.ProductVariant;
import org.akira.laptopstore.catalog.repository.ProductRepository;
import org.akira.laptopstore.catalog.repository.ProductVariantRepository;
import org.akira.laptopstore.catalog.service.ProductVariantService;
import org.akira.laptopstore.catalog.util.SkuGenerator;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

// 3. Import các DTO và Mapper
import org.akira.laptopstore.catalog.dto.request.CreateVariantRequest;
import org.akira.laptopstore.catalog.dto.request.UpdateVariantRequest;
import org.akira.laptopstore.catalog.dto.response.VariantSnapshot;
import org.akira.laptopstore.catalog.mapper.ProductMapper;

// 4. Import các Exception do dự án tự định nghĩa (em điều chỉnh package cho khớp nhé)
import org.akira.laptopstore.exception.ResourceNotFoundException;
import org.akira.laptopstore.exception.BusinessException;

@Service
@Slf4j // Dùng để ghi log nếu cần
public class ProductVariantServiceImpl implements ProductVariantService {

    // Tiêm các dependency cần thiết vào
    private final ProductVariantRepository productVariantRepository;
    private final ProductRepository productRepository; // Cần cái này để tìm Product cha
    private final ProductMapper productMapper;
    private final ApplicationEventPublisher eventPublisher;

    public ProductVariantServiceImpl(
            ProductVariantRepository productVariantRepository,
            ProductRepository productRepository,
            ProductMapper productMapper
    ) {
        this(productVariantRepository, productRepository, productMapper, null);
    }

    @Autowired
    public ProductVariantServiceImpl(
            ProductVariantRepository productVariantRepository,
            ProductRepository productRepository,
            ProductMapper productMapper,
            ApplicationEventPublisher eventPublisher
    ) {
        this.productVariantRepository = productVariantRepository;
        this.productRepository = productRepository;
        this.productMapper = productMapper;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public VariantSnapshot createVariant(Long productId, CreateVariantRequest request) {

        // 1. Kiểm tra xem Product gốc có tồn tại không
        Product parentProduct = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Lỗi: Không tìm thấy Product gốc với ID: " + productId));

        // 2. Tự sinh SKU duy nhất nếu không truyền; nếu có truyền thì chuẩn hóa và kiểm tra trùng
        String resolvedSku;
        if (StringUtils.hasText(request.getSku())) {
            resolvedSku = request.getSku().trim().toUpperCase(Locale.ROOT);
            if (productVariantRepository.existsBySkuNative(resolvedSku)) {
                throw new BusinessException(
                        HttpStatus.BAD_REQUEST,
                        "SKU_ALREADY_EXISTS",
                        "Mã SKU '" + resolvedSku + "' đã bị trùng. Vui lòng nhập mã khác!"
                );
            }
        } else {
            resolvedSku = SkuGenerator.generateUnique(
                    parentProduct,
                    request.getRam(),
                    request.getStorage(),
                    productVariantRepository::existsBySkuNative
            );
        }

        boolean isActive = resolveActiveStatus(request.getStatus());
        String status = isActive ? "ACTIVE" : "INACTIVE";
        validateDiscountPrice(request.getPrice(), request.getDiscountPrice());

        // 3. Khởi tạo Variant mới
        ProductVariant newVariant = ProductVariant.builder()
                .product(parentProduct)
                .sku(resolvedSku)
                .price(request.getPrice())
                .discountPrice(request.getDiscountPrice())
                .quantity(0)
                .color(request.getColor())
                .ram(request.getRam())
                .storage(request.getStorage())
                .status(status)
                .active(isActive)
                .build();

        // 4. Lưu xuống Database
        ProductVariant savedVariant = productVariantRepository.save(newVariant);
        publishProductChanged(productId, CatalogProductChangedEvent.ChangeType.UPSERT);

        // 5. Trả về kết quả qua Mapper
        return productMapper.toVariantSnapshot(savedVariant);
    }

    @Override
    @Transactional
    public VariantSnapshot updateVariant(Long productId, Long variantId, UpdateVariantRequest request) {
        // 1. Kiểm tra Variant có tồn tại không qua findByIdNative để hỗ trợ cả biến thể đang tạm ngừng bán (active = false)
        ProductVariant variant = productVariantRepository.findByIdNative(variantId)
                .orElseThrow(() -> new ResourceNotFoundException("Lỗi: Không tìm thấy biến thể với ID: " + variantId));

        // 2. Chốt chặn bảo mật: Variant này có đúng là thuộc về Product cha (productId) không?
        if (!variant.getProduct().getId().equals(productId)) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_PRODUCT_VARIANT",
                    "Lỗi: Biến thể ID " + variantId + " không thuộc về sản phẩm ID " + productId
            );
        }

        // 3. Nếu có truyền SKU mới thì kiểm tra trùng (cả variant đang active = false); bỏ trống -> giữ nguyên SKU hiện tại
        String resolvedSku = variant.getSku();
        if (StringUtils.hasText(request.getSku())) {
            resolvedSku = request.getSku().trim().toUpperCase(Locale.ROOT);
            if (!variant.getSku().equalsIgnoreCase(resolvedSku)) {
                if (productVariantRepository.existsBySkuAndIdNotNative(resolvedSku, variantId)) {
                    throw new BusinessException(
                            HttpStatus.BAD_REQUEST,
                            "SKU_ALREADY_EXISTS",
                            "Mã SKU '" + resolvedSku + "' đã được sử dụng bởi biến thể khác!"
                    );
                }
            }
        }

        // 4. Cập nhật dữ liệu vào Entity (sử dụng Setter, đồng bộ cả active và status)
        validateDiscountPrice(request.getPrice(), request.getDiscountPrice());
        variant.setSku(resolvedSku);
        variant.setPrice(request.getPrice());
        variant.setDiscountPrice(request.getDiscountPrice());
        if (request.getStatus() != null) {
            boolean isActive = resolveActiveStatus(request.getStatus());
            variant.setStatus(isActive ? "ACTIVE" : "INACTIVE");
            variant.setActive(isActive);
        }
        variant.setColor(request.getColor());
        variant.setRam(request.getRam());
        variant.setStorage(request.getStorage());

        // 5. Lưu lại xuống database
        ProductVariant updatedVariant = productVariantRepository.save(variant);
        publishProductChanged(productId, CatalogProductChangedEvent.ChangeType.UPSERT);

        // 6. Map và trả về kết quả
        return productMapper.toVariantSnapshot(updatedVariant);
    }

    @Override
    @Transactional
    public void updateVariantActiveStatus(Long productId, Long variantId, boolean isActive) {
        String status = isActive ? "ACTIVE" : "INACTIVE";
        int updatedRows = productVariantRepository.updateActiveStatusAndStatus(productId, variantId, isActive, status);

        // Nếu không có dòng nào được cập nhật, nghĩa là sai ID Variant hoặc sai ID Product
        if (updatedRows == 0) {
            throw new ResourceNotFoundException(
                "Lỗi: Không tìm thấy Variant với ID: " + variantId + " thuộc về Product ID: " + productId
            );
        }
        publishProductChanged(productId, CatalogProductChangedEvent.ChangeType.STATUS_CHANGED);
    }

    private void publishProductChanged(Long productId, CatalogProductChangedEvent.ChangeType changeType) {
        if (eventPublisher != null && productId != null) {
            eventPublisher.publishEvent(new CatalogProductChangedEvent(productId, changeType));
        }
    }

    @Override
    public List<VariantSnapshot> getVariantsByProductId(Long productId) {
        // 1. Kiểm tra Product có tồn tại không
        if (!productRepository.existsById(productId)) {
            throw new ResourceNotFoundException("Lỗi: Không tìm thấy Product với ID: " + productId);
        }

        /*
         * =========================================================================
         * [TẠI SAO THAY ĐỔI & BẢN CHẤT NGHIỆP VỤ - getVariantsByProductId]:
         * - Tại sao thay đổi: Chuyển từ `findByProductId` sang `findAllByProductIdNative`.
         * - Giữ theo cách cũ: Do Hibernate `@SQLRestriction("active = true")` can thiệp,
         *   các biến thể bị ngừng bán (active = false) sẽ bị ẩn hoàn toàn khỏi kết quả trả về.
         *   Hậu quả: Quản trị viên vào trang quản trị không thấy biến thể đã tắt, không thể bật bán lại.
         * - Xử lý theo cách mới được lợi gì:
         *   Lấy toàn bộ biến thể kèm trường active, giúp Admin/Staff kiểm soát được toàn bộ danh mục cấu hình máy.
         * =========================================================================
         */
        // 2. Lấy danh sách toàn bộ Variant từ DB (kể cả active = false cho Admin quản lý)
        List<ProductVariant> variants = productVariantRepository.findAllByProductIdNative(productId);


        // 3. Map từ Entity sang DTO và trả về
        return variants.stream()
                .map(productMapper::toVariantSnapshot)
                .collect(Collectors.toList());
    }

    @Override
    public VariantSnapshot getVariantById(Long productId, Long variantId) {
        // 1. Tìm Variant theo ID (dùng findByIdNative để hỗ trợ cả biến thể tạm ngừng bán)
        ProductVariant variant = productVariantRepository.findByIdNative(variantId)
                .orElseThrow(() -> new ResourceNotFoundException("Lỗi: Không tìm thấy Variant với ID: " + variantId));

        // 2. Kiểm tra chéo: Variant này có đúng là của Product này không?
        if (!variant.getProduct().getId().equals(productId)) {
            throw new BusinessException(
                org.springframework.http.HttpStatus.BAD_REQUEST, 
                "INVALID_PRODUCT_VARIANT", 
                "Lỗi: Biến thể không thuộc về sản phẩm có ID: " + productId
            );
        }

        // 3. Map sang DTO và trả về
        return productMapper.toVariantSnapshot(variant);
    }

    private boolean resolveActiveStatus(String rawStatus) {
        if (rawStatus == null) {
            return true;
        }
        String normalized = rawStatus.trim();
        if ("ACTIVE".equalsIgnoreCase(normalized)) {
            return true;
        }
        if ("INACTIVE".equalsIgnoreCase(normalized)) {
            return false;
        }
        throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_VARIANT_STATUS",
                "Trạng thái biến thể không hợp lệ: '" + rawStatus + "'. Chỉ chấp nhận ACTIVE hoặc INACTIVE."
        );
    }

    private void validateDiscountPrice(java.math.BigDecimal price, java.math.BigDecimal discountPrice) {
        if (discountPrice == null) {
            return;
        }
        if (discountPrice.compareTo(java.math.BigDecimal.ZERO) <= 0
                || (price != null && discountPrice.compareTo(price) >= 0)) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_DISCOUNT_PRICE",
                    "Giá khuyến mãi phải lớn hơn 0 và nhỏ hơn giá gốc."
            );
        }
    }

}