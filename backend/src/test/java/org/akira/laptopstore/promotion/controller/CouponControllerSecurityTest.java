package org.akira.laptopstore.promotion.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.akira.laptopstore.promotion.dto.request.CreateCouponRequest;
import org.akira.laptopstore.promotion.dto.response.AvailableCouponResponse;
import org.akira.laptopstore.promotion.dto.response.CouponEvaluation;
import org.akira.laptopstore.promotion.dto.response.CouponResponse;
import org.akira.laptopstore.promotion.dto.response.LoyaltyOverviewResponse;
import org.akira.laptopstore.promotion.dto.response.LoyaltyRedeemResponse;
import org.akira.laptopstore.promotion.enums.DiscountType;
import org.akira.laptopstore.promotion.service.CouponService;
import org.akira.laptopstore.promotion.service.CouponUsageService;
import org.akira.laptopstore.promotion.service.LoyaltyService;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.anyOf;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({AdminCouponController.class, CouponUsageController.class, MeCouponController.class,
        MeLoyaltyController.class, PublicCouponController.class})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class, CustomAccessDeniedHandler.class})
class CouponControllerSecurityTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean private CouponService couponService;
    @MockitoBean private CouponUsageService couponUsageService;
    @MockitoBean private LoyaltyService loyaltyService;
    @MockitoBean private JwtTokenProvider jwtTokenProvider;
    @MockitoBean private CustomUserDetailsService userDetailsService;

    @Test
    void featuredCouponsAllowAnonymousVisitors() throws Exception {
        when(couponService.getFeaturedCoupons())
                .thenReturn(List.of(AvailableCouponResponse.builder().id(1L).code("HOT10").build()));

        mockMvc.perform(get("/api/v1/coupons/featured"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("HOT10"));
    }

    @Test
    @DisplayName("TDD RED: POST /api/v1/admin/coupons với ROLE_USER bị chặn 403 Forbidden")
    void createCoupon_whenUserRole_shouldReturn403() throws Exception {
        CustomUserDetails principal = principal(42L, "ROLE_USER");
        CreateCouponRequest request = sampleCreateRequest();
        request.setFeatured(true);

        mockMvc.perform(post("/api/v1/admin/coupons")
                        .with(user(principal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(couponService);
    }

    @Test
    @DisplayName("TDD RED: POST /api/v1/admin/coupons với ROLE_ADMIN thành công 201 Created")
    void createCoupon_whenAdminRole_shouldReturn201() throws Exception {
        CustomUserDetails principal = principal(1L, "ROLE_ADMIN");
        CreateCouponRequest request = sampleCreateRequest();
        CouponResponse response = CouponResponse.builder()
                .id(1L)
                .code("DISCOUNT10")
                .discountType(DiscountType.PERCENT)
                .discountValue(new BigDecimal("10"))
                .active(true)
                .build();

        when(couponService.createCoupon(any())).thenReturn(response);

        mockMvc.perform(post("/api/v1/admin/coupons")
                        .with(user(principal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());

        verify(couponService).createCoupon(any());
    }

    @Test
    @DisplayName("TDD RED: DELETE /api/v1/admin/coupons/{id} với ROLE_USER bị chặn 403 Forbidden")
    void deleteCoupon_whenUserRole_shouldReturn403() throws Exception {
        CustomUserDetails principal = principal(42L, "ROLE_USER");

        mockMvc.perform(delete("/api/v1/admin/coupons/1")
                        .with(user(principal)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(couponService);
    }

    @Test
    @DisplayName("TDD RED: DELETE /api/v1/admin/coupons/{id} với ROLE_ADMIN thành công 204 No Content")
    void deleteCoupon_whenAdminRole_shouldReturn204() throws Exception {
        CustomUserDetails principal = principal(1L, "ROLE_ADMIN");

        mockMvc.perform(delete("/api/v1/admin/coupons/1")
                        .with(user(principal)))
                .andExpect(status().isNoContent());

        verify(couponService).deleteCoupon(1L);
    }

    @Test
    @DisplayName("PATCH /api/v1/admin/coupons/{id}/active với ROLE_ADMIN trả 200")
    void setActive_whenAdminRole_shouldReturn200() throws Exception {
        CustomUserDetails principal = principal(1L, "ROLE_ADMIN");
        when(couponService.setActive(1L, false)).thenReturn(
                CouponResponse.builder().id(1L).code("DISCOUNT10").active(false).build());

        mockMvc.perform(patch("/api/v1/admin/coupons/1/active")
                        .with(user(principal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk());

        verify(couponService).setActive(1L, false);
    }

    @Test
    @DisplayName("POST /api/v1/admin/coupons thiếu discountType bị chặn 400 bởi @Valid")
    void createCoupon_whenInvalidBody_shouldReturn400() throws Exception {
        CustomUserDetails principal = principal(1L, "ROLE_ADMIN");
        CreateCouponRequest request = sampleCreateRequest();
        request.setDiscountType(null);

        mockMvc.perform(post("/api/v1/admin/coupons")
                        .with(user(principal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(couponService);
    }

    @Test
    @DisplayName("GET /api/v1/admin/coupon-usages với ROLE_USER bị chặn 403")
    void getUsages_whenUserRole_shouldReturn403() throws Exception {
        CustomUserDetails principal = principal(42L, "ROLE_USER");

        mockMvc.perform(get("/api/v1/admin/coupon-usages")
                        .with(user(principal)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(couponUsageService);
    }

    @Test
    @DisplayName("GET /api/v1/admin/coupon-usages, /{id}, /coupon/{couponId} với ROLE_ADMIN trả 200")
    void getUsagesEndpoints_whenAdminRole_shouldReturn200() throws Exception {
        CustomUserDetails principal = principal(1L, "ROLE_ADMIN");
        when(couponUsageService.getAll()).thenReturn(List.of());
        when(couponUsageService.getByCouponId(9L)).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/admin/coupon-usages").with(user(principal)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/admin/coupon-usages/1").with(user(principal)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/admin/coupon-usages/coupon/9").with(user(principal)))
                .andExpect(status().isOk());

        verify(couponUsageService).getAll();
        verify(couponUsageService).getById(1L);
        verify(couponUsageService).getByCouponId(9L);
    }

    @Test
    @DisplayName("PUT /api/v1/admin/coupon-usages/{id}/release đã bị gỡ (404 hoặc 405)")
    void releaseUsageEndpoint_isRemoved() throws Exception {
        CustomUserDetails principal = principal(1L, "ROLE_ADMIN");

        mockMvc.perform(put("/api/v1/admin/coupon-usages/1/release")
                        .with(user(principal)))
                .andExpect(status().is(anyOf(is(404), is(405))));

        verifyNoInteractions(couponUsageService);
    }

    @Test
    @DisplayName("POST /api/v1/me/coupons/preview với ROLE_USER trả 200 và dùng userId từ principal")
    void preview_whenUserRole_shouldReturn200() throws Exception {
        CustomUserDetails principal = principal(42L, "ROLE_USER");
        when(couponService.evaluateForCheckout("DISCOUNT10", 42L, new BigDecimal("1000000")))
                .thenReturn(new CouponEvaluation(1L, "DISCOUNT10", new BigDecimal("100000.00")));

        mockMvc.perform(post("/api/v1/me/coupons/preview")
                        .with(user(principal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"DISCOUNT10\",\"subtotal\":1000000}"))
                .andExpect(status().isOk());

        verify(couponService).evaluateForCheckout("DISCOUNT10", 42L, new BigDecimal("1000000"));
    }

    @Test
    @DisplayName("POST /api/v1/me/coupons/preview khi chưa đăng nhập trả 401")
    void preview_whenAnonymous_shouldReturn401() throws Exception {
        mockMvc.perform(post("/api/v1/me/coupons/preview")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"DISCOUNT10\",\"subtotal\":1000000}"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(couponService);
    }

    @Test
    @DisplayName("GET /api/v1/me/coupons/available với ROLE_USER trả 200")
    void getAvailableCoupons_whenUserRole_shouldReturn200() throws Exception {
        CustomUserDetails principal = principal(42L, "ROLE_USER");
        when(couponService.getAvailableCouponsForUser(42L))
                .thenReturn(List.of(AvailableCouponResponse.builder().id(1L).code("SALE10").build()));

        mockMvc.perform(get("/api/v1/me/coupons/available")
                        .with(user(principal)))
                .andExpect(status().isOk());

        verify(couponService).getAvailableCouponsForUser(42L);
    }

    @Test
    @DisplayName("GET /api/v1/me/loyalty với ROLE_USER trả 200")
    void getLoyaltyOverview_whenUserRole_shouldReturn200() throws Exception {
        CustomUserDetails principal = principal(42L, "ROLE_USER");
        when(loyaltyService.getMyLoyaltyOverview(42L))
                .thenReturn(LoyaltyOverviewResponse.builder().pointsBalance(120).build());

        mockMvc.perform(get("/api/v1/me/loyalty")
                        .with(user(principal)))
                .andExpect(status().isOk());

        verify(loyaltyService).getMyLoyaltyOverview(42L);
    }

    @Test
    @DisplayName("POST /api/v1/me/loyalty/redeem với ROLE_USER trả 200")
    void redeemLoyaltyCoupon_whenUserRole_shouldReturn200() throws Exception {
        CustomUserDetails principal = principal(42L, "ROLE_USER");
        when(loyaltyService.redeemPointsForCoupon(any(), any()))
                .thenReturn(LoyaltyRedeemResponse.builder().pointsBalance(20).build());

        mockMvc.perform(post("/api/v1/me/loyalty/redeem")
                        .with(user(principal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tierCode\":\"COUPON_120K\"}"))
                .andExpect(status().isOk());

        verify(loyaltyService).redeemPointsForCoupon(any(), any());
    }

    private CreateCouponRequest sampleCreateRequest() {
        CreateCouponRequest request = new CreateCouponRequest();
        request.setCode("DISCOUNT10");
        request.setDiscountType(DiscountType.PERCENT);
        request.setDiscountValue(new BigDecimal("10"));
        return request;
    }

    private CustomUserDetails principal(Long id, String role) {
        return new CustomUserDetails(id, "user" + id, "user" + id + "@example.com", "unused", 0,
                "ACTIVE", List.of(new SimpleGrantedAuthority(role)));
    }
}
