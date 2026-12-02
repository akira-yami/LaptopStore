package org.akira.laptopstore.catalog.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.akira.laptopstore.common.dto.PageResponse;
import org.springframework.data.domain.PageRequest;
import org.akira.laptopstore.catalog.dto.request.CreateBrandRequest;
import org.akira.laptopstore.catalog.dto.request.UpdateBrandRequest;
import org.akira.laptopstore.catalog.dto.response.BrandResponse;
import org.akira.laptopstore.catalog.dto.response.UploadedProductMediaResponse;
import org.akira.laptopstore.catalog.service.BrandService;
import org.akira.laptopstore.catalog.service.ProductMediaService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** STAFF và ADMIN được đọc thương hiệu. Ghi dữ liệu và tải logo thuộc ADMIN. */
@RestController
@Validated
@RequestMapping("/api/v1/admin/brands")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminBrandController {

    private final BrandService brandService;
    private final ProductMediaService productMediaService;

    // Lấy toàn bộ thương hiệu (chỉ đọc cho STAFF, đầy đủ CRUD cho ADMIN)
    @GetMapping(params = "!page")
    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    public ResponseEntity<List<BrandResponse>> getAllBrands() {
        return ResponseEntity.ok(brandService.findAllBrandsForAdmin());
    }

    @GetMapping(params = "page")
    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    public PageResponse<BrandResponse> getBrandsPage(
            @RequestParam @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return PageResponse.from(brandService.findBrandsForAdmin(PageRequest.of(page, size)));
    }

    @PostMapping(value = "/logo/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<UploadedProductMediaResponse> uploadBrandLogo(
            @RequestPart("file") MultipartFile file) {
        List<UploadedProductMediaResponse> uploaded = productMediaService.uploadImages(List.of(file));
        return ResponseEntity.status(HttpStatus.CREATED).body(uploaded.get(0));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<String> updateBrandStatus(@PathVariable Long id, @RequestParam boolean active) {
        brandService.updateBrandStatus(id, active);
        return ResponseEntity.ok(active ? "Kích hoạt thương hiệu thành công!" : "Tạm ẩn thương hiệu thành công!");
    }


    @PostMapping
    public ResponseEntity<BrandResponse> createBrand(@Valid @RequestBody CreateBrandRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(brandService.createBrand(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<BrandResponse> updateBrand(
            @PathVariable Long id, 
            @Valid @RequestBody UpdateBrandRequest request) {
        return ResponseEntity.ok(brandService.updateBrand(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<String> deleteBrand(@PathVariable Long id) {
        brandService.deleteBrand(id);
        return ResponseEntity.ok("Xóa thương hiệu thành công!");
    }
}

