package org.akira.laptopstore.auth.service;

public interface GoogleOAuth2AuthService {
    String completeGoogleLogin(String googleSubject, String email, boolean emailVerified, String fullName);
}
