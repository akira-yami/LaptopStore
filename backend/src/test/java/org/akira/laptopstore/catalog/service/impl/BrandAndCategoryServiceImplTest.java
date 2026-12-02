package org.akira.laptopstore.catalog.service.impl;

import org.akira.laptopstore.catalog.dto.response.BrandResponse;
import org.akira.laptopstore.catalog.dto.response.CategoryResponse;
import org.akira.laptopstore.catalog.entity.Brand;
import org.akira.laptopstore.catalog.entity.Category;
import org.akira.laptopstore.catalog.mapper.BrandMapper;
import org.akira.laptopstore.catalog.mapper.CategoryMapper;
import org.akira.laptopstore.catalog.repository.BrandRepository;
import org.akira.laptopstore.catalog.repository.CategoryRepository;
import org.akira.laptopstore.catalog.repository.ProductRepository;
import org.akira.laptopstore.exception.BusinessException;
import org.akira.laptopstore.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BrandAndCategoryServiceImplTest {

    @Mock
    private BrandRepository brandRepository;

    @Mock
    private BrandMapper brandMapper;

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private CategoryMapper categoryMapper;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private org.akira.laptopstore.catalog.service.ProductMediaService productMediaService;

    private BrandServiceImpl brandService;
    private CategoryServiceImpl categoryService;

    @BeforeEach
    void setUp() {
        lenient().when(productMediaService.attachBrandLogo(nullable(Long.class), nullable(String.class)))
                .thenAnswer(invocation -> invocation.getArgument(1));
        brandService = new BrandServiceImpl(brandRepository, brandMapper, productRepository, productMediaService);
        categoryService = new CategoryServiceImpl(categoryRepository, categoryMapper, productRepository);
    }

    @Test
    @DisplayName("Public findBrandById chỉ dùng findById (@SQLRestriction active=true), không lộ brand đã tạm ẩn")
    void findBrandById_usesActiveRestrictedFindById() {
        Brand activeBrand = Brand.builder().id(1L).name("Apple").active(true).build();
        when(brandRepository.findById(1L)).thenReturn(Optional.of(activeBrand));
        when(brandMapper.toResponse(activeBrand))
                .thenReturn(BrandResponse.builder().id(1L).name("Apple").active(true).build());

        BrandResponse response = brandService.findBrandById(1L);

        assertEquals("Apple", response.getName());
        verify(brandRepository).findById(1L);
        verify(brandRepository, never()).findByIdNative(anyLong());
    }

    @Test
    @DisplayName("Public findBrandById trả 404 khi brand không tồn tại hoặc đã tạm ẩn")
    void findBrandById_hiddenOrMissing_throwsNotFound() {
        when(brandRepository.findById(2L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> brandService.findBrandById(2L));
        verify(brandRepository).findById(2L);
        verify(brandRepository, never()).findByIdNative(anyLong());
    }

    @Test
    @DisplayName("Public findCategoryById chỉ dùng findById (@SQLRestriction active=true), không lộ category đã tạm ẩn")
    void findCategoryById_usesActiveRestrictedFindById() {
        Category activeCategory = Category.builder().id(1L).name("Gaming").active(true).build();
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(activeCategory));
        when(categoryMapper.toResponse(activeCategory))
                .thenReturn(CategoryResponse.builder().id(1L).name("Gaming").active(true).build());

        CategoryResponse response = categoryService.findCategoryById(1L);

        assertEquals("Gaming", response.getName());
        verify(categoryRepository).findById(1L);
        verify(categoryRepository, never()).findByIdNative(anyLong());
    }

    @Test
    @DisplayName("Public findCategoryById trả 404 khi category không tồn tại hoặc đã tạm ẩn")
    void findCategoryById_hiddenOrMissing_throwsNotFound() {
        when(categoryRepository.findById(2L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> categoryService.findCategoryById(2L));
        verify(categoryRepository).findById(2L);
        verify(categoryRepository, never()).findByIdNative(anyLong());
    }

    @Test
    @DisplayName("Admin findAllBrandsForAdmin và updateBrandStatus hoạt động đúng")
    void adminBrandOperations_workAsExpected() {
        Brand hidden = Brand.builder().id(2L).name("Acer").active(false).build();
        when(brandRepository.findAllIncludeInactive()).thenReturn(List.of(hidden));
        when(brandMapper.toResponse(hidden))
                .thenReturn(BrandResponse.builder().id(2L).name("Acer").active(false).build());
        when(brandRepository.updateActiveStatus(2L, true)).thenReturn(1);
        when(brandRepository.updateActiveStatus(999L, true)).thenReturn(0);

        List<BrandResponse> brands = brandService.findAllBrandsForAdmin();
        assertEquals(1, brands.size());
        assertEquals(false, brands.get(0).isActive());

        brandService.updateBrandStatus(2L, true);
        verify(brandRepository).updateActiveStatus(2L, true);
        assertThrows(ResourceNotFoundException.class, () -> brandService.updateBrandStatus(999L, true));
    }

    @Test
    @DisplayName("Admin findAllCategoriesForAdmin và updateCategoryStatus hoạt động đúng")
    void adminCategoryOperations_workAsExpected() {
        Category hidden = Category.builder().id(3L).name("Workstation").active(false).build();
        when(categoryRepository.findAllIncludeInactive()).thenReturn(List.of(hidden));
        when(categoryMapper.toResponse(hidden))
                .thenReturn(CategoryResponse.builder().id(3L).name("Workstation").active(false).build());
        when(categoryRepository.updateActiveStatus(3L, true)).thenReturn(1);
        when(categoryRepository.updateActiveStatus(999L, true)).thenReturn(0);

        List<CategoryResponse> categories = categoryService.findAllCategoriesForAdmin();
        assertEquals(1, categories.size());
        assertEquals(false, categories.get(0).isActive());

        categoryService.updateCategoryStatus(3L, true);
        verify(categoryRepository).updateActiveStatus(3L, true);
        assertThrows(ResourceNotFoundException.class, () -> categoryService.updateCategoryStatus(999L, true));
    }

    @Test
    @DisplayName("Chặn tạm ẩn hoặc xóa Brand khi vẫn còn sản phẩm đang hoạt động (409 BRAND_HAS_ACTIVE_PRODUCTS)")
    void brandDeactivateOrDelete_whenActiveProductsExist_throwsConflict() {
        when(productRepository.existsActiveByBrandId(1L)).thenReturn(true);

        BusinessException statusEx = assertThrows(BusinessException.class,
                () -> brandService.updateBrandStatus(1L, false));
        assertEquals(HttpStatus.CONFLICT, statusEx.getStatus());
        assertEquals("BRAND_HAS_ACTIVE_PRODUCTS", statusEx.getCode());
        verify(brandRepository, never()).updateActiveStatus(anyLong(), anyBoolean());

        Brand existing = Brand.builder().id(1L).name("Apple").active(true).build();
        when(brandRepository.findById(1L)).thenReturn(Optional.of(existing));

        BusinessException deleteEx = assertThrows(BusinessException.class,
                () -> brandService.deleteBrand(1L));
        assertEquals(HttpStatus.CONFLICT, deleteEx.getStatus());
        assertEquals("BRAND_HAS_ACTIVE_PRODUCTS", deleteEx.getCode());
        verify(brandRepository, never()).delete(any());
    }

    @Test
    @DisplayName("Cho phép kích hoạt lại Brand hoặc tạm ẩn/xóa khi không còn sản phẩm hoạt động")
    void brandActivateOrDeactivateWithoutProducts_succeeds() {
        when(brandRepository.updateActiveStatus(1L, true)).thenReturn(1);
        brandService.updateBrandStatus(1L, true);
        verify(productRepository, never()).existsActiveByBrandId(1L);

        when(productRepository.existsActiveByBrandId(1L)).thenReturn(false);
        when(brandRepository.updateActiveStatus(1L, false)).thenReturn(1);
        brandService.updateBrandStatus(1L, false);
        verify(brandRepository).updateActiveStatus(1L, false);
    }

    @Test
    @DisplayName("Chặn tạm ẩn hoặc xóa Category khi vẫn còn sản phẩm đang hoạt động (409 CATEGORY_HAS_ACTIVE_PRODUCTS)")
    void categoryDeactivateOrDelete_whenActiveProductsExist_throwsConflict() {
        when(productRepository.existsActiveByCategoryId(2L)).thenReturn(true);

        BusinessException statusEx = assertThrows(BusinessException.class,
                () -> categoryService.updateCategoryStatus(2L, false));
        assertEquals(HttpStatus.CONFLICT, statusEx.getStatus());
        assertEquals("CATEGORY_HAS_ACTIVE_PRODUCTS", statusEx.getCode());
        verify(categoryRepository, never()).updateActiveStatus(anyLong(), anyBoolean());

        Category existing = Category.builder().id(2L).name("Gaming").active(true).build();
        when(categoryRepository.findById(2L)).thenReturn(Optional.of(existing));

        BusinessException deleteEx = assertThrows(BusinessException.class,
                () -> categoryService.deleteCategory(2L));
        assertEquals(HttpStatus.CONFLICT, deleteEx.getStatus());
        assertEquals("CATEGORY_HAS_ACTIVE_PRODUCTS", deleteEx.getCode());
        verify(categoryRepository, never()).delete(any());
    }

    @Test
    @DisplayName("Cho phép kích hoạt lại Category hoặc tạm ẩn/xóa khi không còn sản phẩm hoạt động")
    void categoryActivateOrDeactivateWithoutProducts_succeeds() {
        when(categoryRepository.updateActiveStatus(2L, true)).thenReturn(1);
        categoryService.updateCategoryStatus(2L, true);
        verify(productRepository, never()).existsActiveByCategoryId(2L);

        when(productRepository.existsActiveByCategoryId(2L)).thenReturn(false);
        when(categoryRepository.updateActiveStatus(2L, false)).thenReturn(1);
        categoryService.updateCategoryStatus(2L, false);
        verify(categoryRepository).updateActiveStatus(2L, false);
    }

    @Test
    @DisplayName("createBrand và updateBrand lưu logoUrl hợp lệ và chặn logoUrl không an toàn")
    void brandCreateAndUpdate_handlesLogoUrl() {
        when(brandRepository.existsByNameNative("Apple")).thenReturn(false);
        when(brandRepository.save(any(Brand.class))).thenAnswer(inv -> {
            Brand b = inv.getArgument(0);
            if (b.getId() == null) b.setId(10L);
            return b;
        });
        when(brandMapper.toResponse(any(Brand.class))).thenAnswer(inv -> {
            Brand b = inv.getArgument(0);
            return BrandResponse.builder()
                    .id(b.getId())
                    .name(b.getName())
                    .description(b.getDescription())
                    .logoUrl(b.getLogoUrl())
                    .active(Boolean.TRUE.equals(b.getActive()))
                    .build();
        });

        org.akira.laptopstore.catalog.dto.request.CreateBrandRequest createReq =
                org.akira.laptopstore.catalog.dto.request.CreateBrandRequest.builder()
                        .name("Apple")
                        .description("MacBook")
                        .logoUrl("  https://cdn.simpleicons.org/apple  ")
                        .build();

        BrandResponse created = brandService.createBrand(createReq);
        assertEquals("https://cdn.simpleicons.org/apple", created.getLogoUrl());

        Brand existing = Brand.builder().id(10L).name("Apple").active(true).build();
        when(brandRepository.findByIdNative(10L)).thenReturn(Optional.of(existing));

        org.akira.laptopstore.catalog.dto.request.UpdateBrandRequest updateReq =
                org.akira.laptopstore.catalog.dto.request.UpdateBrandRequest.builder()
                        .name("Apple")
                        .description("Apple Inc")
                        .logoUrl("/images/brands/apple.svg")
                        .build();

        BrandResponse updated = brandService.updateBrand(10L, updateReq);
        assertEquals("/images/brands/apple.svg", updated.getLogoUrl());

        org.akira.laptopstore.catalog.dto.request.UpdateBrandRequest badReq =
                org.akira.laptopstore.catalog.dto.request.UpdateBrandRequest.builder()
                        .name("Apple")
                        .logoUrl("javascript:alert(1)")
                        .build();

        BusinessException ex = assertThrows(BusinessException.class, () -> brandService.updateBrand(10L, badReq));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("INVALID_BRAND_LOGO_URL", ex.getCode());
    }

    @Test
    @DisplayName("createBrand và updateBrand chấp nhận logoUrl đã upload qua /api/v1/products/media/")
    void brandCreateAndUpdate_allowsUploadedMediaLogoUrl() {
        when(brandRepository.existsByNameNative("MSI")).thenReturn(false);
        when(brandRepository.save(any(Brand.class))).thenAnswer(inv -> {
            Brand b = inv.getArgument(0);
            if (b.getId() == null) b.setId(11L);
            return b;
        });
        when(brandMapper.toResponse(any(Brand.class))).thenAnswer(inv -> {
            Brand b = inv.getArgument(0);
            return BrandResponse.builder()
                    .id(b.getId())
                    .name(b.getName())
                    .description(b.getDescription())
                    .logoUrl(b.getLogoUrl())
                    .active(Boolean.TRUE.equals(b.getActive()))
                    .build();
        });

        org.akira.laptopstore.catalog.dto.request.CreateBrandRequest createReq =
                org.akira.laptopstore.catalog.dto.request.CreateBrandRequest.builder()
                        .name("MSI")
                        .description("Gaming")
                        .logoUrl("/api/v1/products/media/42")
                        .build();

        BrandResponse created = brandService.createBrand(createReq);
        assertEquals("/api/v1/products/media/42", created.getLogoUrl());

        Brand existing = Brand.builder().id(11L).name("MSI").active(true).build();
        when(brandRepository.findByIdNative(11L)).thenReturn(Optional.of(existing));

        org.akira.laptopstore.catalog.dto.request.UpdateBrandRequest updateReq =
                org.akira.laptopstore.catalog.dto.request.UpdateBrandRequest.builder()
                        .name("MSI")
                        .logoUrl("/api/v1/products/media/99")
                        .build();

        BrandResponse updated = brandService.updateBrand(11L, updateReq);
        assertEquals("/api/v1/products/media/99", updated.getLogoUrl());
    }
}
