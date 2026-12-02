package org.akira.laptopstore.auth.service;

import org.akira.laptopstore.auth.dto.LoginRequest;
import org.akira.laptopstore.auth.dto.RegisterRequest;
import org.akira.laptopstore.auth.event.UserRegisteredEvent;
import org.akira.laptopstore.auth.service.impl.AuthServiceImpl;
import org.akira.laptopstore.exception.BusinessException;
import org.akira.laptopstore.security.jwt.JwtTokenProvider;
import org.akira.laptopstore.security.principal.CustomUserDetails;
import org.akira.laptopstore.user.dto.UserCredentialDto;
import org.akira.laptopstore.user.service.UserCredentialService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock
    private UserCredentialService userCredentialService;

    @Mock
    private RefreshTokenService refreshTokenService;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtTokenProvider jwtTokenProvider;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private AuthServiceImpl authService;

    private UserCredentialDto activeUser;

    @BeforeEach
    void setUp() {
        activeUser = UserCredentialDto.builder()
                .id(1L)
                .username("customer")
                .passwordHash("$2a$10$hashedPassword")
                .status("ACTIVE")
                .roles(Set.of("ROLE_USER"))
                .build();
    }

    @Test
    @DisplayName("login: Should successfully return accessToken and refreshToken when credentials valid")
    void login_withValidCredentials_shouldSucceed() {
        LoginRequest request = new LoginRequest();
        request.setUsername("customer");
        request.setPassword("password123");

        when(userCredentialService.findByUsername("customer")).thenReturn(Optional.of(activeUser));
        when(passwordEncoder.matches("password123", "$2a$10$hashedPassword")).thenReturn(true);
        when(jwtTokenProvider.generateAccessToken(any(CustomUserDetails.class))).thenReturn("mock-access-token");
        when(refreshTokenService.createRefreshToken(1L, false)).thenReturn("mock-refresh-token");

        AuthService.AuthResult result = authService.login(request);

        assertThat(result).isNotNull();
        assertThat(result.response().getAccessToken()).isEqualTo("mock-access-token");
        assertThat(result.response().getUsername()).isEqualTo("customer");
        assertThat(result.response().getEmail()).isNull();
        assertThat(result.rawRefreshToken()).isEqualTo("mock-refresh-token");
        verify(jwtTokenProvider).generateAccessToken(any());
        verify(refreshTokenService).createRefreshToken(1L, false);
    }

    @Test
    @DisplayName("login: Should throw 401 UNAUTHORIZED when user not found")
    void login_whenUserNotFound_shouldThrowUnauthorized() {
        LoginRequest request = new LoginRequest();
        request.setUsername("notfound");
        request.setPassword("password123");

        when(userCredentialService.findByUsername("notfound")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(be.getCode()).isEqualTo("INVALID_CREDENTIALS");
                });

        verifyNoInteractions(jwtTokenProvider);
    }

    @Test
    @DisplayName("login: Should throw 401 UNAUTHORIZED when password does not match")
    void login_whenPasswordMismatch_shouldThrowUnauthorized() {
        LoginRequest request = new LoginRequest();
        request.setUsername("customer");
        request.setPassword("wrongpassword");

        when(userCredentialService.findByUsername("customer")).thenReturn(Optional.of(activeUser));
        when(passwordEncoder.matches("wrongpassword", "$2a$10$hashedPassword")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                });

        verifyNoInteractions(jwtTokenProvider);
    }

    @Test
    @DisplayName("login: Should throw 403 FORBIDDEN when account is inactive/suspended")
    void login_whenAccountInactive_shouldThrowForbidden() {
        UserCredentialDto inactiveUser = UserCredentialDto.builder()
                .id(2L)
                .username("banned")
                .status("SUSPENDED")
                .build();

        LoginRequest request = new LoginRequest();
        request.setUsername("banned");
        request.setPassword("password123");

        when(userCredentialService.findByUsername("banned")).thenReturn(Optional.of(inactiveUser));

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(be.getCode()).isEqualTo("ACCOUNT_INACTIVE");
                });
    }

    @Test
    @DisplayName("register: Should encode password, create user and return AuthResult")
    void register_withValidData_shouldSucceed() {
        RegisterRequest request = new RegisterRequest();
        request.setUsername("NewUser");
        request.setPassword("rawPassword123");
        request.setFullName("Tran Van B");
        request.setPhone("0912345678");

        when(passwordEncoder.encode("rawPassword123")).thenReturn("$2a$10$newHashedPassword");
        when(userCredentialService.createUser(
                eq("NewUser"),
                eq("$2a$10$newHashedPassword"),
                eq("Tran Van B"),
                eq("0912345678"),
                any()
        )).thenReturn(activeUser);
        when(jwtTokenProvider.generateAccessToken(any())).thenReturn("token-new");
        when(refreshTokenService.createRefreshToken(1L, false)).thenReturn("refresh-new");

        AuthService.AuthResult result = authService.register(request);

        assertThat(result).isNotNull();
        assertThat(result.response().getAccessToken()).isEqualTo("token-new");
        assertThat(result.rawRefreshToken()).isEqualTo("refresh-new");
        verify(passwordEncoder).encode("rawPassword123");
        verify(userCredentialService).createUser(any(), any(), any(), any(), any());
        verify(eventPublisher).publishEvent(any(UserRegisteredEvent.class));
    }

    @Test
    void refresh_shouldReturnGoogleLoginFromTheSession() {
        when(refreshTokenService.rotateRefreshToken("google-refresh-token"))
                .thenReturn(new RefreshTokenService.RefreshTokenResult(1L, "rotated-token", true));
        when(userCredentialService.findById(1L)).thenReturn(Optional.of(activeUser));
        when(jwtTokenProvider.generateAccessToken(any())).thenReturn("new-access-token");

        AuthService.RefreshTokenResult result = authService.refresh("google-refresh-token");

        assertThat(result.response().isGoogleLogin()).isTrue();
        assertThat(result.response().getAccessToken()).isEqualTo("new-access-token");
        assertThat(result.newRawRefreshToken()).isEqualTo("rotated-token");
    }

    @Test
    @DisplayName("refresh: Should throw UNAUTHORIZED when refresh token is null or blank")
    void refresh_withBlankToken_shouldThrowUnauthorized() {
        assertThatThrownBy(() -> authService.refresh(null))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> authService.refresh("   "))
                .isInstanceOf(BusinessException.class);
    }
}
