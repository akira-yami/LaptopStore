package org.akira.laptopstore.catalog.controller;

import org.akira.laptopstore.catalog.dto.response.DiscoverySuggestionResponse;
import org.akira.laptopstore.catalog.dto.response.DiscoverySuggestionResponse.Mode;
import org.akira.laptopstore.catalog.dto.response.SuggestionProductResponse;
import org.akira.laptopstore.catalog.service.DiscoveryService;
import org.akira.laptopstore.security.CustomAccessDeniedHandler;
import org.akira.laptopstore.security.JwtAuthenticationEntryPoint;
import org.akira.laptopstore.security.SecurityConfig;
import org.akira.laptopstore.security.filter.JwtAuthenticationFilter;
import org.akira.laptopstore.security.jwt.JwtTokenProvider;
import org.akira.laptopstore.security.principal.CustomUserDetailsService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DiscoveryController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class, CustomAccessDeniedHandler.class})
class DiscoveryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DiscoveryService discoveryService;

    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private CustomUserDetailsService userDetailsService;

    @Test
    @DisplayName("GET /api/v1/discovery/suggestions công khai trả về 200 OK với gợi ý sản phẩm")
    void suggestions_publicEndpoint_returnsOk() throws Exception {
        DiscoverySuggestionResponse response = new DiscoverySuggestionResponse(
                Mode.SEARCH,
                List.of("ThinkPad T14"),
                List.of(new SuggestionProductResponse(
                        1L, 10L, "ThinkPad T14", new BigDecimal("22500000"), "/uploads/products/1.jpg", true
                ))
        );
        when(discoveryService.suggest("thinkpad")).thenReturn(response);

        mockMvc.perform(get("/api/v1/discovery/suggestions").param("q", "thinkpad"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("SEARCH"))
                .andExpect(jsonPath("$.products[0].name").value("ThinkPad T14"))
                .andExpect(jsonPath("$.products[0].variantId").value(10));
    }

    @Test
    @DisplayName("GET /api/v1/discovery/suggestions từ chối từ khóa vượt 120 ký tự với 400 Bad Request")
    void suggestions_tooLongQuery_returnsBadRequest() throws Exception {
        mockMvc.perform(get("/api/v1/discovery/suggestions").param("q", "a".repeat(121)))
                .andExpect(status().isBadRequest());
    }
}
