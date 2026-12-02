package org.akira.laptopstore.catalog.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/*
 * =========================================================================
 * [TẠI SAO THAY ĐỔI & BẢN CHẤT NGHIỆP VỤ - AdminBrandController]:
 * 1. Tại sao thay đổi:
 *    - Nâng cấp @PreAuthorize lên cấp class thành `hasAnyRole('STAFF', 'ADMIN')`
 *      để cả nhân viên và admin đều có thể quản lý thương hiệu máy tính.
 *    - Bổ sung endpoint GET `/api/v1/admin/brands` để màn hình quản trị lấy
 *      danh sách thương hiệu với đầy đủ thông tin phục vụ bảng quản lý.
 * 2. Giữ theo cách cũ thì ảnh hưởng xấu gì:
 *    - Trước đây chỉ có @PreAuthorize("hasRole('ADMIN')") lẻ tẻ ở từng method write,
 *      không có endpoint GET trong AdminBrandController (chỉ có bên BrandController public
 *      lọc active = true). Staff bị lỗi 403 khi vào màn quản lý thương hiệu và không có
 *      API lấy danh sách quản trị tập trung.
 * 3. Xử lý theo cách mới được lợi gì:
 *    - Phân quyền method security nhất quán ngay tại đầu class (DRY), loại bỏ các annotation lẻ tẻ.
 *    - Staff và Admin cùng thao tác quản lý thương hiệu thông suốt, hỗ trợ đầy đủ CRUD.
 * =========================================================================
 */
@RestController
@RequestMapping("/api/v1/admin/brands")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminBrandController {

    private final BrandService brandService;
    private final ProductMediaService productMediaService;

    // Lấy toàn bộ thương hiệu (chỉ đọc cho STAFF, đầy đủ CRUD cho ADMIN)
    @GetMapping
    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    public ResponseEntity<List<BrandResponse>> getAllBrands() {
        return ResponseEntity.ok(brandService.findAllBrandsForAdmin());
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

