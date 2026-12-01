package org.akira.laptopstore.user.service;

import org.akira.laptopstore.user.dto.UserCredentialDto;

import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

public interface UserCredentialService {
    Optional<UserCredentialDto> findByUsername(String username);
    Optional<UserCredentialDto> findById(Long id);
    UserCredentialDto createUser(String username, String passwordHash, String fullName, String phone, Set<String> roleNames);
    UserCredentialDto loginOrRegisterGoogleUser(
            String googleSubject,
            String email,
            boolean emailVerified,
            String fullName,
            Supplier<String> randomPasswordHashSupplier
    );
    void incrementTokenVersion(Long userId);
}
