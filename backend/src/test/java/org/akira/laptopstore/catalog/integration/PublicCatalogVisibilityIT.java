package org.akira.laptopstore.catalog.integration;

import org.akira.laptopstore.integration.AbstractPostgresIT;
import org.akira.laptopstore.security.principal.CustomUserDetails;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * FEAT-001: Kênh công khai chỉ hiển thị sản phẩm/biến thể ACTIVE và không lộ tồn kho nội bộ.
 *
 * Seed:
 *  - P1: sản phẩm ACTIVE, có biến thể ACTIVE còn hàng.
 *  - P2: sản phẩm INACTIVE (kèm 1 biến thể ACTIVE) -> phải bị ẩn hoàn toàn khỏi kênh công khai.
 *  - P3: sản phẩm ACTIVE, biến thể INACTIVE -> sản phẩm hiện nhưng biến thể bị loại.
 *  - P4: sản phẩm ACTIVE, biến thể soft-delete (active=false) -> biến thể bị loại.
 *
 * STAFF/ADMIN vẫn thấy đầy đủ biến thể kèm quantity qua /api/v1/admin/products.
 */
class PublicCatalogVisibilityIT extends AbstractPostgresIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private CustomUserDetails staffPrincipal;
    private CustomUserDetails adminPrincipal;

    private Long brandId;
    private Long categoryId;

    private Long activeProductId;      // P1
    private Long inactiveProductId;    // P2
    private Long inactiveVariantProductId; // P3
    private Long softDeletedVariantProductId; // P4

    private String activeSku;
    private String inactiveProductSku;
    private String inactiveVariantSku;
    private String softDeletedVariantSku;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        activeSku = "PCV-ACT-" + suffix;
        inactiveProductSku = "PCV-PINA-" + suffix;
        inactiveVariantSku = "PCV-VINA-" + suffix;
        softDeletedVariantSku = "PCV-VDEL-" + suffix;

        staffPrincipal = new CustomUserDetails(
                7101L, "staff-pcv", "staff-pcv@laptopstore.com", "secret", 0, "ACTIVE",
                List.of(new SimpleGrantedAuthority("ROLE_STAFF")));
        adminPrincipal = new CustomUserDetails(
                7102L, "admin-pcv", "admin-pcv@laptopstore.com", "secret", 0, "ACTIVE",
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));

        brandId = jdbc.queryForObject(
                "insert into brands (name, active) values (?, true) returning id",
                Long.class, "Brand-PCV-" + suffix);
        categoryId = jdbc.queryForObject(
                "insert into categories (name, active) values (?, true) returning id",
                Long.class, "Cat-PCV-" + suffix);

        // P1 ACTIVE product + ACTIVE in-stock variant
        activeProductId = insertProduct("PCV Active " + suffix, "ACTIVE", true);
        insertVariant(activeProductId, activeSku, 5, "ACTIVE", true);

        // P2 INACTIVE product (with an otherwise ACTIVE variant)
        inactiveProductId = insertProduct("PCV Inactive " + suffix, "INACTIVE", true);
        insertVariant(inactiveProductId, inactiveProductSku, 7, "ACTIVE", true);

        // P3 ACTIVE product with an INACTIVE variant
        inactiveVariantProductId = insertProduct("PCV InactiveVariant " + suffix, "ACTIVE", true);
        insertVariant(inactiveVariantProductId, inactiveVariantSku, 3, "INACTIVE", true);

        // P4 ACTIVE product with a soft-deleted (active=false) variant
        softDeletedVariantProductId = insertProduct("PCV SoftDeletedVariant " + suffix, "ACTIVE", true);
        insertVariant(softDeletedVariantProductId, softDeletedVariantSku, 4, "ACTIVE", false);
    }

    private Long insertProduct(String name, String status, boolean active) {
        return jdbc.queryForObject(
                "insert into products (brand_id, category_id, name, status, active) values (?, ?, ?, ?, ?) returning id",
                Long.class, brandId, categoryId, name, status, active);
    }

    private void insertVariant(Long productId, String sku, int quantity, String status, boolean active) {
        jdbc.update(
                "insert into product_variants (product_id, sku, ram, storage, color, price, quantity, status, active) " +
                        "values (?, ?, '16GB', '512GB', 'Silver', 20000000.00, ?, ?, ?)",
                productId, sku, quantity, status, active);
    }

    @AfterEach
    void tearDown() {
        for (Long pid : List.of(activeProductId, inactiveProductId, inactiveVariantProductId, softDeletedVariantProductId)) {
            if (pid != null) {
                jdbc.update("delete from product_variants where product_id = ?", pid);
                jdbc.update("delete from products where id = ?", pid);
            }
        }
        if (brandId != null) {
            jdbc.update("delete from brands where id = ?", brandId);
        }
        if (categoryId != null) {
            jdbc.update("delete from categories where id = ?", categoryId);
        }
    }

    @Test
    @DisplayName("Kênh công khai chỉ trả về sản phẩm/biến thể ACTIVE và không lộ quantity/status")
    void publicEndpoints_excludeInactiveAndHideStock() throws Exception {
        // GET /api/v1/products: có P1, P3, P4; không có P2 (INACTIVE)
        mockMvc.perform(get("/api/v1/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + activeProductId + ")]").exists())
                .andExpect(jsonPath("$[?(@.id == " + inactiveProductId + ")]").doesNotExist())
                .andExpect(jsonPath("$[?(@.id == " + inactiveVariantProductId + ")]").exists())
                .andExpect(jsonPath("$[?(@.id == " + softDeletedVariantProductId + ")]").exists())
                // Biến thể công khai không bao giờ chứa quantity/status
                .andExpect(jsonPath("$[*].variants[*].quantity").doesNotExist())
                .andExpect(jsonPath("$[*].variants[*].status").doesNotExist())
                .andExpect(jsonPath("$[*].variants[*].inStock").exists());

        // GET /api/v1/products/search (không truyền status) mặc định ACTIVE
        mockMvc.perform(get("/api/v1/products/search").param("keyword", activeSku))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(activeProductId));

        // Sản phẩm INACTIVE không xuất hiện trong search dù khớp SKU
        mockMvc.perform(get("/api/v1/products/search").param("keyword", inactiveProductSku))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));

        // Biến thể INACTIVE không làm sản phẩm P3 khớp khi lọc tồn kho (inStockOnly)
        mockMvc.perform(get("/api/v1/products/search")
                        .param("keyword", inactiveVariantSku)
                        .param("inStockOnly", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));

        // GET /api/v1/products/{id} cho P1: ok, biến thể ACTIVE, không lộ quantity/status
        mockMvc.perform(get("/api/v1/products/{id}", activeProductId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(activeProductId))
                .andExpect(jsonPath("$.variants.length()").value(1))
                .andExpect(jsonPath("$.variants[0].sku").value(activeSku))
                .andExpect(jsonPath("$.variants[0].inStock").value(true))
                .andExpect(jsonPath("$.variants[*].quantity").doesNotExist())
                .andExpect(jsonPath("$.variants[*].status").doesNotExist());

        // GET /api/v1/products/{id} cho P3: biến thể INACTIVE bị loại -> variants rỗng
        mockMvc.perform(get("/api/v1/products/{id}", inactiveVariantProductId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.variants.length()").value(0));

        // GET /api/v1/products/{id} cho P4: biến thể soft-delete bị loại -> variants rỗng
        mockMvc.perform(get("/api/v1/products/{id}", softDeletedVariantProductId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.variants.length()").value(0));

        // GET /api/v1/products/{id} cho P2 (INACTIVE) -> 404
        mockMvc.perform(get("/api/v1/products/{id}", inactiveProductId))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("STAFF và ADMIN vẫn nhận đầy đủ biến thể kèm quantity qua /api/v1/admin/products")
    void adminEndpoints_stillExposeQuantity() throws Exception {
        for (CustomUserDetails principal : List.of(staffPrincipal, adminPrincipal)) {
            mockMvc.perform(get("/api/v1/admin/products").with(user(principal)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.id == " + activeProductId + ")].variants[0].quantity").exists());

            mockMvc.perform(get("/api/v1/admin/products/{id}", activeProductId).with(user(principal)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(activeProductId))
                    .andExpect(jsonPath("$.variants[0].quantity").value(5));
        }
    }
}
