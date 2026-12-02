package org.akira.laptopstore.catalog.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.akira.laptopstore.catalog.dto.request.UpdateProductImageRequest;
import org.akira.laptopstore.catalog.dto.request.UpdateVariantRequest;
import org.akira.laptopstore.catalog.dto.response.ProductImageDto;
import org.akira.laptopstore.catalog.dto.response.ProductResponse;
import org.akira.laptopstore.catalog.dto.response.VariantSnapshot;
import org.akira.laptopstore.catalog.entity.Product;
import org.akira.laptopstore.catalog.mapper.ProductMapper;
import org.akira.laptopstore.catalog.service.ProductService;
import org.akira.laptopstore.catalog.service.ProductVariantService;
import org.akira.laptopstore.exception.BusinessException;
import org.akira.laptopstore.security.CustomAccessDeniedHandler;
import org.akira.laptopstore.security.JwtAuthenticationEntryPoint;
import org.akira.laptopstore.security.SecurityConfig;
import org.akira.laptopstore.security.filter.JwtAuthenticationFilter;
import org.akira.laptopstore.security.jwt.JwtTokenProvider;
import org.akira.laptopstore.security.principal.CustomUserDetails;
import org.akira.laptopstore.security.principal.CustomUserDetailsService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.akira.laptopstore.exception.GlobalExceptionHandler;

@WebMvcTest(AdminProductController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class, CustomAccessDeniedHandler.class, GlobalExceptionHandler.class})
class AdminProductVariantAndImageTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean
    private ProductService productService;

    @MockitoBean
    private ProductVariantService productVariantService;

    @MockitoBean
    private ProductMapper productMapper;

    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private CustomUserDetailsService userDetailsService;

    private CustomUserDetails createPrincipal(Long id, String role) {
        return new CustomUserDetails(
                id,
                "user",
                "user@example.com",
                "secret",
                0,
                "ACTIVE",
                List.of(new SimpleGrantedAuthority(role))
        );
    }

    @Test
    @DisplayName("PUT /api/v1/admin/products/{productId}/variants/{variantId} - Chưa đăng nhập trả 401")
    void updateVariant_unauthenticated_returns401() throws Exception {
        mockMvc.perform(put("/api/v1/admin/products/1/variants/10")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(productVariantService);
    }

    @Test
    @DisplayName("PUT /api/v1/admin/products/{productId}/variants/{variantId} - ROLE_USER bị chặn 403")
    void updateVariant_asUser_returns403() throws Exception {
        CustomUserDetails userPrincipal = createPrincipal(10L, "ROLE_USER");

        mockMvc.perform(put("/api/v1/admin/products/1/variants/10")
                        .with(user(userPrincipal))
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden());

        verifyNoInteractions(productVariantService);
    }

    @Test
    @DisplayName("PUT /api/v1/admin/products/{productId}/variants/{variantId} - STAFF cập nhật biến thể thành công trả 200 OK")
    void updateVariant_asStaff_returns200() throws Exception {
        CustomUserDetails staffPrincipal = createPrincipal(20L, "ROLE_STAFF");

        UpdateVariantRequest request = UpdateVariantRequest.builder()
                .sku("ASUS-ZEN-01")
                .variantName("16GB - 512GB")
                .price(BigDecimal.valueOf(25000000))
                .status("ACTIVE")
                .color("Xám")
                .ram("16GB")
                .storage("512GB")
                .build();

        VariantSnapshot snapshot = VariantSnapshot.builder()
                .id(10L)
                .sku("ASUS-ZEN-01")
                .price(BigDecimal.valueOf(25000000))
                .color("Xám")
                .ram("16GB")
                .storage("512GB")
                .status("ACTIVE")
                .active(true)
                .build();

        when(productVariantService.updateVariant(eq(1L), eq(10L), any(UpdateVariantRequest.class)))
                .thenReturn(snapshot);

        mockMvc.perform(put("/api/v1/admin/products/1/variants/10")
                        .with(user(staffPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.sku").value("ASUS-ZEN-01"))
                .andExpect(jsonPath("$.active").value(true));

        verify(productVariantService).updateVariant(eq(1L), eq(10L), any(UpdateVariantRequest.class));
    }

    @Test
    @DisplayName("PATCH /api/v1/admin/products/{productId}/variants/{variantId}/status - Bật/tắt bán variant trả 200 OK")
    void updateVariantStatus_returns200() throws Exception {
        CustomUserDetails adminPrincipal = createPrincipal(1L, "ROLE_ADMIN");
        doNothing().when(productVariantService).updateVariantActiveStatus(1L, 10L, false);

        mockMvc.perform(patch("/api/v1/admin/products/1/variants/10/status?active=false")
                        .with(user(adminPrincipal)))
                .andExpect(status().isOk());

        verify(productVariantService).updateVariantActiveStatus(1L, 10L, false);
    }

    @Test
    @DisplayName("PUT /api/v1/admin/products/{productId}/images - Cập nhật bộ sưu tập ảnh thành công trả 200 OK")
    void updateProductImages_validPayload_returns200() throws Exception {
        CustomUserDetails staffPrincipal = createPrincipal(20L, "ROLE_STAFF");

        List<UpdateProductImageRequest> requests = List.of(
                UpdateProductImageRequest.builder().imageUrl("/uploads/products/p1-front.jpg").isPrimary(true).build(),
                UpdateProductImageRequest.builder().imageUrl("/uploads/products/p1-side.jpg").isPrimary(false).build()
        );

        List<ProductImageDto> updatedImages = List.of(
                ProductImageDto.builder().id(1L).imageUrl("/uploads/products/p1-front.jpg").isPrimary(true).build(),
                ProductImageDto.builder().id(2L).imageUrl("/uploads/products/p1-side.jpg").isPrimary(false).build()
        );

        when(productService.updateProductImages(eq(1L), anyList())).thenReturn(updatedImages);

        mockMvc.perform(put("/api/v1/admin/products/1/images")
                        .with(user(staffPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requests)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].isPrimary").value(true));

        verify(productService).updateProductImages(eq(1L), anyList());
    }

    @Test
    @DisplayName("PUT /api/v1/admin/products/{productId}/images - Ảnh có imageUrl rỗng trả 400 Bad Request")
    void updateProductImages_blankImageUrl_returns400() throws Exception {
        CustomUserDetails staffPrincipal = createPrincipal(20L, "ROLE_STAFF");

        List<UpdateProductImageRequest> invalidRequests = List.of(
                UpdateProductImageRequest.builder().imageUrl("   ").isPrimary(true).build()
        );

        mockMvc.perform(put("/api/v1/admin/products/1/images")
                        .with(user(staffPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidRequests)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(productService);
    }

    @Test
    @DisplayName("PUT /api/v1/admin/products/{id} - Cho phép payload không chứa id, price, isActive trả 200 OK")
    void updateProduct_withoutIdPriceIsActive_returns200() throws Exception {
        CustomUserDetails staffPrincipal = createPrincipal(20L, "ROLE_STAFF");

        Product updatedProduct = Product.builder().id(1L).name("Updated Laptop").status("ACTIVE").build();
        ProductResponse response = ProductResponse.builder().id(1L).name("Updated Laptop").status("ACTIVE").build();
        when(productService.updateProduct(eq(1L), any())).thenReturn(updatedProduct);
        when(productMapper.toResponse(updatedProduct)).thenReturn(response);

        String jsonPayload = """
                {
                  "name": "Updated Laptop",
                  "description": "Clean payload",
                  "categoryId": 2,
                  "brandId": 3
                }
                """;

        mockMvc.perform(put("/api/v1/admin/products/1")
                        .with(user(staffPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.name").value("Updated Laptop"));

        verify(productService).updateProduct(eq(1L), any());
    }

    @Test
    @DisplayName("PATCH /api/v1/admin/products/{id}/status - Trạng thái không hợp lệ trả 400 INVALID_PRODUCT_STATUS")
    void toggleProductStatus_invalidStatus_returns400() throws Exception {
        CustomUserDetails staffPrincipal = createPrincipal(20L, "ROLE_STAFF");

        doThrow(new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PRODUCT_STATUS",
                "Trạng thái sản phẩm chỉ chấp nhận ACTIVE hoặc INACTIVE"))
                .when(productService).toggleProductStatus(1L, "DELETED");

        mockMvc.perform(patch("/api/v1/admin/products/1/status")
                        .param("status", "DELETED")
                        .with(user(staffPrincipal)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PRODUCT_STATUS"));
    }

    @Test
    @DisplayName("PUT /api/v1/admin/products/{productId}/specification - STAFF cập nhật cấu hình phần cứng trả 200 OK")
    void upsertSpecification_asStaff_returns200() throws Exception {
        CustomUserDetails staffPrincipal = createPrincipal(20L, "ROLE_STAFF");

        var specDto = org.akira.laptopstore.catalog.dto.response.ProductSpecificationDto.builder()
                .cpu("Intel Core Ultra 7 155H")
                .gpu("Intel Arc Graphics")
                .screenSize("14 inch")
                .screenResolution("2880 x 1800 OLED")
                .refreshRate("120Hz")
                .battery("75Wh")
                .weight("1.2 kg")
                .os("Windows 11")
                .build();

        when(productService.upsertProductSpecification(eq(1L), any())).thenReturn(specDto);

        String jsonPayload = """
                {
                  "cpu": "Intel Core Ultra 7 155H",
                  "gpu": "Intel Arc Graphics",
                  "screenSize": "14 inch",
                  "screenResolution": "2880 x 1800 OLED",
                  "refreshRate": "120Hz",
                  "battery": "75Wh",
                  "weight": "1.2 kg",
                  "os": "Windows 11"
                }
                """;

        mockMvc.perform(put("/api/v1/admin/products/1/specification")
                        .with(user(staffPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cpu").value("Intel Core Ultra 7 155H"))
                .andExpect(jsonPath("$.refreshRate").value("120Hz"));

        verify(productService).upsertProductSpecification(eq(1L), any());
    }

    @Test
    @DisplayName("PUT /api/v1/admin/products/{productId}/specification - ROLE_USER bị chặn 403 Forbidden")
    void upsertSpecification_asUser_returns403() throws Exception {
        CustomUserDetails userPrincipal = createPrincipal(10L, "ROLE_USER");

        mockMvc.perform(put("/api/v1/admin/products/1/specification")
                        .with(user(userPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cpu\":\"M3\"}"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(productService);
    }

    @Test
    @DisplayName("POST /api/v1/admin/products/{productId}/variants - Không truyền SKU trả 201 Created với SKU tự sinh")
    void createVariant_withoutSku_returns201() throws Exception {
        CustomUserDetails staffPrincipal = createPrincipal(20L, "ROLE_STAFF");

        VariantSnapshot created = VariantSnapshot.builder()
                .id(77L)
                .sku("ASU-ZEN14-16G-512G-A1B2")
                .price(BigDecimal.valueOf(45_000_000))
                .ram("16GB")
                .storage("512GB SSD")
                .color("Bạc")
                .status("ACTIVE")
                .active(true)
                .build();

        when(productVariantService.createVariant(eq(1L), any())).thenReturn(created);

        String jsonPayload = """
                {
                  "productId": 1,
                  "variantName": "16GB - 512GB SSD",
                  "price": 45000000,
                  "ram": "16GB",
                  "storage": "512GB SSD",
                  "color": "Bạc",
                  "status": "ACTIVE"
                }
                """;

        mockMvc.perform(post("/api/v1/admin/products/1/variants")
                        .with(user(staffPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sku").value("ASU-ZEN14-16G-512G-A1B2"));

        verify(productVariantService).createVariant(eq(1L), any());
    }
}
