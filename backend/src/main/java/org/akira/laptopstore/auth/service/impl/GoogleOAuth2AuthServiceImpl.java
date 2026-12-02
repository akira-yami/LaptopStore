package org.akira.laptopstore.auth.service.impl;

import lombok.RequiredArgsConstructor;
import org.akira.laptopstore.auth.service.GoogleOAuth2AuthService;
import org.akira.laptopstore.auth.service.RefreshTokenService;
import org.akira.laptopstore.user.dto.UserCredentialDto;
import org.akira.laptopstore.user.service.UserCredentialService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class GoogleOAuth2AuthServiceImpl implements GoogleOAuth2AuthService {

    private final UserCredentialService userCredentialService;
    private final RefreshTokenService refreshTokenService;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public String completeGoogleLogin(String googleSubject, String email, boolean emailVerified, String fullName) {
        UserCredentialDto credential = userCredentialService.loginOrRegisterGoogleUser(
                googleSubject,
                email,
                emailVerified,
                fullName,
                () -> passwordEncoder.encode(UUID.randomUUID().toString())
        );
        return refreshTokenService.createRefreshToken(credential.getId(), true);
    }
}
