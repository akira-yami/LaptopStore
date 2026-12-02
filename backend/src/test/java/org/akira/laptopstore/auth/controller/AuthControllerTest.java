package org.akira.laptopstore.auth.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.akira.laptopstore.auth.dto.AuthResponse;
import org.akira.laptopstore.auth.dto.LoginRequest;
import org.akira.laptopstore.auth.dto.RefreshTokenResponse;
import org.akira.laptopstore.auth.dto.RegisterRequest;
import org.akira.laptopstore.auth.service.AuthService;
import org.akira.laptopstore.security.CustomAccessDeniedHandler;
import org.akira.laptopstore.security.JwtAuthenticationEntryPoint;
import org.akira.laptopstore.security.SecurityConfig;
import org.akira.laptopstore.security.filter.JwtAuthenticationFilter;
import org.akira.laptopstore.security.jwt.JwtProperties;
import org.akira.laptopstore.security.jwt.JwtTokenProvider;
import org.akira.laptopstore.security.principal.CustomUserDetailsService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, JwtProperties.class, JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class, CustomAccessDeniedHandler.class})
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private CustomUserDetailsService userDetailsService;

    @Test
    @DisplayName("POST /api/v1/auth/register - Thành công trả về 201 Created và thiết lập Refresh Cookie")
    void register_success() throws Exception {
        RegisterRequest request = new RegisterRequest();
        request.setUsername("newuser");
        request.setPassword("strongPassword123");
        request.setFullName("Nguyen Van A");
        request.setPhone("0901234567");

        AuthResponse authResponse = AuthResponse.builder()
                .accessToken("mock-access-token")
                .userId(1L)
                .username("newuser")
                .fullName("Nguyen Van A")
                .roles(Set.of("ROLE_USER"))
                .build();

        AuthService.AuthResult result = new AuthService.AuthResult(authResponse, "mock-raw-refresh-token");
        when(authService.register(any(RegisterRequest.class))).thenReturn(result);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").value("mock-access-token"))
                .andExpect(jsonPath("$.userId").value(1L))
                .andExpect(jsonPath("$.username").value("newuser"))
                .andExpect(jsonPath("$.email").doesNotExist())
                .andExpect(header().exists("Set-Cookie"));

        verify(authService).register(any(RegisterRequest.class));
    }

    @Test
    @DisplayName("POST /api/v1/auth/register - Thất bại 400 Bad Request khi tên đăng nhập không hợp lệ")
    void register_invalidRequest_returns400() throws Exception {
        RegisterRequest request = new RegisterRequest();
        request.setUsername("newuser@example.com");
        request.setPassword("strongPassword123");
        request.setFullName("Nguyen Van A");

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("username"));
    }

    @Test
    @DisplayName("POST /api/v1/auth/login - Đăng nhập thành công trả về 200 OK và Set-Cookie refresh token")
    void login_success() throws Exception {
        LoginRequest request = new LoginRequest();
        request.setUsername("customer");
        request.setPassword("password123");

        AuthResponse authResponse = AuthResponse.builder()
                .accessToken("mock-access-token")
                .userId(2L)
                .username("customer")
                .fullName("Tran Van B")
                .roles(Set.of("ROLE_USER"))
                .build();

        AuthService.AuthResult result = new AuthService.AuthResult(authResponse, "new-refresh-token");
        when(authService.login(any(LoginRequest.class))).thenReturn(result);

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("mock-access-token"))
                .andExpect(jsonPath("$.userId").value(2L))
                .andExpect(jsonPath("$.username").value("customer"))
                .andExpect(header().exists("Set-Cookie"));

        verify(authService).login(any(LoginRequest.class));
    }

    @Test
    @DisplayName("POST /api/v1/auth/login - Thất bại 400 Bad Request khi thiếu mật khẩu")
    void login_missingPassword_returns400() throws Exception {
        LoginRequest request = new LoginRequest();
        request.setUsername("customer");
        request.setPassword("");

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void login_withEmailPayloadRequiresUsername() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"user@example.com","password":"password123"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("username"));
    }

    @Test
    @DisplayName("POST /api/v1/auth/refresh - Thành công trả về 200 OK với accessToken mới")
    void refresh_success() throws Exception {
        RefreshTokenResponse refreshResponse = new RefreshTokenResponse("new-jwt-access-token", true);
        AuthService.RefreshTokenResult result = new AuthService.RefreshTokenResult(refreshResponse, "rotated-refresh-token");
        when(authService.refresh("incoming-refresh-token")).thenReturn(result);

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(new Cookie("refresh_token", "incoming-refresh-token")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("new-jwt-access-token"))
                .andExpect(jsonPath("$.googleLogin").value(true))
                .andExpect(header().exists("Set-Cookie"));

        verify(authService).refresh("incoming-refresh-token");
    }

    @Test
    @DisplayName("POST /api/v1/auth/logout - Thành công trả về 204 No Content và xóa Cookie")
    void logout_success() throws Exception {
        mockMvc.perform(post("/api/v1/auth/logout")
                        .cookie(new Cookie("refresh_token", "token-to-invalidate")))
                .andExpect(status().isNoContent())
                .andExpect(header().exists("Set-Cookie"));

        verify(authService).logout("token-to-invalidate");
    }
}
