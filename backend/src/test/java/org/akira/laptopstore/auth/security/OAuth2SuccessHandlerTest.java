package org.akira.laptopstore.auth.security;

import org.akira.laptopstore.auth.service.GoogleOAuth2AuthService;
import org.akira.laptopstore.exception.BusinessException;
import org.akira.laptopstore.security.jwt.JwtProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.*;

class OAuth2SuccessHandlerTest {

    private GoogleOAuth2AuthService googleOAuth2AuthService;
    private OAuth2SuccessHandler successHandler;

    @BeforeEach
    void setUp() {
        googleOAuth2AuthService = mock(GoogleOAuth2AuthService.class);
        JwtProperties jwtProperties = new JwtProperties();
        jwtProperties.setRefreshCookieName("refresh_token");
        jwtProperties.setRefreshTokenExpirationMs(604_800_000L);

        OAuth2FailureHandler failureHandler = new OAuth2FailureHandler();
        ReflectionTestUtils.setField(failureHandler, "failureRedirectUrl", "http://localhost:5173/login?oauth2Error=true");

        successHandler = new OAuth2SuccessHandler(googleOAuth2AuthService, jwtProperties, failureHandler);
        ReflectionTestUtils.setField(successHandler, "successRedirectUrl", "http://localhost:5173/auth/oauth2/success");
        ReflectionTestUtils.setField(successHandler, "secureCookies", false);
    }

    @Test
    @DisplayName("Đăng nhập Google thành công đặt HttpOnly refresh cookie và redirect về frontend")
    void onAuthenticationSuccess_setsRefreshCookieAndRedirects() throws Exception {
        when(googleOAuth2AuthService.completeGoogleLogin(
                "google-subject", "alice@example.com", true, "Alice"
        )).thenReturn("raw-refresh-token-123");

        MockHttpServletResponse response = invokeHandler(googlePrincipal());

        assertThat(response.getStatus()).isEqualTo(302);
        assertThat(response.getRedirectedUrl()).isEqualTo("http://localhost:5173/auth/oauth2/success");
        List<String> cookies = response.getHeaders(HttpHeaders.SET_COOKIE);
        assertThat(cookies).hasSize(1);
        assertThat(cookies.getFirst())
                .contains("refresh_token=raw-refresh-token-123")
                .contains("HttpOnly")
                .contains("Path=/api/v1/auth");
    }

    @Test
    @DisplayName("Lỗi liên kết hoặc tài khoản bị khóa sẽ redirect về failure URL kèm reason=google_login_failed")
    void onAuthenticationSuccess_redirectsToFailureOnBusinessError() throws Exception {
        when(googleOAuth2AuthService.completeGoogleLogin(any(), any(), anyBoolean(), any()))
                .thenThrow(new BusinessException(HttpStatus.FORBIDDEN, "ACCOUNT_INACTIVE", "Tài khoản đã bị khóa"));

        MockHttpServletResponse response = invokeHandler(googlePrincipal());

        assertThat(response.getStatus()).isEqualTo(302);
        assertThat(response.getRedirectedUrl())
                .isEqualTo("http://localhost:5173/login?oauth2Error=true&reason=google_login_failed");
        assertThat(response.getHeaders(HttpHeaders.SET_COOKIE)).isEmpty();
    }

    private MockHttpServletResponse invokeHandler(OAuth2User principal) throws Exception {
        Authentication authentication = mock(Authentication.class);
        when(authentication.getPrincipal()).thenReturn(principal);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.getSession(true);
        MockHttpServletResponse response = new MockHttpServletResponse();
        successHandler.onAuthenticationSuccess(request, response, authentication);
        return response;
    }

    private OAuth2User googlePrincipal() {
        return new DefaultOAuth2User(
                List.of(new SimpleGrantedAuthority("ROLE_USER")),
                Map.of(
                        "sub", "google-subject",
                        "email", "alice@example.com",
                        "email_verified", true,
                        "name", "Alice"
                ),
                "sub"
        );
    }
}
