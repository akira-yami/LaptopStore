package org.akira.laptopstore.catalog.service.impl;

import lombok.RequiredArgsConstructor;

import org.akira.laptopstore.catalog.dto.request.CreateBrandRequest;
import org.akira.laptopstore.catalog.dto.request.UpdateBrandRequest;
import org.akira.laptopstore.catalog.dto.response.BrandResponse;
import org.akira.laptopstore.catalog.entity.Brand;
import org.akira.laptopstore.catalog.repository.BrandRepository;
import org.akira.laptopstore.catalog.repository.ProductRepository;
import org.akira.laptopstore.catalog.service.BrandService;
import org.akira.laptopstore.catalog.service.ProductMediaService;
import org.akira.laptopstore.catalog.mapper.BrandMapper;

import org.akira.laptopstore.exception.BusinessException;
import org.akira.laptopstore.exception.ResourceNotFoundException;

import org.springframework.http.HttpStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class BrandServiceImpl implements BrandService {

    private final BrandRepository brandRepository;
    private final BrandMapper brandMapper;
    private final ProductRepository productRepository;
    private final ProductMediaService productMediaService;

    @Override
    public List<BrandResponse> findAllBrands() {
        // Lấy danh sách từ DB (chỉ active = true nhờ @SQLRestriction)
        return brandRepository.findAll()
                .stream()
                .map(brandMapper::toResponse)
                .toList();
    }

    @Override
    public List<BrandResponse> findAllBrandsForAdmin() {
        // Lấy toàn bộ thương hiệu (kể cả active = false / tạm ẩn) cho Admin/Staff
        return brandRepository.findAllIncludeInactive()
                .stream()
                .map(brandMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<BrandResponse> findBrandsForAdmin(Pageable pageable) {
        return brandRepository.findAllIncludeInactive(pageable).map(brandMapper::toResponse);
    }

    @Override
    public BrandResponse findBrandById(Long id) {
        Brand brand = brandRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thương hiệu với ID: " + id));
        
        return brandMapper.toResponse(brand);
    }
    
    @Override
    @Transactional
    public BrandResponse createBrand(CreateBrandRequest request) {
        // 1. Chốt chặn: Kiểm tra tên Brand đã tồn tại chưa (dùng native query để quét cả bản ghi ẩn)
        if (brandRepository.existsByNameNative(request.getName().trim())) {
            throw new BusinessException(
                org.springframework.http.HttpStatus.BAD_REQUEST, 
                "BRAND_NAME_ALREADY_EXISTS", 
                "Tên thương hiệu '" + request.getName() + "' đã tồn tại!"
            );
        }

        String normalizedLogoUrl = normalizeAndValidateLogoUrl(request.getLogoUrl());

        // 2. Map dữ liệu và lưu
        Brand brand = Brand.builder()
                .name(request.getName().trim())
                .description(request.getDescription())
                .logoUrl(normalizedLogoUrl)
                .active(true)
                .build();

        Brand savedBrand = brandRepository.save(brand);
        savedBrand.setLogoUrl(productMediaService.attachBrandLogo(savedBrand.getId(), normalizedLogoUrl));
        return brandMapper.toResponse(savedBrand); 
    }

    @Override
    @Transactional
    public BrandResponse updateBrand(Long id, UpdateBrandRequest request) {
        // 1. Tìm Brand cần update (hỗ trợ cả brand đang tạm ẩn)
        Brand existingBrand = brandRepository.findByIdNative(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thương hiệu với ID: " + id));

        // 2. Chốt chặn: Nếu tên bị đổi, kiểm tra xem có trùng với hãng KHÁC không
        if (!existingBrand.getName().equalsIgnoreCase(request.getName().trim())) {
            if (brandRepository.existsByNameAndIdNotNative(request.getName().trim(), id)) {
                throw new BusinessException(
                    org.springframework.http.HttpStatus.BAD_REQUEST, 
                    "BRAND_NAME_ALREADY_EXISTS", 
                    "Tên thương hiệu '" + request.getName() + "' đã bị trùng với hãng khác!"
                );
            }
        }

        existingBrand.setName(request.getName().trim());
        existingBrand.setDescription(request.getDescription());
        if (request.getLogoUrl() != null) {
            String normalizedLogoUrl = normalizeAndValidateLogoUrl(request.getLogoUrl());
            if (!Objects.equals(normalizedLogoUrl, existingBrand.getLogoUrl())) {
                existingBrand.setLogoUrl(productMediaService.attachBrandLogo(id, normalizedLogoUrl));
            }
        }

        Brand updatedBrand = brandRepository.save(existingBrand);
        return brandMapper.toResponse(updatedBrand);
    }

    private String normalizeAndValidateLogoUrl(String rawLogoUrl) {
        if (rawLogoUrl == null) {
            return null;
        }
        String trimmed = rawLogoUrl.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (!trimmed.startsWith("https://")
                && !trimmed.startsWith("http://")
                && !trimmed.startsWith("/uploads/")
                && !trimmed.startsWith("/images/")
                && !trimmed.startsWith("/api/v1/products/media/")) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_BRAND_LOGO_URL",
                    "Đường dẫn logo thương hiệu phải bắt đầu bằng https://, http://, /uploads/, /images/ hoặc /api/v1/products/media/"
            );
        }
        return trimmed;
    }

    @Override
    @Transactional
    public void updateBrandStatus(Long id, boolean active) {
        if (!active) {
            ensureNoActiveProducts(id);
        }
        int updated = brandRepository.updateActiveStatus(id, active);
        if (updated == 0) {
            throw new ResourceNotFoundException("Không tìm thấy thương hiệu với ID: " + id);
        }
    }

    @Override
    @Transactional
    public void deleteBrand(Long id) {
        // 1. Kiểm tra tồn tại
        Brand existingBrand = brandRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thương hiệu với ID: " + id));

        ensureNoActiveProducts(id);

        // 2. Xóa!
        // Nhờ phép thuật của @SQLDelete trong Entity, lệnh này sẽ tự động chuyển thành UPDATE active = false!
        brandRepository.delete(existingBrand);
    }

    private void ensureNoActiveProducts(Long brandId) {
        if (productRepository.existsActiveByBrandId(brandId)) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "BRAND_HAS_ACTIVE_PRODUCTS",
                    "Không thể ẩn hoặc xóa thương hiệu khi vẫn còn sản phẩm đang hoạt động"
            );
        }
    }
}
