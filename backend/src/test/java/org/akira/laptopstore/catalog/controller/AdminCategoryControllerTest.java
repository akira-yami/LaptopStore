package org.akira.laptopstore.catalog.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.akira.laptopstore.catalog.dto.request.CreateCategoryRequest;
import org.akira.laptopstore.catalog.dto.request.UpdateCategoryRequest;
import org.akira.laptopstore.catalog.dto.response.CategoryResponse;
import org.akira.laptopstore.catalog.service.CategoryService;
import org.akira.laptopstore.exception.GlobalExceptionHandler;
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
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminCategoryController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class, CustomAccessDeniedHandler.class, GlobalExceptionHandler.class})
class AdminCategoryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean
    private CategoryService categoryService;

    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private CustomUserDetailsService userDetailsService;

    private CustomUserDetails createPrincipal(Long id, String role) {
        return new CustomUserDetails(
                id,
                "user" + id,
                "user" + id + "@example.com",
                "secret",
                0,
                "ACTIVE",
                List.of(new SimpleGrantedAuthority(role))
        );
    }

    @Test
    @DisplayName("GET /api/v1/admin/categories - Chưa đăng nhập trả 401, ROLE_USER trả 403, STAFF và ADMIN trả 200")
    void getAllCategories_roleMatrix() throws Exception {
        when(categoryService.findAllCategoriesForAdmin()).thenReturn(List.of(
                CategoryResponse.builder().id(1L).name("Gaming").active(true).build(),
                CategoryResponse.builder().id(2L).name("Workstation").active(false).build()
        ));

        mockMvc.perform(get("/api/v1/admin/categories"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/admin/categories").with(user(createPrincipal(10L, "ROLE_USER"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/admin/categories").with(user(createPrincipal(20L, "ROLE_STAFF"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        mockMvc.perform(get("/api/v1/admin/categories").with(user(createPrincipal(1L, "ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        verify(categoryService, times(2)).findAllCategoriesForAdmin();
    }

    @Test
    @DisplayName("POST/PUT/PATCH/DELETE /api/v1/admin/categories - STAFF bị chặn 403 Forbidden")
    void writeCategoryEndpoints_asStaff_return403() throws Exception {
        CustomUserDetails staff = createPrincipal(20L, "ROLE_STAFF");

        mockMvc.perform(post("/api/v1/admin/categories")
                        .with(user(staff))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ultrabook\",\"description\":\"Mỏng nhẹ\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/admin/categories/1")
                        .with(user(staff))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ultrabook Pro\",\"description\":\"Mỏng nhẹ\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/admin/categories/1/status?active=false")
                        .with(user(staff)))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/admin/categories/1")
                        .with(user(staff)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(categoryService);
    }

    @Test
    @DisplayName("POST/PUT/PATCH/DELETE /api/v1/admin/categories - ADMIN thực hiện thành công")
    void writeCategoryEndpoints_asAdmin_succeed() throws Exception {
        CustomUserDetails admin = createPrincipal(1L, "ROLE_ADMIN");
        CategoryResponse response = CategoryResponse.builder().id(1L).name("Ultrabook").active(true).build();

        when(categoryService.createCategory(any(CreateCategoryRequest.class))).thenReturn(response);
        when(categoryService.updateCategory(eq(1L), any(UpdateCategoryRequest.class))).thenReturn(response);
        doNothing().when(categoryService).updateCategoryStatus(1L, true);
        doNothing().when(categoryService).deleteCategory(1L);

        mockMvc.perform(post("/api/v1/admin/categories")
                        .with(user(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ultrabook\",\"description\":\"Mỏng nhẹ\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Ultrabook"));

        mockMvc.perform(put("/api/v1/admin/categories/1")
                        .with(user(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ultrabook\",\"description\":\"Mỏng nhẹ\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/admin/categories/1/status?active=true")
                        .with(user(admin)))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/v1/admin/categories/1")
                        .with(user(admin)))
                .andExpect(status().isOk());
    }
}
