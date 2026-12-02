package org.akira.laptopstore.catalog.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.akira.laptopstore.common.dto.PageResponse;
import org.springframework.data.domain.PageRequest;
import org.akira.laptopstore.catalog.dto.request.CreateCategoryRequest;
import org.akira.laptopstore.catalog.dto.request.UpdateCategoryRequest;
import org.akira.laptopstore.catalog.dto.response.CategoryResponse;
import org.akira.laptopstore.catalog.service.CategoryService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;


/** STAFF và ADMIN được đọc danh mục. Các thao tác ghi thuộc ADMIN. */
@RestController
@Validated
@RequestMapping("/api/v1/admin/categories")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminCategoryController {
    private final CategoryService categoryService;

    // Lấy toàn bộ danh mục (chỉ đọc cho STAFF, đầy đủ CRUD cho ADMIN)
    @GetMapping(params = "!page")
    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    public ResponseEntity<List<CategoryResponse>> getAllCategories() {
        return ResponseEntity.ok(categoryService.findAllCategoriesForAdmin());
    }

    @GetMapping(params = "page")
    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    public PageResponse<CategoryResponse> getCategoriesPage(
            @RequestParam @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return PageResponse.from(categoryService.findCategoriesForAdmin(PageRequest.of(page, size)));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<String> updateCategoryStatus(@PathVariable Long id, @RequestParam boolean active) {
        categoryService.updateCategoryStatus(id, active);
        return ResponseEntity.ok(active ? "Kích hoạt danh mục thành công!" : "Tạm ẩn danh mục thành công!");
    }


    @PostMapping
    public ResponseEntity<CategoryResponse> createCategory(@Valid @RequestBody CreateCategoryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(categoryService.createCategory(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<CategoryResponse> updateCategory(
            @PathVariable Long id,
            @Valid @RequestBody UpdateCategoryRequest request) {
        return ResponseEntity.ok(categoryService.updateCategory(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<String> deleteCategory(@PathVariable Long id) {
        categoryService.deleteCategory(id);
        return ResponseEntity.ok("Tạm ẩn danh mục thành công!");
    }
}

