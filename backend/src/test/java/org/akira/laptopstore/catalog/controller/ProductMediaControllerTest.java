package org.akira.laptopstore.catalog.controller;

import org.akira.laptopstore.catalog.dto.response.UploadedProductMediaResponse;
import org.akira.laptopstore.catalog.service.ProductMediaService;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ProductMediaController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class, CustomAccessDeniedHandler.class, GlobalExceptionHandler.class})
class ProductMediaControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProductMediaService productMediaService;

    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    private CustomUserDetails createPrincipal(Long id, String role) {
        return new CustomUserDetails(
                id,
                "user" + id,
                "user" + id + "@laptopstore.vn",
                "encoded",
                0,
                "ACTIVE",
                List.of(new SimpleGrantedAuthority(role))
        );
    }

    @Test
    @DisplayName("POST /api/v1/admin/products/images/upload - ADMIN upload ảnh thành công trả 201 Created")
    void uploadImages_asAdmin_returns201() throws Exception {
        MockMultipartFile file = new MockMultipartFile("files", "laptop.png", "image/png", new byte[]{1, 2, 3});
        when(productMediaService.uploadImages(anyList())).thenReturn(List.of(
                new UploadedProductMediaResponse(9L, "/api/v1/products/media/9", "laptop.png", "image/png", 3L)
        ));

        mockMvc.perform(multipart("/api/v1/admin/products/images/upload")
                        .file(file)
                        .with(user(createPrincipal(1L, "ROLE_ADMIN"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$[0].id").value(9))
                .andExpect(jsonPath("$[0].url").value("/api/v1/products/media/9"));
    }

    @Test
    @DisplayName("POST /api/v1/admin/products/images/upload - ROLE_STAFF bị chặn 403 Forbidden")
    void uploadImages_asStaff_returns403() throws Exception {
        MockMultipartFile file = new MockMultipartFile("files", "laptop.png", "image/png", new byte[]{1, 2, 3});

        mockMvc.perform(multipart("/api/v1/admin/products/images/upload")
                        .file(file)
                        .with(user(createPrincipal(20L, "ROLE_STAFF"))))
                .andExpect(status().isForbidden());

        verifyNoInteractions(productMediaService);
    }

    @Test
    @DisplayName("POST /api/v1/admin/products/images/upload - ROLE_USER bị chặn 403 Forbidden")
    void uploadImages_asUser_returns403() throws Exception {
        MockMultipartFile file = new MockMultipartFile("files", "laptop.png", "image/png", new byte[]{1, 2, 3});

        mockMvc.perform(multipart("/api/v1/admin/products/images/upload")
                        .file(file)
                        .with(user(createPrincipal(10L, "ROLE_USER"))))
                .andExpect(status().isForbidden());

        verifyNoInteractions(productMediaService);
    }

    @Test
    @DisplayName("GET /api/v1/products/media/{mediaId} - Cho phép truy cập công khai không cần JWT")
    void getMedia_public_returnsBytes() throws Exception {
        byte[] content = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47};
        when(productMediaService.getMedia(9L)).thenReturn(new ProductMediaService.MediaBinary("image/png", content));

        mockMvc.perform(get("/api/v1/products/media/9"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(content().bytes(content));
    }
}
