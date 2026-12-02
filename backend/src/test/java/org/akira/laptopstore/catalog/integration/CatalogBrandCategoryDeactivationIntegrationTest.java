package org.akira.laptopstore.catalog.integration;

import org.akira.laptopstore.catalog.repository.ProductRepository;
import org.akira.laptopstore.security.principal.CustomUserDetails;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@EnabledIfSystemProperty(named = "cart.test.jdbc-url", matches = ".+")
@SpringBootTest(properties = "app.ai.enabled=false")
@AutoConfigureMockMvc
class CatalogBrandCategoryDeactivationIntegrationTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", () -> System.getProperty("cart.test.jdbc-url"));
        properties.add("spring.datasource.username", () -> System.getProperty("cart.test.username", "postgres"));
        properties.add("spring.datasource.password", () -> System.getProperty("cart.test.password", "postgres"));
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private JdbcTemplate jdbc;

    private CustomUserDetails adminPrincipal;
    private Long brandId;
    private Long categoryId;
    private Long productId;
    private Long variantId;
    private String sku;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        sku = "SKU-GD-" + suffix;
        adminPrincipal = new CustomUserDetails(
                9001L,
                "admin-it",
                "admin-it@laptopstore.com",
                "secret",
                0,
                "ACTIVE",
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
        );

        brandId = jdbc.queryForObject(
                "insert into brands (name, active) values (?, true) returning id",
                Long.class, "Brand-Gd-" + suffix);
        categoryId = jdbc.queryForObject(
                "insert into categories (name, active) values (?, true) returning id",
                Long.class, "Cat-Gd-" + suffix);
        productId = jdbc.queryForObject(
                "insert into products (brand_id, category_id, name, status, active) values (?, ?, ?, 'ACTIVE', true) returning id",
                Long.class, brandId, categoryId, "Guard Laptop " + suffix);
        variantId = jdbc.queryForObject(
                "insert into product_variants (product_id, sku, ram, storage, color, price, quantity, status, active) " +
                        "values (?, ?, '16GB', '512GB', 'Silver', 20000000.00, 5, 'ACTIVE', true) returning id",
                Long.class, productId, sku);
    }

    @AfterEach
    void tearDown() {
        if (variantId != null) {
            jdbc.update("delete from product_variants where id = ?", variantId);
        }
        if (productId != null) {
            jdbc.update("delete from products where id = ?", productId);
        }
        if (brandId != null) {
            jdbc.update("delete from brands where id = ?", brandId);
        }
        if (categoryId != null) {
            jdbc.update("delete from categories where id = ?", categoryId);
        }
    }

    @Test
    @DisplayName("Step 2 Guard: Brand/Category with active products return 409; once product is soft-deleted, deactivation and deletion succeed")
    void brandAndCategoryGuard_blocksWhileActiveProductsExist_andAllowsAfterProductSoftDelete() throws Exception {
        // (a) Brand & Category with active product -> 409 CONFLICT
        mockMvc.perform(patch("/api/v1/admin/brands/{id}/status", brandId)
                        .param("active", "false")
                        .with(user(adminPrincipal)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BRAND_HAS_ACTIVE_PRODUCTS"));

        mockMvc.perform(delete("/api/v1/admin/brands/{id}", brandId)
                        .with(user(adminPrincipal)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BRAND_HAS_ACTIVE_PRODUCTS"));

        mockMvc.perform(patch("/api/v1/admin/categories/{id}/status", categoryId)
                        .param("active", "false")
                        .with(user(adminPrincipal)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CATEGORY_HAS_ACTIVE_PRODUCTS"));

        mockMvc.perform(delete("/api/v1/admin/categories/{id}", categoryId)
                        .with(user(adminPrincipal)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CATEGORY_HAS_ACTIVE_PRODUCTS"));

        // Public product endpoints remain 200 OK
        mockMvc.perform(get("/api/v1/products"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/products/search").param("keyword", sku))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1));
        mockMvc.perform(get("/api/v1/products/{id}", productId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(productId));

        // (b) Soft-delete product (no active products remain) -> deactivation and deletion succeed
        productRepository.deleteById(productId);

        mockMvc.perform(patch("/api/v1/admin/brands/{id}/status", brandId)
                        .param("active", "false")
                        .with(user(adminPrincipal)))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/admin/brands/{id}/status", brandId)
                        .param("active", "true")
                        .with(user(adminPrincipal)))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/v1/admin/brands/{id}", brandId)
                        .with(user(adminPrincipal)))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/admin/categories/{id}/status", categoryId)
                        .param("active", "false")
                        .with(user(adminPrincipal)))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/admin/categories/{id}/status", categoryId)
                        .param("active", "true")
                        .with(user(adminPrincipal)))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/v1/admin/categories/{id}", categoryId)
                        .with(user(adminPrincipal)))
                .andExpect(status().isOk());
    }
}
