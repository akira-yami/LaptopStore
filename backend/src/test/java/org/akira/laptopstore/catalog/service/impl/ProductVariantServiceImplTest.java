package org.akira.laptopstore.catalog.service.impl;

import org.akira.laptopstore.catalog.dto.request.CreateVariantRequest;
import org.akira.laptopstore.catalog.dto.request.UpdateVariantRequest;
import org.akira.laptopstore.catalog.dto.response.VariantSnapshot;
import org.akira.laptopstore.catalog.entity.Product;
import org.akira.laptopstore.catalog.entity.ProductVariant;
import org.akira.laptopstore.catalog.event.CatalogProductChangedEvent;
import org.akira.laptopstore.catalog.mapper.ProductMapper;
import org.akira.laptopstore.catalog.repository.ProductRepository;
import org.akira.laptopstore.catalog.repository.ProductVariantRepository;
import org.akira.laptopstore.exception.BusinessException;
import org.akira.laptopstore.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductVariantServiceImplTest {

    @Mock
    private ProductVariantRepository productVariantRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private ProductMapper productMapper;

    private ProductVariantServiceImpl productVariantService;

    private Product sampleProduct;

    @BeforeEach
    void setUp() {
        productVariantService = new ProductVariantServiceImpl(
                productVariantRepository,
                productRepository,
                productMapper
        );

        sampleProduct = Product.builder().id(1L).name("Dell XPS 15").build();
    }

    @Test
    @DisplayName("Sửa biến thể đang tạm ngừng bán (active = false) thành công qua findByIdNative mà không bị 404")
    void updateVariant_inactiveVariant_success() {
        ProductVariant inactiveVariant = ProductVariant.builder()
                .id(10L)
                .product(sampleProduct)
                .sku("DELL-OLD-01")
                .price(BigDecimal.valueOf(20000000))
                .ram("8GB")
                .storage("256GB")
                .color("Đen")
                .status("INACTIVE")
                .active(false)
                .build();

        when(productVariantRepository.findByIdNative(10L)).thenReturn(Optional.of(inactiveVariant));
        when(productVariantRepository.existsBySkuAndIdNotNative(eq("DELL-NEW-01"), eq(10L))).thenReturn(false);
        when(productVariantRepository.save(any(ProductVariant.class))).thenAnswer(invocation -> invocation.getArgument(0));

        VariantSnapshot snapshot = VariantSnapshot.builder()
                .id(10L)
                .sku("DELL-NEW-01")
                .price(BigDecimal.valueOf(22000000))
                .status("INACTIVE")
                .active(false)
                .build();
        when(productMapper.toVariantSnapshot(any(ProductVariant.class))).thenReturn(snapshot);

        UpdateVariantRequest request = UpdateVariantRequest.builder()
                .sku("DELL-NEW-01")
                .price(BigDecimal.valueOf(22000000))
                .ram("16GB")
                .storage("512GB")
                .color("Bạc")
                .status("INACTIVE")
                .build();

        VariantSnapshot result = productVariantService.updateVariant(1L, 10L, request);

        assertNotNull(result);
        assertEquals("DELL-NEW-01", result.getSku());
        assertEquals(false, result.getActive(), "Trạng thái active=false vẫn được bảo toàn");
        verify(productVariantRepository).findByIdNative(10L);
    }

    @Test
    @DisplayName("Trùng SKU với biến thể khác (kể cả biến thể đang active = false) -> ném BusinessException 400 SKU_ALREADY_EXISTS")
    void updateVariant_duplicateSkuWithInactiveVariant_throws400() {
        ProductVariant variant = ProductVariant.builder()
                .id(10L)
                .product(sampleProduct)
                .sku("DELL-OLD-01")
                .price(BigDecimal.valueOf(20000000))
                .active(true)
                .build();

        when(productVariantRepository.findByIdNative(10L)).thenReturn(Optional.of(variant));
        when(productVariantRepository.existsBySkuAndIdNotNative(eq("EXISTING-SKU"), eq(10L))).thenReturn(true);

        UpdateVariantRequest request = UpdateVariantRequest.builder()
                .sku("EXISTING-SKU")
                .price(BigDecimal.valueOf(22000000))
                .ram("16GB")
                .storage("512GB")
                .color("Bạc")
                .build();

        BusinessException ex = assertThrows(BusinessException.class, () -> productVariantService.updateVariant(1L, 10L, request));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("SKU_ALREADY_EXISTS", ex.getCode());
    }

    @Test
    @DisplayName("Cập nhật trạng thái active của biến thể đồng bộ cả active và status")
    void updateVariantActiveStatus_syncsBothActiveAndStatus() {
        when(productVariantRepository.updateActiveStatusAndStatus(1L, 10L, false, "INACTIVE")).thenReturn(1);

        assertDoesNotThrow(() -> productVariantService.updateVariantActiveStatus(1L, 10L, false));

        verify(productVariantRepository).updateActiveStatusAndStatus(1L, 10L, false, "INACTIVE");
    }

    @Test
    @DisplayName("getVariantById gọi findByIdNative để xem được cả biến thể ngừng bán")
    void getVariantById_inactiveVariant_returnsSnapshot() {
        ProductVariant inactiveVariant = ProductVariant.builder()
                .id(10L)
                .product(sampleProduct)
                .sku("DELL-OLD-01")
                .price(BigDecimal.valueOf(20000000))
                .active(false)
                .build();

        when(productVariantRepository.findByIdNative(10L)).thenReturn(Optional.of(inactiveVariant));
        when(productMapper.toVariantSnapshot(inactiveVariant)).thenReturn(VariantSnapshot.builder().id(10L).sku("DELL-OLD-01").active(false).build());

        VariantSnapshot result = productVariantService.getVariantById(1L, 10L);

        assertNotNull(result);
        assertEquals(false, result.getActive());
        verify(productVariantRepository).findByIdNative(10L);
    }

    @Test
    @DisplayName("Tạo hoặc cập nhật biến thể với status không hợp lệ (không phải ACTIVE/INACTIVE) -> ném BusinessException 400")
    void createOrUpdateVariant_invalidStatus_throws400() {
        when(productRepository.findById(1L)).thenReturn(Optional.of(sampleProduct));
        when(productVariantRepository.existsBySkuNative("DELL-NEW-99")).thenReturn(false);

        CreateVariantRequest createReq = CreateVariantRequest.builder()
                .productId(1L)
                .sku("DELL-NEW-99")
                .variantName("16GB - 512GB")
                .price(BigDecimal.valueOf(25000000))
                .ram("16GB")
                .storage("512GB")
                .color("Bạc")
                .status("INVALID_STATE")
                .build();

        BusinessException createEx = assertThrows(BusinessException.class,
                () -> productVariantService.createVariant(1L, createReq));
        assertEquals(HttpStatus.BAD_REQUEST, createEx.getStatus());
        assertEquals("INVALID_VARIANT_STATUS", createEx.getCode());

        ProductVariant existing = ProductVariant.builder()
                .id(10L)
                .product(sampleProduct)
                .sku("DELL-OLD-01")
                .price(BigDecimal.valueOf(20000000))
                .active(true)
                .status("ACTIVE")
                .build();
        when(productVariantRepository.findByIdNative(10L)).thenReturn(Optional.of(existing));

        UpdateVariantRequest updateReq = UpdateVariantRequest.builder()
                .sku("DELL-OLD-01")
                .variantName("16GB - 512GB")
                .price(BigDecimal.valueOf(21000000))
                .ram("16GB")
                .storage("512GB")
                .color("Bạc")
                .status("UNKNOWN")
                .build();

        BusinessException updateEx = assertThrows(BusinessException.class,
                () -> productVariantService.updateVariant(1L, 10L, updateReq));
        assertEquals(HttpStatus.BAD_REQUEST, updateEx.getStatus());
        assertEquals("INVALID_VARIANT_STATUS", updateEx.getCode());
    }

    @Test
    @DisplayName("Tạo, sửa và đổi trạng thái biến thể phát CatalogProductChangedEvent cho productId cha")
    void variantMutationsPublishCatalogProductChangedEvent() {
        ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
        ProductVariantServiceImpl publishingService = new ProductVariantServiceImpl(
                productVariantRepository,
                productRepository,
                productMapper,
                publisher
        );

        when(productRepository.findById(1L)).thenReturn(Optional.of(sampleProduct));
        when(productVariantRepository.existsBySkuNative("XPS-16-512")).thenReturn(false);
        when(productVariantRepository.save(any(ProductVariant.class))).thenAnswer(inv -> inv.getArgument(0));
        when(productMapper.toVariantSnapshot(any(ProductVariant.class))).thenReturn(VariantSnapshot.builder().id(10L).sku("XPS-16-512").build());

        publishingService.createVariant(1L, CreateVariantRequest.builder()
                .productId(1L)
                .sku("XPS-16-512")
                .variantName("16GB - 512GB")
                .price(BigDecimal.valueOf(30_000_000))
                .ram("16GB")
                .storage("512GB")
                .color("Bạc")
                .status("ACTIVE")
                .build());

        ProductVariant existing = ProductVariant.builder()
                .id(10L).product(sampleProduct).sku("XPS-16-512").price(BigDecimal.valueOf(30_000_000))
                .active(true).status("ACTIVE").build();
        when(productVariantRepository.findByIdNative(10L)).thenReturn(Optional.of(existing));
        publishingService.updateVariant(1L, 10L, UpdateVariantRequest.builder()
                .sku("XPS-16-512").variantName("16GB - 512GB").price(BigDecimal.valueOf(29_000_000))
                .ram("16GB").storage("512GB").color("Bạc").status("ACTIVE").build());

        when(productVariantRepository.updateActiveStatusAndStatus(1L, 10L, false, "INACTIVE")).thenReturn(1);
        publishingService.updateVariantActiveStatus(1L, 10L, false);

        ArgumentCaptor<CatalogProductChangedEvent> captor = ArgumentCaptor.forClass(CatalogProductChangedEvent.class);
        verify(publisher, times(3)).publishEvent(captor.capture());
        assertEquals(List.of(
                new CatalogProductChangedEvent(1L, CatalogProductChangedEvent.ChangeType.UPSERT),
                new CatalogProductChangedEvent(1L, CatalogProductChangedEvent.ChangeType.UPSERT),
                new CatalogProductChangedEvent(1L, CatalogProductChangedEvent.ChangeType.STATUS_CHANGED)
        ), captor.getAllValues());
    }

    @Test
    @DisplayName("Tạo và cập nhật biến thể với discountPrice hợp lệ sẽ lưu đúng giá khuyến mãi và cho phép xóa về null")
    void createAndUpdateVariant_withValidDiscountPrice_persistsAndClears() {
        when(productRepository.findById(1L)).thenReturn(Optional.of(sampleProduct));
        when(productVariantRepository.existsBySkuNative("HP-ENVY16-16-512")).thenReturn(false);
        when(productVariantRepository.save(any(ProductVariant.class))).thenAnswer(inv -> inv.getArgument(0));
        when(productMapper.toVariantSnapshot(any(ProductVariant.class))).thenAnswer(inv -> {
            ProductVariant v = inv.getArgument(0);
            return VariantSnapshot.builder()
                    .id(v.getId())
                    .sku(v.getSku())
                    .price(v.getPrice())
                    .discountPrice(v.getDiscountPrice())
                    .status(v.getStatus())
                    .active(v.isActive())
                    .build();
        });

        CreateVariantRequest createReq = CreateVariantRequest.builder()
                .productId(1L)
                .sku("HP-ENVY16-16-512")
                .variantName("16GB - 512GB SSD")
                .price(BigDecimal.valueOf(37_990_000))
                .discountPrice(BigDecimal.valueOf(34_191_000))
                .ram("16GB")
                .storage("512GB SSD")
                .color("Bạc")
                .status("ACTIVE")
                .build();

        VariantSnapshot created = productVariantService.createVariant(1L, createReq);
        assertEquals(BigDecimal.valueOf(34_191_000), created.getDiscountPrice());

        ProductVariant existing = ProductVariant.builder()
                .id(20L)
                .product(sampleProduct)
                .sku("HP-ENVY16-16-512")
                .price(BigDecimal.valueOf(37_990_000))
                .discountPrice(BigDecimal.valueOf(34_191_000))
                .status("ACTIVE")
                .active(true)
                .build();
        when(productVariantRepository.findByIdNative(20L)).thenReturn(Optional.of(existing));

        UpdateVariantRequest clearDiscountReq = UpdateVariantRequest.builder()
                .sku("HP-ENVY16-16-512")
                .variantName("16GB - 512GB SSD")
                .price(BigDecimal.valueOf(37_990_000))
                .discountPrice(null)
                .ram("16GB")
                .storage("512GB SSD")
                .color("Bạc")
                .status("ACTIVE")
                .build();

        VariantSnapshot updated = productVariantService.updateVariant(1L, 20L, clearDiscountReq);
        assertNull(updated.getDiscountPrice());
    }

    @Test
    @DisplayName("discountPrice >= price hoặc <= 0 khi tạo/sửa biến thể -> ném BusinessException 400 INVALID_DISCOUNT_PRICE")
    void createOrUpdateVariant_invalidDiscountPrice_throws400() {
        when(productRepository.findById(1L)).thenReturn(Optional.of(sampleProduct));
        when(productVariantRepository.existsBySkuNative("HP-ENVY16-BAD")).thenReturn(false);

        CreateVariantRequest equalPriceReq = CreateVariantRequest.builder()
                .productId(1L)
                .sku("HP-ENVY16-BAD")
                .variantName("16GB - 512GB")
                .price(BigDecimal.valueOf(30_000_000))
                .discountPrice(BigDecimal.valueOf(30_000_000))
                .ram("16GB")
                .storage("512GB")
                .color("Bạc")
                .status("ACTIVE")
                .build();

        BusinessException createEx = assertThrows(BusinessException.class,
                () -> productVariantService.createVariant(1L, equalPriceReq));
        assertEquals(HttpStatus.BAD_REQUEST, createEx.getStatus());
        assertEquals("INVALID_DISCOUNT_PRICE", createEx.getCode());

        ProductVariant existing = ProductVariant.builder()
                .id(21L)
                .product(sampleProduct)
                .sku("HP-ENVY16-BAD")
                .price(BigDecimal.valueOf(30_000_000))
                .status("ACTIVE")
                .active(true)
                .build();
        when(productVariantRepository.findByIdNative(21L)).thenReturn(Optional.of(existing));

        UpdateVariantRequest higherPriceReq = UpdateVariantRequest.builder()
                .sku("HP-ENVY16-BAD")
                .variantName("16GB - 512GB")
                .price(BigDecimal.valueOf(30_000_000))
                .discountPrice(BigDecimal.valueOf(32_000_000))
                .ram("16GB")
                .storage("512GB")
                .color("Bạc")
                .status("ACTIVE")
                .build();

        BusinessException updateEx = assertThrows(BusinessException.class,
                () -> productVariantService.updateVariant(1L, 21L, higherPriceReq));
        assertEquals(HttpStatus.BAD_REQUEST, updateEx.getStatus());
        assertEquals("INVALID_DISCOUNT_PRICE", updateEx.getCode());
    }

    @Test
    @DisplayName("createVariant: Khi bỏ trống SKU -> tự sinh SKU duy nhất hợp lệ và thử lại nếu trùng")
    void createVariant_blankSku_autoGeneratesUniqueValidSku() {
        when(productRepository.findById(1L)).thenReturn(Optional.of(sampleProduct));
        // Lần kiểm tra đầu tiên giả lập trùng để kiểm chứng cơ chế sinh lại SKU mới
        when(productVariantRepository.existsBySkuNative(anyString()))
                .thenReturn(true)
                .thenReturn(false);
        when(productVariantRepository.save(any(ProductVariant.class)))
                .thenAnswer(inv -> {
                    ProductVariant saved = inv.getArgument(0);
                    saved.setId(55L);
                    return saved;
                });
        when(productMapper.toVariantSnapshot(any(ProductVariant.class))).thenAnswer(inv -> {
            ProductVariant v = inv.getArgument(0);
            return VariantSnapshot.builder().id(v.getId()).sku(v.getSku()).price(v.getPrice()).build();
        });

        CreateVariantRequest req = CreateVariantRequest.builder()
                .productId(1L)
                .sku("   ")
                .variantName("32GB - 1TB SSD")
                .price(BigDecimal.valueOf(45_000_000))
                .ram("32GB")
                .storage("1TB SSD")
                .color("Đen")
                .status("ACTIVE")
                .build();

        VariantSnapshot created = productVariantService.createVariant(1L, req);

        assertNotNull(created.getSku());
        assertFalse(created.getSku().isBlank());
        assertTrue(created.getSku().matches("^[A-Z0-9-]+$"), "SKU tự sinh phải khớp ^[A-Z0-9-]+$: " + created.getSku());
        verify(productVariantRepository, times(2)).existsBySkuNative(anyString());
        verify(productVariantRepository).save(any(ProductVariant.class));
    }

    @Test
    @DisplayName("updateVariant: Khi bỏ trống SKU -> giữ nguyên SKU hiện tại của biến thể")
    void updateVariant_blankSku_preservesExistingSku() {
        ProductVariant existing = ProductVariant.builder()
                .id(22L)
                .product(sampleProduct)
                .sku("HP-ENVY16-16-512")
                .price(BigDecimal.valueOf(37_990_000))
                .ram("16GB")
                .storage("512GB SSD")
                .color("Bạc")
                .status("ACTIVE")
                .active(true)
                .build();
        when(productVariantRepository.findByIdNative(22L)).thenReturn(Optional.of(existing));
        when(productVariantRepository.save(any(ProductVariant.class))).thenAnswer(inv -> inv.getArgument(0));
        when(productMapper.toVariantSnapshot(any(ProductVariant.class))).thenAnswer(inv -> {
            ProductVariant v = inv.getArgument(0);
            return VariantSnapshot.builder().id(v.getId()).sku(v.getSku()).price(v.getPrice()).build();
        });

        UpdateVariantRequest req = UpdateVariantRequest.builder()
                .sku(null)
                .variantName("16GB - 1TB SSD")
                .price(BigDecimal.valueOf(39_990_000))
                .ram("16GB")
                .storage("1TB SSD")
                .color("Bạc")
                .status("ACTIVE")
                .build();

        VariantSnapshot updated = productVariantService.updateVariant(1L, 22L, req);

        assertEquals("HP-ENVY16-16-512", updated.getSku());
        verify(productVariantRepository, never()).existsBySkuAndIdNotNative(any(), anyLong());
    }
}
