package org.akira.laptopstore.order.controller;

import org.akira.laptopstore.order.dto.request.CheckoutPreviewRequest;
import org.akira.laptopstore.order.dto.request.CreateOrderRequest;
import org.akira.laptopstore.order.dto.response.CheckoutPreviewResponse;
import org.akira.laptopstore.order.dto.response.OrderDashboardAnalyticsResponse;
import org.akira.laptopstore.order.dto.response.OrderDashboardSummaryResponse;
import org.akira.laptopstore.order.dto.response.OrderResponse;
import org.akira.laptopstore.order.dto.response.OrderSummaryResponse;
import org.akira.laptopstore.order.dto.response.RevenuePointResponse;
import org.akira.laptopstore.order.dto.response.TopSellingProductResponse;
import org.akira.laptopstore.order.entity.enums.OrderStatus;
import org.akira.laptopstore.order.service.OrderService;
import org.akira.laptopstore.security.CustomAccessDeniedHandler;
import org.akira.laptopstore.security.JwtAuthenticationEntryPoint;
import org.akira.laptopstore.security.SecurityConfig;
import org.akira.laptopstore.security.filter.JwtAuthenticationFilter;
import org.akira.laptopstore.security.jwt.JwtTokenProvider;
import org.akira.laptopstore.security.principal.CustomUserDetails;
import org.akira.laptopstore.security.principal.CustomUserDetailsService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OrderController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class, CustomAccessDeniedHandler.class})
class OrderControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private OrderService orderService;
    @MockitoBean private JwtTokenProvider jwtTokenProvider;
    @MockitoBean private CustomUserDetailsService userDetailsService;

    @Test
    void staffDetailEndpointRejectsRegularUser() throws Exception {
        mockMvc.perform(get("/api/v1/staff/orders/10").with(user(principal(42L, "ROLE_USER"))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(orderService);
    }

    @Test
    void staffCanReadOrderDetail() throws Exception {
        mockMvc.perform(get("/api/v1/staff/orders/10").with(user(principal(99L, "ROLE_STAFF"))))
                .andExpect(status().isOk());
        verify(orderService).getStaffOrder(10L);
    }

    @Test
    void userCanReadOnlyTheirOrderEndpoints() throws Exception {
        CustomUserDetails principal = principal(42L, "ROLE_USER");
        OrderSummaryResponse summary = new OrderSummaryResponse(10L, "ORD-10", OrderStatus.CONFIRMED,
                2, new BigDecimal("25000000"), "Nguyen Van A", Instant.parse("2026-10-01T10:00:00Z"), null, true);
        OrderResponse detail = new OrderResponse(10L, 42L, "ORD-10", OrderStatus.CONFIRMED,
                new BigDecimal("25000000"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("25000000"),
                "Nguyen Van A", "0900000000", "Ho Chi Minh City", null,
                List.of(), List.of(), Instant.parse("2026-10-01T10:00:00Z"), Instant.parse("2026-10-01T10:00:00Z"));
        detail.setRefundHold(true);
        when(orderService.getOwnOrders(eq(42L), any())).thenReturn(new PageImpl<>(List.of(summary)));
        when(orderService.getOwnOrder(42L, 10L)).thenReturn(detail);

        mockMvc.perform(get("/api/v1/me/orders").with(user(principal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].orderCode").value("ORD-10"))
                .andExpect(jsonPath("$.content[0].refundHold").value(true));
        mockMvc.perform(get("/api/v1/me/orders/10").with(user(principal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(42L))
                .andExpect(jsonPath("$.refundHold").value(true));

        verify(orderService).getOwnOrders(eq(42L), any());
        verify(orderService).getOwnOrder(42L, 10L);
    }

    @Test
    void userCanPreviewAndCreateOrderFromCheckout() throws Exception {
        CustomUserDetails principal = principal(42L, "ROLE_USER");
        CheckoutPreviewResponse preview = CheckoutPreviewResponse.builder()
                .addressId(15L)
                .recipientName("Nguyen Van A")
                .recipientPhone("0900000000")
                .shippingAddress("123 Nguyen Trai, Q5, TP.HCM")
                .paymentMethod("COD")
                .couponCode("STUDENT10")
                .subtotal(new BigDecimal("25000000"))
                .discountAmount(new BigDecimal("500000"))
                .shippingFee(BigDecimal.ZERO)
                .totalAmount(new BigDecimal("24500000"))
                .totalItems(1)
                .items(List.of())
                .build();
        OrderResponse created = new OrderResponse(125L, 42L, "ORD-125", OrderStatus.WAITING_CONFIRMATION,
                new BigDecimal("25000000"), new BigDecimal("500000"), BigDecimal.ZERO, new BigDecimal("24500000"),
                "Nguyen Van A", "0900000000", "123 Nguyen Trai, Q5, TP.HCM", "STUDENT10",
                List.of(), List.of(), Instant.parse("2026-10-14T10:00:00Z"), Instant.parse("2026-10-14T10:00:00Z"));

        when(orderService.previewCheckout(eq(42L), any(CheckoutPreviewRequest.class))).thenReturn(preview);
        when(orderService.createOrder(eq(42L), any(CreateOrderRequest.class))).thenReturn(created);

        mockMvc.perform(post("/api/v1/me/orders/preview")
                        .with(user(principal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":15,\"paymentMethod\":\"COD\",\"couponCode\":\"STUDENT10\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subtotal").value(25000000))
                .andExpect(jsonPath("$.discountAmount").value(500000))
                .andExpect(jsonPath("$.totalAmount").value(24500000));

        mockMvc.perform(post("/api/v1/me/orders")
                        .with(user(principal))
                        .header("Idempotency-Key", "checkout-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":15,\"paymentMethod\":\"COD\",\"couponCode\":\"STUDENT10\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(125L))
                .andExpect(jsonPath("$.orderCode").value("ORD-125"))
                .andExpect(jsonPath("$.discountAmount").value(500000))
                .andExpect(jsonPath("$.totalAmount").value(24500000))
                .andExpect(jsonPath("$.couponCodeSnapshot").value("STUDENT10"));

        verify(orderService).previewCheckout(eq(42L), any(CheckoutPreviewRequest.class));
        verify(orderService).createOrder(eq(42L), any(CreateOrderRequest.class));
    }

    @Test
    void staffListRequiresStaffOrAdmin() throws Exception {
        when(orderService.getAllOrders(any())).thenReturn(new PageImpl<>(List.of()));

        mockMvc.perform(get("/api/v1/staff/orders").with(user(principal(42L, "ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/staff/orders").with(user(principal(84L, "ROLE_STAFF"))))
                .andExpect(status().isOk());

        verify(orderService).getAllOrders(any());
    }

    @Test
    void onlyStaffAndAdminCanApproveCancellation() throws Exception {
        mockMvc.perform(put("/api/v1/staff/orders/10/status").with(user(principal(42L, "ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CANCELLED\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(orderService);

        for (String role : List.of("ROLE_STAFF", "ROLE_ADMIN")) {
            mockMvc.perform(put("/api/v1/staff/orders/10/status").with(user(principal(99L, role)))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CANCELLED\"}"))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void orderListEndpointsForwardServerSideFilterParams() throws Exception {
        when(orderService.getAllOrders(eq(OrderStatus.DELIVERED), eq("ORD-88"), any()))
                .thenReturn(new PageImpl<>(List.of()));
        when(orderService.getOwnOrders(eq(42L), eq(List.of(OrderStatus.PENDING_PAYMENT, OrderStatus.WAITING_CONFIRMATION)), any()))
                .thenReturn(new PageImpl<>(List.of()));

        mockMvc.perform(get("/api/v1/staff/orders")
                        .param("status", "DELIVERED")
                        .param("keyword", "ORD-88")
                        .with(user(principal(84L, "ROLE_STAFF"))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/me/orders")
                        .param("status", "PENDING_PAYMENT", "WAITING_CONFIRMATION")
                        .with(user(principal(42L, "ROLE_USER"))))
                .andExpect(status().isOk());

        verify(orderService).getAllOrders(eq(OrderStatus.DELIVERED), eq("ORD-88"), any());
        verify(orderService).getOwnOrders(eq(42L), eq(List.of(OrderStatus.PENDING_PAYMENT, OrderStatus.WAITING_CONFIRMATION)), any());
    }

    @Test
    void myOrderEndpointsRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/me/orders"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(orderService);
    }

    @Test
    void staffSummaryEndpointMasksRevenueForStaffAndReturnsRevenueForAdmin() throws Exception {
        OrderDashboardSummaryResponse summary = OrderDashboardSummaryResponse.builder()
                .totalOrders(18)
                .pendingCount(5)
                .inProgressCount(7)
                .deliveredCount(5)
                .deliveredRevenue(new BigDecimal("125000000"))
                .build();
        when(orderService.getDashboardSummary()).thenReturn(summary);

        mockMvc.perform(get("/api/v1/staff/orders/summary").with(user(principal(42L, "ROLE_USER"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/staff/orders/summary").with(user(principal(99L, "ROLE_STAFF"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalOrders").value(18))
                .andExpect(jsonPath("$.pendingCount").value(5))
                .andExpect(jsonPath("$.inProgressCount").value(7))
                .andExpect(jsonPath("$.deliveredCount").value(5))
                .andExpect(jsonPath("$.deliveredRevenue").value(nullValue()));

        mockMvc.perform(get("/api/v1/staff/orders/summary").with(user(principal(1L, "ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalOrders").value(18))
                .andExpect(jsonPath("$.deliveredRevenue").value(125000000));
    }

    @Test
    void staffAnalyticsEndpointEnforcesAuthAndRoleVisibility() throws Exception {
        OrderDashboardAnalyticsResponse staffAnalytics = OrderDashboardAnalyticsResponse.builder()
                .revenueSeries(null)
                .topSellingProducts(List.of(
                        TopSellingProductResponse.builder()
                                .productId(101L)
                                .productName("ThinkPad X1 Carbon")
                                .totalQuantitySold(12L)
                                .totalRevenue(null)
                                .build()
                ))
                .build();
        OrderDashboardAnalyticsResponse adminAnalytics = OrderDashboardAnalyticsResponse.builder()
                .revenueSeries(List.of(
                        RevenuePointResponse.builder()
                                .date("2026-12-01")
                                .revenue(new BigDecimal("35000000"))
                                .orderCount(2L)
                                .build()
                ))
                .topSellingProducts(List.of(
                        TopSellingProductResponse.builder()
                                .productId(101L)
                                .productName("ThinkPad X1 Carbon")
                                .totalQuantitySold(12L)
                                .totalRevenue(new BigDecimal("420000000"))
                                .build()
                ))
                .build();

        when(orderService.getDashboardAnalytics(14, 5, false)).thenReturn(staffAnalytics);
        when(orderService.getDashboardAnalytics(14, 5, true)).thenReturn(adminAnalytics);

        mockMvc.perform(get("/api/v1/staff/orders/analytics"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/staff/orders/analytics").with(user(principal(42L, "ROLE_USER"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/staff/orders/analytics")
                        .param("days", "14")
                        .param("topLimit", "5")
                        .with(user(principal(99L, "ROLE_STAFF"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revenueSeries").value(nullValue()))
                .andExpect(jsonPath("$.topSellingProducts[0].productName").value("ThinkPad X1 Carbon"))
                .andExpect(jsonPath("$.topSellingProducts[0].totalQuantitySold").value(12))
                .andExpect(jsonPath("$.topSellingProducts[0].totalRevenue").value(nullValue()));

        mockMvc.perform(get("/api/v1/staff/orders/analytics")
                        .param("days", "14")
                        .param("topLimit", "5")
                        .with(user(principal(1L, "ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revenueSeries[0].date").value("2026-12-01"))
                .andExpect(jsonPath("$.revenueSeries[0].revenue").value(35000000))
                .andExpect(jsonPath("$.revenueSeries[0].orderCount").value(2))
                .andExpect(jsonPath("$.topSellingProducts[0].totalRevenue").value(420000000));

        verify(orderService).getDashboardAnalytics(14, 5, false);
        verify(orderService).getDashboardAnalytics(14, 5, true);
    }

    private CustomUserDetails principal(Long id, String role) {
        return new CustomUserDetails(id, "user" + id, "user" + id + "@example.com", "unused", 0,
                "ACTIVE", List.of(new SimpleGrantedAuthority(role)));
    }
}
