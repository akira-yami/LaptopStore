package org.akira.laptopstore.auth.security;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.akira.laptopstore.auth.service.GoogleOAuth2AuthService;
import org.akira.laptopstore.security.jwt.JwtProperties;
import org.akira.laptopstore.security.oauth2.OAuth2LoginSuccessHandler;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
public class OAuth2SuccessHandler extends SimpleUrlAuthenticationSuccessHandler implements OAuth2LoginSuccessHandler {

    private final GoogleOAuth2AuthService googleOAuth2AuthService;
    private final JwtProperties jwtProperties;
    private final OAuth2FailureHandler oAuth2FailureHandler;

    @Value("${app.oauth2.success-redirect:http://localhost:5173/auth/oauth2/success}")
    private String successRedirectUrl;

    @Value("${AUTH_COOKIE_SECURE:false}")
    private boolean secureCookies;

    public OAuth2SuccessHandler(
            GoogleOAuth2AuthService googleOAuth2AuthService,
            JwtProperties jwtProperties,
            OAuth2FailureHandler oAuth2FailureHandler
    ) {
        this.googleOAuth2AuthService = googleOAuth2AuthService;
        this.jwtProperties = jwtProperties;
        this.oAuth2FailureHandler = oAuth2FailureHandler;
    }

    @Override
    public void onAuthenticationSuccess(
            HttpServletRequest request,
            HttpServletResponse response,
            Authentication authentication
    ) throws IOException, ServletException {
        try {
            OAuth2User principal = (OAuth2User) authentication.getPrincipal();

            String googleSubject = principal.getAttribute("sub");
            String email = principal.getAttribute("email");
            String fullName = principal.getAttribute("name");
            Object verifiedAttribute = principal.getAttribute("email_verified");

            boolean emailVerified = Boolean.TRUE.equals(verifiedAttribute)
                    || "true".equalsIgnoreCase(String.valueOf(verifiedAttribute));

            String rawRefreshToken = googleOAuth2AuthService.completeGoogleLogin(
                    googleSubject,
                    email,
                    emailVerified,
                    fullName
            );

            long maxAgeSeconds = jwtProperties.getRefreshTokenExpirationMs() / 1000;
            ResponseCookie cookie = ResponseCookie.from(jwtProperties.getRefreshCookieName(), rawRefreshToken)
                    .httpOnly(true)
                    .secure(secureCookies)
                    .sameSite("Lax")
                    .path("/api/v1/auth")
                    .maxAge(maxAgeSeconds)
                    .build();
            response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());

            clearAuthenticationAttributes(request);
            invalidateOAuthSession(request);
            getRedirectStrategy().sendRedirect(request, response, successRedirectUrl);
        } catch (RuntimeException exception) {
            clearAuthenticationAttributes(request);
            invalidateOAuthSession(request);
            oAuth2FailureHandler.onAuthenticationFailure(
                    request,
                    response,
                    new AuthenticationServiceException("Không thể hoàn tất đăng nhập Google", exception)
            );
        }
    }

    private void invalidateOAuthSession(HttpServletRequest request) {
        if (request.getSession(false) != null) {
            request.getSession(false).invalidate();
        }
    }
}
