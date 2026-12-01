package org.akira.laptopstore.user.service.impl;

import lombok.RequiredArgsConstructor;
import org.akira.laptopstore.exception.BusinessException;
import org.akira.laptopstore.user.dto.UserCredentialDto;
import org.akira.laptopstore.user.entity.Role;
import org.akira.laptopstore.user.entity.User;
import org.akira.laptopstore.user.repository.RoleRepository;
import org.akira.laptopstore.user.repository.UserRepository;
import org.akira.laptopstore.user.service.UserCredentialService;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserCredentialServiceImpl implements UserCredentialService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;

    @Override
    @Transactional(readOnly = true)
    public Optional<UserCredentialDto> findByUsername(String username) {
        return userRepository.findByUsername(username.trim().toLowerCase(Locale.ROOT))
                .map(this::toDto);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserCredentialDto> findById(Long id) {
        return userRepository.findById(id)
                .map(this::toDto);
    }

    @Override
    @Transactional
    public UserCredentialDto createUser(String username, String passwordHash, String fullName, String phone, Set<String> roleNames) {
        String normalizedUsername = username.toLowerCase(Locale.ROOT);
        if (userRepository.existsByUsername(normalizedUsername)) {
            throw duplicateUsername();
        }

        Set<Role> roles = new HashSet<>();
        for (String roleName : roleNames) {
            Role role = roleRepository.findByName(roleName)
                    .orElseGet(() -> roleRepository.save(Role.builder().name(roleName).build()));
            roles.add(role);
        }

        User user = User.builder()
                .username(normalizedUsername)
                .passwordHash(passwordHash)
                .fullName(fullName)
                .phone(phone)
                .tokenVersion(0)
                .status("ACTIVE")
                .roles(roles)
                .build();

        try {
            return toDto(userRepository.saveAndFlush(user));
        } catch (DataIntegrityViolationException exception) {
            if (exception.getCause() instanceof ConstraintViolationException violation
                    && "uq_users_username".equals(violation.getConstraintName())) {
                throw duplicateUsername();
            }
            throw exception;
        }
    }

    private BusinessException duplicateUsername() {
        return new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_RESOURCE", "Tên đăng nhập đã được sử dụng");
    }

    @Override
    @Transactional
    public UserCredentialDto loginOrRegisterGoogleUser(
            String googleSubject,
            String email,
            boolean emailVerified,
            String fullName,
            Supplier<String> randomPasswordHashSupplier
    ) {
        String normalizedSubject = normalizeRequired(
                googleSubject,
                "OAUTH2_INVALID_SUBJECT",
                "Google không cung cấp định danh tài khoản"
        );
        String normalizedEmail = normalizeRequired(
                email,
                "OAUTH2_INVALID_EMAIL",
                "Google không cung cấp email"
        ).toLowerCase(Locale.ROOT);

        if (!emailVerified) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "OAUTH2_EMAIL_UNVERIFIED", "Google chưa xác minh email");
        }

        User userBySubject = userRepository.findByGoogleSubject(normalizedSubject).orElse(null);
        if (userBySubject != null) {
            validateActive(userBySubject);
            fillFullNameIfMissing(userBySubject, fullName);
            return toDto(userBySubject);
        }

        User userByEmail = userRepository.findByEmailIgnoreCase(normalizedEmail).orElse(null);
        if (userByEmail != null) {
            validateActive(userByEmail);
            if (userByEmail.getGoogleSubject() != null
                    && !normalizedSubject.equals(userByEmail.getGoogleSubject())) {
                throw new BusinessException(
                        HttpStatus.CONFLICT,
                        "GOOGLE_ACCOUNT_CONFLICT",
                        "Email đã được liên kết với một tài khoản Google khác"
                );
            }
            userByEmail.setGoogleSubject(normalizedSubject);
            fillFullNameIfMissing(userByEmail, fullName);
            return toDto(userByEmail);
        }

        Role userRole = roleRepository.findByName("ROLE_USER")
                .orElseGet(() -> roleRepository.save(Role.builder().name("ROLE_USER").build()));

        String resolvedName = normalizeOptional(fullName);
        User newUser = User.builder()
                .username("_google_" + UUID.randomUUID().toString().replace("-", ""))
                .email(normalizedEmail)
                .passwordHash(randomPasswordHashSupplier.get())
                .fullName(resolvedName != null ? resolvedName : normalizedEmail)
                .authProvider("GOOGLE")
                .googleSubject(normalizedSubject)
                .tokenVersion(0)
                .status("ACTIVE")
                .roles(Set.of(userRole))
                .build();

        return toDto(userRepository.save(newUser));
    }

    private String normalizeRequired(String value, String code, String message) {
        if (value == null || value.isBlank()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, code, message);
        }
        return value.trim();
    }

    private String normalizeOptional(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private void fillFullNameIfMissing(User user, String fullName) {
        String normalized = normalizeOptional(fullName);
        if ((user.getFullName() == null || user.getFullName().isBlank()) && normalized != null) {
            user.setFullName(normalized);
        }
    }

    private void validateActive(User user) {
        if (!"ACTIVE".equalsIgnoreCase(user.getStatus())) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "ACCOUNT_INACTIVE", "Tài khoản đã bị vô hiệu hóa");
        }
    }

    @Override
    @Transactional
    public void incrementTokenVersion(Long userId) {
        userRepository.findById(userId).ifPresent(user -> {
            user.setTokenVersion(user.getTokenVersion() + 1);
            userRepository.save(user);
        });
    }

    private UserCredentialDto toDto(User user) {
        return UserCredentialDto.builder()
                .id(user.getId())
                .username(user.getUsername())
                .email(user.getEmail())
                .passwordHash(user.getPasswordHash())
                .tokenVersion(user.getTokenVersion())
                .status(user.getStatus())
                .roles(user.getRoles().stream().map(Role::getName).collect(Collectors.toSet()))
                .build();
    }
}
