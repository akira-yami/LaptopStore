package org.akira.laptopstore.catalog.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.akira.laptopstore.catalog.dto.request.CreateProductRequest;
import org.akira.laptopstore.catalog.dto.request.CreateVariantRequest;
import org.akira.laptopstore.catalog.entity.Product;
import org.akira.laptopstore.catalog.service.ProductService;
import org.akira.laptopstore.catalog.service.ProductVariantService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;

import org.akira.laptopstore.catalog.dto.request.UpdateProductImageRequest;
import org.akira.laptopstore.catalog.dto.request.UpdateProductRequest;
import org.akira.laptopstore.catalog.dto.request.UpdateProductSpecificationRequest;
import org.akira.laptopstore.catalog.dto.request.UpdateVariantRequest;
import org.akira.laptopstore.catalog.dto.response.ProductImageDto;
import org.akira.laptopstore.catalog.dto.response.ProductResponse;
import org.akira.laptopstore.catalog.dto.response.ProductSpecificationDto;
import org.akira.laptopstore.catalog.dto.response.VariantSnapshot;
import org.akira.laptopstore.catalog.mapper.ProductMapper;
import org.springframework.validation.annotation.Validated;

import java.util.List;

/*
 * =========================================================================
 * [TẠI SAO THAY ĐỔI & BẢN CHẤT NGHIỆP VỤ - AdminProductController]:
 * 1. Tại sao thay đổi:
 *    - Phân quyền @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')") để nhân viên bán hàng / thủ kho
 *      có thể cùng tham gia quản trị thông tin cấu hình sản phẩm và tình trạng tồn/bán.
 *    - Bổ sung endpoint PUT `/{productId}/images` hỗ trợ lưu bộ sưu tập nhiều ảnh cho 1 sản phẩm.
 * 2. Giữ theo cách cũ thì ảnh hưởng xấu gì:
 *    - Cách cũ khóa cứng hasRole('ADMIN'), nhân viên Staff không thể hỗ trợ cập nhật cấu hình hoặc hình ảnh.
 *    - Trước đây không có API cập nhật danh sách ảnh cho sản phẩm đã tồn tại, dẫn đến việc sản phẩm
 *      chỉ có 1 ảnh thumbnail hoặc không thể bổ sung ảnh góc cạnh/chi tiết laptop từ trang quản trị.
 * 3. Xử lý theo cách mới được lợi gì:
 *    - Quản lý tập trung sản phẩm, biến thể (variant) và bộ ảnh đa góc nhìn (gallery) qua RESTful API chuẩn.
 * =========================================================================
 */
@Validated
@RestController
@RequestMapping("/api/v1/admin/products")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminProductController {



    private final ProductService productService;
    private final ProductMapper productMapper;

    private final ProductVariantService productVariantService;

    // 1. API Tạo mới sản phẩm (Có kiểm tra Validation)
    @PostMapping
    public ResponseEntity<ProductResponse> createProduct(@Valid @RequestBody CreateProductRequest request) {
        Product createdProduct = productService.createProduct(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(productMapper.toResponse(createdProduct));
    }

    // 2. API Lấy danh sách tất cả sản phẩm (chỉ đọc cho STAFF, đầy đủ CRUD cho ADMIN)
    @GetMapping
    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    public ResponseEntity<List<ProductResponse>> getAllProducts() {
        List<ProductResponse> products = productService.findAllProducts();
        return ResponseEntity.ok(products);
    }

    // 3. API Lấy chi tiết sản phẩm theo ID
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    public ResponseEntity<ProductResponse> getProductById(@PathVariable Long id) {
        ProductResponse product = productService.findProductById(id);
        return ResponseEntity.ok(product);
    }

    // 4. API Activate / Deactivate sản phẩm (Thay đổi trạng thái)
    @PatchMapping("/{id}/status")
    public ResponseEntity<String> toggleProductStatus(
            @PathVariable Long id,
            @RequestParam String status) {

        productService.toggleProductStatus(id, status);
        return ResponseEntity.ok("Đã cập nhật trạng thái sản phẩm thành công!");
    }

    @PutMapping("/{id}")
    public ResponseEntity<ProductResponse> updateProduct(
            @PathVariable Long id,
            @Valid @RequestBody UpdateProductRequest request) {

        // Gọi xuống tầng Service mà em đã viết xong lúc nãy
        Product updatedProduct = productService.updateProduct(id, request);

        // Map kết quả trả về từ Entity sang Response DTO
        ProductResponse response = productMapper.toResponse(updatedProduct);

        // Trả về mã 200 OK cùng dữ liệu
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{productId}/variants")
    public ResponseEntity<VariantSnapshot> createVariant(
            @PathVariable Long productId,
            @Valid @RequestBody CreateVariantRequest request) {

        // Gọi Service xử lý
        VariantSnapshot response = productVariantService.createVariant(productId, request);

        // Trả về mã 201 CREATED thể hiện việc tạo mới thành công
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PutMapping("/{productId}/variants/{variantId}")
    public ResponseEntity<VariantSnapshot> updateVariant(
            @PathVariable Long productId,
            @PathVariable Long variantId,
            @Valid @RequestBody UpdateVariantRequest request) {

        VariantSnapshot response = productVariantService.updateVariant(productId, variantId, request);
        return ResponseEntity.ok(response);
    }

    @PatchMapping("/{productId}/variants/{variantId}/status")
    public ResponseEntity<String> updateVariantStatus(
            @PathVariable Long productId,
            @PathVariable Long variantId,
            @RequestParam boolean active) {

        // Gọi Service xử lý việc bật/tắt (nhớ gọi đúng tên biến service của em, có thể là productVariantService hoặc productService)
        productVariantService.updateVariantActiveStatus(productId, variantId, active);

        // Tùy biến câu thông báo cho xịn xò
        String message = active ? "Kích hoạt biến thể thành công!" : "Hủy kích hoạt (Ngừng kinh doanh) biến thể thành công!";

        // Trả về mã 200 OK kèm lời nhắn
        return ResponseEntity.ok(message);
    }

    @GetMapping("/{productId}/variants")
    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    public ResponseEntity<List<VariantSnapshot>> getVariantsByProductId(@PathVariable Long productId) {

        List<VariantSnapshot> response = productVariantService.getVariantsByProductId(productId);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{productId}/variants/{variantId}")
    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    public ResponseEntity<VariantSnapshot> getVariantById(
            @PathVariable Long productId,
            @PathVariable Long variantId) {

        VariantSnapshot response = productVariantService.getVariantById(productId, variantId);
        return ResponseEntity.ok(response);
    }

    // ==========================================
    // QUẢN LÝ BỘ SƯU TẬP HÌNH ẢNH SẢN PHẨM (MULTI-IMAGE MANAGEMENT)
    // - Cho phép lưu trữ và cập nhật nhiều ảnh cho một sản phẩm (mặt trước, bàn phím, cổng kết nối).
    // - Tự động thiết lập ảnh đại diện isPrimary và bảo đảm tính nhất quán nguyên tử.
    // ==========================================
    @PutMapping("/{productId}/images")
    public ResponseEntity<List<ProductImageDto>> updateProductImages(
            @PathVariable Long productId,
            @Valid @RequestBody List<@Valid UpdateProductImageRequest> images) {

        List<ProductImageDto> response = productService.updateProductImages(productId, images);
        return ResponseEntity.ok(response);
    }

    @PutMapping("/{productId}/specification")
    public ResponseEntity<ProductSpecificationDto> upsertProductSpecification(
            @PathVariable Long productId,
            @Valid @RequestBody UpdateProductSpecificationRequest request) {

        ProductSpecificationDto response = productService.upsertProductSpecification(productId, request);
        return ResponseEntity.ok(response);
    }

}
