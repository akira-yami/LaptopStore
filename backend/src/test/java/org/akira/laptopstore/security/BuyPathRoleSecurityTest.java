package org.akira.laptopstore.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.akira.laptopstore.cart.controller.CartController;
import org.akira.laptopstore.cart.service.CartService;
import org.akira.laptopstore.order.controller.OrderController;
import org.akira.laptopstore.order.dto.request.CreateOrderRequest;
import org.akira.laptopstore.order.service.OrderService;
import org.akira.laptopstore.security.filter.JwtAuthenticationFilter;
import org.akira.laptopstore.security.jwt.JwtTokenProvider;
import org.akira.laptopstore.security.principal.CustomUserDetails;
import org.akira.laptopstore.security.principal.CustomUserDetailsService;
import org.akira.laptopstore.user.controller.UserController;
import org.akira.laptopstore.user.service.AddressService;
import org.akira.laptopstore.user.service.UserEmailVerificationService;
import org.akira.laptopstore.user.service.UserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({CartController.class, OrderController.class, UserController.class})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class, CustomAccessDeniedHandler.class})
class BuyPathRoleSecurityTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean private CartService cartService;
    @MockitoBean private OrderService orderService;
    @MockitoBean private UserService userService;
    @MockitoBean private AddressService addressService;
    @MockitoBean private UserEmailVerificationService emailVerificationService;
    @MockitoBean private JwtTokenProvider jwtTokenProvider;
    @MockitoBean private CustomUserDetailsService userDetailsService;

    @Test
    @DisplayName("Pure STAFF bị chặn 403 khi GET /api/v1/me/cart")
    void pureStaff_getCart_shouldReturn403() throws Exception {
        mockMvc.perform(get("/api/v1/me/cart")
                        .with(user(principal(84L, "ROLE_STAFF"))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Pure STAFF bị chặn 403 khi POST /api/v1/me/orders")
    void pureStaff_createOrder_shouldReturn403() throws Exception {
        mockMvc.perform(post("/api/v1/me/orders")
                        .with(user(principal(84L, "ROLE_STAFF")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateOrderRequest())))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("USER+STAFF không bị 403 khi GET /api/v1/me/cart (200)")
    void userAndStaff_getCart_shouldNotBeForbidden() throws Exception {
        when(cartService.getCart(anyLong())).thenReturn(null);

        mockMvc.perform(get("/api/v1/me/cart")
                        .with(user(principal(42L, "ROLE_USER", "ROLE_STAFF"))))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("USER+STAFF không bị 403 khi POST /api/v1/me/orders (201)")
    void userAndStaff_createOrder_shouldNotBeForbidden() throws Exception {
        when(orderService.createOrder(anyLong(), any())).thenReturn(null);

        mockMvc.perform(post("/api/v1/me/orders")
                        .with(user(principal(42L, "ROLE_USER", "ROLE_STAFF")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateOrderRequest())))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("Plain USER không bị 403 khi GET /api/v1/me/cart (200)")
    void plainUser_getCart_shouldNotBeForbidden() throws Exception {
        when(cartService.getCart(anyLong())).thenReturn(null);

        mockMvc.perform(get("/api/v1/me/cart")
                        .with(user(principal(42L, "ROLE_USER"))))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Plain USER không bị 403 khi POST /api/v1/me/orders (201)")
    void plainUser_createOrder_shouldNotBeForbidden() throws Exception {
        when(orderService.createOrder(anyLong(), any())).thenReturn(null);

        mockMvc.perform(post("/api/v1/me/orders")
                        .with(user(principal(42L, "ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateOrderRequest())))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("Endpoint tài khoản chung GET /api/v1/me/addresses vẫn mở cho tài khoản STAFF không có USER (200)")
    void generalAccountEndpoint_nonUserAuthenticated_shouldSucceed() throws Exception {
        when(addressService.getUserAddresses(anyLong())).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/me/addresses")
                        .with(user(principal(84L, "ROLE_STAFF"))))
                .andExpect(status().isOk());
    }

    private CustomUserDetails principal(Long id, String... roles) {
        List<GrantedAuthority> authorities = java.util.Arrays.stream(roles)
                .map(r -> (GrantedAuthority) new SimpleGrantedAuthority(r))
                .toList();
        return new CustomUserDetails(id, "user" + id, "user" + id + "@example.com", "unused", 0,
                "ACTIVE", authorities);
    }
}
