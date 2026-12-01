package org.akira.laptopstore.user.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.akira.laptopstore.common.dto.PageResponse;
import org.akira.laptopstore.exception.BusinessException;
import org.akira.laptopstore.security.CustomAccessDeniedHandler;
import org.akira.laptopstore.security.JwtAuthenticationEntryPoint;
import org.akira.laptopstore.security.SecurityConfig;
import org.akira.laptopstore.security.filter.JwtAuthenticationFilter;
import org.akira.laptopstore.security.jwt.JwtTokenProvider;
import org.akira.laptopstore.security.principal.CustomUserDetails;
import org.akira.laptopstore.security.principal.CustomUserDetailsService;
import org.akira.laptopstore.user.dto.ChangeUserRolesRequest;
import org.akira.laptopstore.user.dto.ChangeUserStatusRequest;
import org.akira.laptopstore.user.dto.UserProfileResponse;
import org.akira.laptopstore.user.service.UserService;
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

import com.fasterxml.jackson.databind.ObjectMapper;

@WebMvcTest(AdminUserController.class)
@Import({ SecurityConfig.class, JwtAuthenticationFilter.class,
                JwtAuthenticationEntryPoint.class, CustomAccessDeniedHandler.class })
class AdminUserControllerTest {

        @Autowired
        private MockMvc mockMvc;

        private final ObjectMapper objectMapper = new ObjectMapper();

        @MockitoBean
        private UserService userService;

        @MockitoBean
        private JwtTokenProvider jwtTokenProvider;

        @MockitoBean
        private CustomUserDetailsService userDetailsService;

        private CustomUserDetails createPrincipal(Long id, String role) {
                return new CustomUserDetails(
                                id,
                                "admin",
                                "admin@example.com",
                                "secret",
                                0,
                                "ACTIVE",
                                List.of(new SimpleGrantedAuthority(role)));
        }

        @Test
        @DisplayName("GET /api/v1/admin/users - Chưa đăng nhập trả về 401 Unauthorized")
        void getAllUsers_unauthenticated_returns401() throws Exception {
                mockMvc.perform(get("/api/v1/admin/users"))
                                .andExpect(status().isUnauthorized());

                verifyNoInteractions(userService);
        }

        @Test
        @DisplayName("GET /api/v1/admin/users - Tài khoản ROLE_USER truy cập trả về 403 Forbidden")
        void getAllUsers_asUser_returns403() throws Exception {
                CustomUserDetails userPrincipal = createPrincipal(10L, "ROLE_USER");

                mockMvc.perform(get("/api/v1/admin/users").with(user(userPrincipal)))
                                .andExpect(status().isForbidden());

                verifyNoInteractions(userService);
        }

        @Test
        @DisplayName("GET /api/v1/admin/users - Tài khoản ROLE_ADMIN truy cập thành công trả về 200 OK với PageResponse")
        void getAllUsers_asAdmin_returns200() throws Exception {
                CustomUserDetails adminPrincipal = createPrincipal(1L, "ROLE_ADMIN");
                UserProfileResponse userResponse = UserProfileResponse.builder()
                                .id(2L)
                                .email("customer@example.com")
                                .fullName("Customer Name")
                                .status("ACTIVE")
                                .roles(Set.of("ROLE_USER"))
                                .createdAt(Instant.now())
                                .build();

                PageResponse<UserProfileResponse> paged = new PageResponse<>(List.of(userResponse), 1L, 1, 0, 20);
                when(userService.getAllUsers(0, 20, null, null, null)).thenReturn(paged);

                mockMvc.perform(get("/api/v1/admin/users").with(user(adminPrincipal)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.content.length()").value(1))
                                .andExpect(jsonPath("$.content[0].email").value("customer@example.com"))
                                .andExpect(jsonPath("$.totalElements").value(1))
                                .andExpect(jsonPath("$.number").value(0))
                                .andExpect(jsonPath("$.size").value(20));

                verify(userService).getAllUsers(0, 20, null, null, null);
        }

        @Test
        @DisplayName("GET /api/v1/admin/users?page=1&size=10&keyword=customer - Truyền tham số phân trang và tìm kiếm xuống service")
        void getAllUsers_withPagingAndKeyword_passesParamsToService() throws Exception {
                CustomUserDetails adminPrincipal = createPrincipal(1L, "ROLE_ADMIN");
                PageResponse<UserProfileResponse> paged = new PageResponse<>(List.of(), 0L, 0, 1, 10);
                when(userService.getAllUsers(1, 10, "customer", null, null)).thenReturn(paged);

                mockMvc.perform(get("/api/v1/admin/users")
                                .param("page", "1")
                                .param("size", "10")
                                .param("keyword", "customer")
                                .with(user(adminPrincipal)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.number").value(1))
                                .andExpect(jsonPath("$.size").value(10));

                verify(userService).getAllUsers(1, 10, "customer", null, null);
        }

        @Test
        @DisplayName("PATCH /api/v1/admin/users/{id}/status - Admin cập nhật trạng thái người dùng trả về 200 OK")
        void updateUserStatus_asAdmin_returns200() throws Exception {
                CustomUserDetails adminPrincipal = createPrincipal(1L, "ROLE_ADMIN");
                ChangeUserStatusRequest request = new ChangeUserStatusRequest();
                request.setStatus("SUSPENDED");

                UserProfileResponse updatedUser = UserProfileResponse.builder()
                                .id(2L)
                                .email("customer@example.com")
                                .fullName("Customer Name")
                                .status("SUSPENDED")
                                .roles(Set.of("ROLE_USER"))
                                .createdAt(Instant.now())
                                .build();

                when(userService.updateUserStatus(eq(1L), eq(2L), any(ChangeUserStatusRequest.class)))
                                .thenReturn(updatedUser);

                mockMvc.perform(patch("/api/v1/admin/users/2/status")
                                .with(user(adminPrincipal))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.status").value("SUSPENDED"));

                verify(userService).updateUserStatus(eq(1L), eq(2L), any(ChangeUserStatusRequest.class));
        }

        @Test
        @DisplayName("PATCH /api/v1/admin/users/{id}/roles - Truyền actorId từ principal và trả về 403 khi service từ chối")
        void updateUserRoles_whenServiceThrowsForbidden_returns403() throws Exception {
                CustomUserDetails adminPrincipal = createPrincipal(1L, "ROLE_ADMIN");
                ChangeUserRolesRequest request = new ChangeUserRolesRequest();
                request.setRoles(Set.of("ROLE_USER"));

                when(userService.updateUserRoles(eq(1L), eq(2L), any(ChangeUserRolesRequest.class)))
                                .thenThrow(new BusinessException(
                                                HttpStatus.FORBIDDEN,
                                                "FORBIDDEN_ROLE_OPERATION",
                                                "Không có quyền thay đổi vai trò của tài khoản có vai trò ngang cấp hoặc cao hơn"));

                mockMvc.perform(patch("/api/v1/admin/users/2/roles")
                                .with(user(adminPrincipal))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                                .andExpect(status().isForbidden())
                                .andExpect(jsonPath("$.code").value("FORBIDDEN_ROLE_OPERATION"));

                verify(userService).updateUserRoles(eq(1L), eq(2L), any(ChangeUserRolesRequest.class));
        }

        @Test
        @DisplayName("PATCH /api/v1/admin/users/{id}/roles - ROLE_STAFF bị chặn 403 Forbidden")
        void updateUserRoles_asStaff_returns403() throws Exception {
                CustomUserDetails staffPrincipal = createPrincipal(50L, "ROLE_STAFF");
                ChangeUserRolesRequest request = new ChangeUserRolesRequest();
                request.setRoles(Set.of("ROLE_USER"));

                mockMvc.perform(patch("/api/v1/admin/users/2/roles")
                                .with(user(staffPrincipal))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                                .andExpect(status().isForbidden());

                verifyNoInteractions(userService);
        }
}
