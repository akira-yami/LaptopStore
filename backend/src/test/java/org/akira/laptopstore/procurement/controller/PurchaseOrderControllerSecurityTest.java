package org.akira.laptopstore.procurement.controller;

import org.akira.laptopstore.exception.GlobalExceptionHandler;
import org.akira.laptopstore.procurement.dto.response.PurchaseOrderResponse;
import org.akira.laptopstore.procurement.service.PurchaseOrderService;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PurchaseOrderController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class, CustomAccessDeniedHandler.class, GlobalExceptionHandler.class})
class PurchaseOrderControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PurchaseOrderService purchaseOrderService;

    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private CustomUserDetailsService userDetailsService;

    private CustomUserDetails principal(Long id, String role) {
        return new CustomUserDetails(
                id,
                "user" + id,
                "user" + id + "@laptopstore.vn",
                "secret",
                0,
                "ACTIVE",
                List.of(new SimpleGrantedAuthority(role))
        );
    }

    @Test
    @DisplayName("GET /api/v1/staff/purchase-orders & /{id} - Chưa đăng nhập 401, USER 403, STAFF và ADMIN 200")
    void readPurchaseOrders_roleMatrix() throws Exception {
        PurchaseOrderResponse po = PurchaseOrderResponse.builder().id(10L).status("DRAFT").build();
        when(purchaseOrderService.getAllPurchaseOrders()).thenReturn(List.of(po));
        when(purchaseOrderService.getPurchaseOrderById(10L)).thenReturn(po);

        mockMvc.perform(get("/api/v1/staff/purchase-orders"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/staff/purchase-orders").with(user(principal(10L, "ROLE_USER"))))
                .andExpect(status().isForbidden());

        for (String role : List.of("ROLE_STAFF", "ROLE_ADMIN")) {
            mockMvc.perform(get("/api/v1/staff/purchase-orders").with(user(principal(20L, role))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].id").value(10));
            mockMvc.perform(get("/api/v1/staff/purchase-orders/10").with(user(principal(20L, role))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(10));
        }
    }

    @Test
    @DisplayName("POST /api/v1/staff/purchase-orders/{id}/receive - STAFF và ADMIN đều được xác nhận nhận hàng")
    void receivePurchaseOrder_asStaffAndAdmin_returns200() throws Exception {
        PurchaseOrderResponse received = PurchaseOrderResponse.builder().id(10L).status("RECEIVED").build();
        when(purchaseOrderService.receivePurchaseOrder(eq(10L), any(), any())).thenReturn(received);

        String payload = """
                {
                  "idempotencyKey": "po-recv-001",
                  "lines": [
                    { "variantId": 101, "quantity": 2 }
                  ]
                }
                """;

        mockMvc.perform(post("/api/v1/staff/purchase-orders/10/receive")
                        .with(user(principal(10L, "ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isForbidden());

        for (String role : List.of("ROLE_STAFF", "ROLE_ADMIN")) {
            mockMvc.perform(post("/api/v1/staff/purchase-orders/10/receive")
                            .with(user(principal(20L, role)))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(payload))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("RECEIVED"));
        }
    }

    @Test
    @DisplayName("POST /api/v1/staff/purchase-orders - STAFF và ADMIN đều được tạo phiếu nhập, USER bị chặn 403")
    void createPurchaseOrder_asStaffAndAdmin_returns201() throws Exception {
        when(purchaseOrderService.createPurchaseOrder(any(), any()))
                .thenReturn(PurchaseOrderResponse.builder().id(10L).status("DRAFT").build());

        String createPayload = """
                {
                  "supplierId": 1,
                  "note": "Nhập hàng",
                  "items": [
                    { "variantId": 101, "quantity": 5, "unitCost": 20000000 }
                  ]
                }
                """;

        mockMvc.perform(post("/api/v1/staff/purchase-orders")
                        .with(user(principal(10L, "ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload))
                .andExpect(status().isForbidden());

        for (String role : List.of("ROLE_STAFF", "ROLE_ADMIN")) {
            mockMvc.perform(post("/api/v1/staff/purchase-orders")
                            .with(user(principal(20L, role)))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(createPayload))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.status").value("DRAFT"));
        }
    }

    @Test
    @DisplayName("POST cancel / close purchase order - STAFF bị chặn 403 Forbidden (chỉ ADMIN hậu kiểm)")
    void adminOnlyPurchaseOrderActions_asStaff_return403() throws Exception {
        CustomUserDetails staff = principal(20L, "ROLE_STAFF");

        mockMvc.perform(post("/api/v1/staff/purchase-orders/10/cancel")
                        .with(user(staff)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/staff/purchase-orders/10/close")
                        .with(user(staff)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(purchaseOrderService);
    }

    @Test
    @DisplayName("POST cancel / close purchase order - ADMIN thực hiện thành công")
    void adminOnlyPurchaseOrderActions_asAdmin_succeed() throws Exception {
        CustomUserDetails admin = principal(1L, "ROLE_ADMIN");
        when(purchaseOrderService.cancelPurchaseOrder(10L, 1L))
                .thenReturn(PurchaseOrderResponse.builder().id(10L).status("CANCELLED").build());
        when(purchaseOrderService.closePurchaseOrder(10L, 1L))
                .thenReturn(PurchaseOrderResponse.builder().id(10L).status("CLOSED").build());

        mockMvc.perform(post("/api/v1/staff/purchase-orders/10/cancel")
                        .with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mockMvc.perform(post("/api/v1/staff/purchase-orders/10/close")
                        .with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));
    }
}
