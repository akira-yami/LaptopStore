package org.akira.laptopstore.user.service;

import org.akira.laptopstore.exception.BusinessException;
import org.akira.laptopstore.user.dto.UserCredentialDto;
import org.akira.laptopstore.user.entity.Role;
import org.akira.laptopstore.user.entity.User;
import org.akira.laptopstore.user.repository.RoleRepository;
import org.akira.laptopstore.user.repository.UserRepository;
import org.akira.laptopstore.user.service.impl.UserCredentialServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GoogleUserCredentialServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private RoleRepository roleRepository;

    private UserCredentialServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new UserCredentialServiceImpl(userRepository, roleRepository);
    }

    @Test
    @DisplayName("Tạo mới tài khoản GOOGLE với ROLE_USER và password hash ngẫu nhiên khi chưa tồn tại")
    void loginOrRegisterGoogleUser_createsNewGoogleUser() {
        Role userRole = Role.builder().id(1L).name("ROLE_USER").build();
        when(userRepository.findByGoogleSubject("google-sub-1")).thenReturn(Optional.empty());
        when(userRepository.findByEmailIgnoreCase("alice@example.com")).thenReturn(Optional.empty());
        when(roleRepository.findByName("ROLE_USER")).thenReturn(Optional.of(userRole));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(99L);
            return u;
        });

        @SuppressWarnings("unchecked")
        Supplier<String> hashSupplier = mock(Supplier.class);
        when(hashSupplier.get()).thenReturn("encoded-random-hash");

        UserCredentialDto result = service.loginOrRegisterGoogleUser(
                " google-sub-1 ",
                " Alice@Example.COM ",
                true,
                " Alice Nguyen ",
                hashSupplier
        );

        assertThat(result.getId()).isEqualTo(99L);
        assertThat(result.getUsername()).matches("_google_[a-f0-9]{32}");
        assertThat(result.getEmail()).isEqualTo("alice@example.com");
        assertThat(result.getPasswordHash()).isEqualTo("encoded-random-hash");
        assertThat(result.getRoles()).containsExactly("ROLE_USER");

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        assertThat(captor.getValue().getAuthProvider()).isEqualTo("GOOGLE");
        assertThat(captor.getValue().getGoogleSubject()).isEqualTo("google-sub-1");
        assertThat(captor.getValue().getFullName()).isEqualTo("Alice Nguyen");
        verify(hashSupplier).get();
    }

    @Test
    @DisplayName("Liên kết googleSubject vào tài khoản LOCAL hiện có mà không xóa mật khẩu hay đổi authProvider")
    void loginOrRegisterGoogleUser_linksExistingLocalAccount() {
        Role userRole = Role.builder().id(1L).name("ROLE_USER").build();
        User localUser = User.builder()
                .id(42L)
                .username("alice")
                .email("alice@example.com")
                .passwordHash("local-bcrypt-hash")
                .fullName("Alice Local")
                .authProvider("LOCAL")
                .status("ACTIVE")
                .tokenVersion(0)
                .roles(Set.of(userRole))
                .build();

        when(userRepository.findByGoogleSubject("google-sub-1")).thenReturn(Optional.empty());
        when(userRepository.findByEmailIgnoreCase("alice@example.com")).thenReturn(Optional.of(localUser));

        @SuppressWarnings("unchecked")
        Supplier<String> hashSupplier = mock(Supplier.class);

        UserCredentialDto result = service.loginOrRegisterGoogleUser(
                "google-sub-1",
                "alice@example.com",
                true,
                "Alice Google",
                hashSupplier
        );

        assertThat(result.getId()).isEqualTo(42L);
        assertThat(result.getUsername()).isEqualTo("alice");
        assertThat(localUser.getGoogleSubject()).isEqualTo("google-sub-1");
        assertThat(localUser.getAuthProvider()).isEqualTo("LOCAL");
        assertThat(localUser.getPasswordHash()).isEqualTo("local-bcrypt-hash");
        assertThat(localUser.getFullName()).isEqualTo("Alice Local");
        verify(hashSupplier, never()).get();
    }

    @Test
    @DisplayName("Từ chối khi email Google chưa được xác minh")
    void loginOrRegisterGoogleUser_rejectsUnverifiedEmail() {
        assertThatThrownBy(() -> service.loginOrRegisterGoogleUser(
                "google-sub-1", "alice@example.com", false, "Alice", () -> "hash"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("xác minh email");

        verifyNoInteractions(userRepository, roleRepository);
    }

    @Test
    @DisplayName("Từ chối khi email đã liên kết với một Google subject khác")
    void loginOrRegisterGoogleUser_rejectsConflictingGoogleSubject() {
        User existing = User.builder()
                .id(10L)
                .email("alice@example.com")
                .googleSubject("other-sub")
                .status("ACTIVE")
                .build();
        when(userRepository.findByGoogleSubject("new-sub")).thenReturn(Optional.empty());
        when(userRepository.findByEmailIgnoreCase("alice@example.com")).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.loginOrRegisterGoogleUser(
                "new-sub", "alice@example.com", true, "Alice", () -> "hash"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("liên kết");
    }

    @Test
    @DisplayName("Từ chối khi tài khoản bị khóa (không ACTIVE)")
    void loginOrRegisterGoogleUser_rejectsInactiveUser() {
        User locked = User.builder()
                .id(11L)
                .email("locked@example.com")
                .googleSubject("locked-sub")
                .status("SUSPENDED")
                .build();
        when(userRepository.findByGoogleSubject("locked-sub")).thenReturn(Optional.of(locked));

        assertThatThrownBy(() -> service.loginOrRegisterGoogleUser(
                "locked-sub", "locked@example.com", true, "Locked", () -> "hash"))
                .isInstanceOf(BusinessException.class);
    }
}
