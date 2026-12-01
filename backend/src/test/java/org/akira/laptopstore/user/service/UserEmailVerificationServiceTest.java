package org.akira.laptopstore.user.service;

import org.akira.laptopstore.exception.BusinessException;
import org.akira.laptopstore.exception.ResourceNotFoundException;
import org.akira.laptopstore.exception.ValidationException;
import org.akira.laptopstore.user.dto.ChangePasswordRequest;
import org.akira.laptopstore.user.dto.SendEmailOtpRequest;
import org.akira.laptopstore.user.dto.SendEmailOtpResponse;
import org.akira.laptopstore.user.dto.UserProfileResponse;
import org.akira.laptopstore.user.dto.VerifyEmailOtpRequest;
import org.akira.laptopstore.user.entity.EmailVerificationOtp;
import org.akira.laptopstore.user.entity.EmailVerificationPurpose;
import org.akira.laptopstore.user.entity.Role;
import org.akira.laptopstore.user.entity.User;
import org.akira.laptopstore.user.repository.EmailVerificationOtpRepository;
import org.akira.laptopstore.user.repository.UserRepository;
import org.akira.laptopstore.user.service.impl.UserEmailVerificationServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserEmailVerificationServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private EmailVerificationOtpRepository otpRepository;

    @Mock
    private UserEmailOtpSender emailOtpSender;

    @Mock
    private SecureRandom secureRandom;

    @Mock
    private PasswordEncoder passwordEncoder;

    private Clock fixedClock;
    private UserEmailVerificationServiceImpl service;
    private User usernameOnlyUser;
    private User verifiedEmailUser;

    @BeforeEach
    void setUp() {
        fixedClock = Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneOffset.UTC);
        service = new UserEmailVerificationServiceImpl(
                userRepository,
                otpRepository,
                emailOtpSender,
                passwordEncoder,
                secureRandom,
                fixedClock
        );

        Role userRole = Role.builder().id(1L).name("ROLE_USER").build();
        usernameOnlyUser = User.builder()
                .id(100L)
                .username("phunv_demo")
                .email(null)
                .passwordHash("hashed-old")
                .fullName("Phu NV")
                .status("ACTIVE")
                .tokenVersion(0)
                .roles(new HashSet<>(Set.of(userRole)))
                .build();

        verifiedEmailUser = User.builder()
                .id(101L)
                .username("phunv_verified")
                .email("phunv@gmail.com")
                .passwordHash("hashed-old")
                .fullName("Phu NV Verified")
                .status("ACTIVE")
                .tokenVersion(0)
                .roles(new HashSet<>(Set.of(userRole)))
                .build();
    }

    @Test
    @DisplayName("sendEmailOtp: gửi mã 6 chữ số tới Gmail và lưu OTP đã băm")
    void sendEmailOtp_validEmail_savesHashedOtpAndSendsMail() {
        when(userRepository.findById(100L)).thenReturn(Optional.of(usernameOnlyUser));
        when(userRepository.findByEmailIgnoreCase("phunv@gmail.com")).thenReturn(Optional.empty());
        when(otpRepository.findByUserIdAndPurpose(100L, EmailVerificationPurpose.EMAIL_BIND)).thenReturn(Optional.empty());
        when(secureRandom.nextInt(1_000_000)).thenReturn(42819);
        when(otpRepository.save(any(EmailVerificationOtp.class))).thenAnswer(inv -> inv.getArgument(0));

        SendEmailOtpRequest request = new SendEmailOtpRequest();
        request.setEmail("  PhuNV@Gmail.com ");

        SendEmailOtpResponse response = service.sendEmailOtp(100L, request);

        assertThat(response.getEmail()).isEqualTo("phunv@gmail.com");
        assertThat(response.getExpiresInSeconds()).isEqualTo(300L);
        assertThat(response.getResendCooldownSeconds()).isEqualTo(60L);

        ArgumentCaptor<EmailVerificationOtp> otpCaptor = ArgumentCaptor.forClass(EmailVerificationOtp.class);
        verify(otpRepository).save(otpCaptor.capture());
        EmailVerificationOtp saved = otpCaptor.getValue();
        assertThat(saved.getUserId()).isEqualTo(100L);
        assertThat(saved.getEmail()).isEqualTo("phunv@gmail.com");
        assertThat(saved.getOtpHash()).isNotEqualTo("042819");
        assertThat(saved.getFailedAttempts()).isZero();
        assertThat(saved.getExpiresAt()).isEqualTo(fixedClock.instant().plusSeconds(300));

        verify(emailOtpSender).sendVerificationEmail(eq("phunv@gmail.com"), contains("xác thực"), contains("042819"));
    }

    @Test
    @DisplayName("sendEmailOtp: từ chối 409 Conflict khi email đã thuộc về tài khoản khác")
    void sendEmailOtp_emailTakenByAnotherUser_throwsConflict() {
        User otherUser = User.builder().id(200L).username("other").email("taken@gmail.com").build();
        when(userRepository.findById(100L)).thenReturn(Optional.of(usernameOnlyUser));
        when(userRepository.findByEmailIgnoreCase("taken@gmail.com")).thenReturn(Optional.of(otherUser));

        SendEmailOtpRequest request = new SendEmailOtpRequest();
        request.setEmail("taken@gmail.com");

        assertThatThrownBy(() -> service.sendEmailOtp(100L, request))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);

        verifyNoInteractions(emailOtpSender);
    }

    @Test
    @DisplayName("sendEmailOtp: từ chối 429 khi gửi lại quá nhanh trong thời gian chờ")
    void sendEmailOtp_withinCooldown_throwsTooManyRequests() {
        EmailVerificationOtp recent = EmailVerificationOtp.builder()
                .id(1L)
                .userId(100L)
                .email("phunv@gmail.com")
                .otpHash("hash")
                .lastSentAt(fixedClock.instant().minusSeconds(20))
                .expiresAt(fixedClock.instant().plusSeconds(280))
                .failedAttempts(0)
                .build();
        when(userRepository.findById(100L)).thenReturn(Optional.of(usernameOnlyUser));
        when(userRepository.findByEmailIgnoreCase("phunv@gmail.com")).thenReturn(Optional.empty());
        when(otpRepository.findByUserIdAndPurpose(100L, EmailVerificationPurpose.EMAIL_BIND)).thenReturn(Optional.of(recent));

        SendEmailOtpRequest request = new SendEmailOtpRequest();
        request.setEmail("phunv@gmail.com");

        assertThatThrownBy(() -> service.sendEmailOtp(100L, request))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getStatus())
                .isEqualTo(HttpStatus.TOO_MANY_REQUESTS);

        verifyNoInteractions(emailOtpSender);
    }

    @Test
    @DisplayName("sendEmailOtp: trả 503 khi máy chủ SMTP gửi mail thất bại")
    void sendEmailOtp_whenSmtpFails_throwsServiceUnavailable() {
        when(userRepository.findById(100L)).thenReturn(Optional.of(usernameOnlyUser));
        when(userRepository.findByEmailIgnoreCase("phunv@gmail.com")).thenReturn(Optional.empty());
        when(otpRepository.findByUserIdAndPurpose(100L, EmailVerificationPurpose.EMAIL_BIND)).thenReturn(Optional.empty());
        when(secureRandom.nextInt(1_000_000)).thenReturn(123456);
        when(otpRepository.save(any(EmailVerificationOtp.class))).thenAnswer(inv -> inv.getArgument(0));
        doThrow(new RuntimeException("SMTP timeout")).when(emailOtpSender).sendVerificationEmail(any(), any(), any());

        SendEmailOtpRequest request = new SendEmailOtpRequest();
        request.setEmail("phunv@gmail.com");

        assertThatThrownBy(() -> service.sendEmailOtp(100L, request))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getStatus())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    @DisplayName("verifyEmailOtp: xác thực OTP đúng sẽ cập nhật email cho user và xóa bản ghi OTP")
    void verifyEmailOtp_validOtp_updatesUserEmailAndDeletesOtp() {
        when(userRepository.findById(100L)).thenReturn(Optional.of(usernameOnlyUser));
        when(userRepository.findByEmailIgnoreCase("phunv@gmail.com")).thenReturn(Optional.empty());
        when(otpRepository.findByUserIdAndPurpose(100L, EmailVerificationPurpose.EMAIL_BIND)).thenReturn(Optional.empty());
        when(secureRandom.nextInt(1_000_000)).thenReturn(654321);

        final EmailVerificationOtp[] stored = new EmailVerificationOtp[1];
        when(otpRepository.save(any(EmailVerificationOtp.class))).thenAnswer(inv -> {
            stored[0] = inv.getArgument(0);
            return stored[0];
        });

        SendEmailOtpRequest sendReq = new SendEmailOtpRequest();
        sendReq.setEmail("phunv@gmail.com");
        service.sendEmailOtp(100L, sendReq);

        when(otpRepository.findByUserIdAndPurpose(100L, EmailVerificationPurpose.EMAIL_BIND)).thenReturn(Optional.of(stored[0]));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        VerifyEmailOtpRequest verifyReq = new VerifyEmailOtpRequest();
        verifyReq.setEmail("phunv@gmail.com");
        verifyReq.setOtp("654321");

        UserProfileResponse profile = service.verifyEmailOtp(100L, verifyReq);

        assertThat(profile.getEmail()).isEqualTo("phunv@gmail.com");
        assertThat(usernameOnlyUser.getEmail()).isEqualTo("phunv@gmail.com");
        verify(otpRepository).delete(stored[0]);
    }

    @Test
    @DisplayName("verifyEmailOtp: nhập sai OTP sẽ tăng failedAttempts và báo lỗi ValidationException")
    void verifyEmailOtp_wrongOtp_incrementsAttemptsAndThrowsValidation() {
        EmailVerificationOtp stored = EmailVerificationOtp.builder()
                .id(1L)
                .userId(100L)
                .email("phunv@gmail.com")
                .otpHash("different-hash")
                .lastSentAt(fixedClock.instant().minusSeconds(10))
                .expiresAt(fixedClock.instant().plusSeconds(290))
                .failedAttempts(0)
                .build();
        when(userRepository.findById(100L)).thenReturn(Optional.of(usernameOnlyUser));
        when(otpRepository.findByUserIdAndPurpose(100L, EmailVerificationPurpose.EMAIL_BIND)).thenReturn(Optional.of(stored));

        VerifyEmailOtpRequest verifyReq = new VerifyEmailOtpRequest();
        verifyReq.setEmail("phunv@gmail.com");
        verifyReq.setOtp("000000");

        assertThatThrownBy(() -> service.verifyEmailOtp(100L, verifyReq))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("không chính xác");

        assertThat(stored.getFailedAttempts()).isEqualTo(1);
        verify(otpRepository).save(stored);
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("verifyEmailOtp: OTP hết hạn sẽ bị xóa và báo lỗi ValidationException")
    void verifyEmailOtp_expiredOtp_deletesRecordAndThrowsValidation() {
        EmailVerificationOtp expired = EmailVerificationOtp.builder()
                .id(1L)
                .userId(100L)
                .email("phunv@gmail.com")
                .otpHash("hash")
                .lastSentAt(fixedClock.instant().minusSeconds(400))
                .expiresAt(fixedClock.instant().minusSeconds(10))
                .failedAttempts(0)
                .build();
        when(userRepository.findById(100L)).thenReturn(Optional.of(usernameOnlyUser));
        when(otpRepository.findByUserIdAndPurpose(100L, EmailVerificationPurpose.EMAIL_BIND)).thenReturn(Optional.of(expired));

        VerifyEmailOtpRequest verifyReq = new VerifyEmailOtpRequest();
        verifyReq.setEmail("phunv@gmail.com");
        verifyReq.setOtp("123456");

        assertThatThrownBy(() -> service.verifyEmailOtp(100L, verifyReq))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("hết hạn");

        verify(otpRepository).delete(expired);
    }

    @Test
    @DisplayName("verifyEmailOtp: không tìm thấy user trả ResourceNotFoundException")
    void verifyEmailOtp_userNotFound_throwsNotFound() {
        when(userRepository.findById(999L)).thenReturn(Optional.empty());

        VerifyEmailOtpRequest verifyReq = new VerifyEmailOtpRequest();
        verifyReq.setEmail("phunv@gmail.com");
        verifyReq.setOtp("123456");

        assertThatThrownBy(() -> service.verifyEmailOtp(999L, verifyReq))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("sendPasswordChangeOtp: gửi mã OTP đổi mật khẩu khi nhập khớp email đã xác thực")
    void sendPasswordChangeOtp_matchingEmail_savesOtpAndSendsMail() {
        when(userRepository.findById(101L)).thenReturn(Optional.of(verifiedEmailUser));
        when(otpRepository.findByUserIdAndPurpose(101L, EmailVerificationPurpose.PASSWORD_CHANGE))
                .thenReturn(Optional.empty());
        when(secureRandom.nextInt(1_000_000)).thenReturn(778899);
        when(otpRepository.save(any(EmailVerificationOtp.class))).thenAnswer(inv -> inv.getArgument(0));

        SendEmailOtpRequest req = new SendEmailOtpRequest();
        req.setEmail("  PhuNV@Gmail.com ");

        SendEmailOtpResponse response = service.sendPasswordChangeOtp(101L, req);

        assertThat(response.getEmail()).isEqualTo("phunv@gmail.com");
        verify(emailOtpSender).sendVerificationEmail(eq("phunv@gmail.com"), contains("đổi mật khẩu"), contains("778899"));
    }

    @Test
    @DisplayName("sendPasswordChangeOtp: từ chối khi email nhập lại không khớp email đã xác thực")
    void sendPasswordChangeOtp_mismatchedEmail_throwsValidation() {
        when(userRepository.findById(101L)).thenReturn(Optional.of(verifiedEmailUser));

        SendEmailOtpRequest req = new SendEmailOtpRequest();
        req.setEmail("other@gmail.com");

        assertThatThrownBy(() -> service.sendPasswordChangeOtp(101L, req))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("không khớp");

        verifyNoInteractions(emailOtpSender);
    }

    @Test
    @DisplayName("changePassword: tài khoản có email xác thực đổi mật khẩu thành công khi đúng mật khẩu cũ + email + OTP Gmail")
    void changePassword_withVerifiedEmailAndValidOtp_updatesPasswordAndDeletesOtp() {
        when(userRepository.findById(101L)).thenReturn(Optional.of(verifiedEmailUser));
        when(otpRepository.findByUserIdAndPurpose(101L, EmailVerificationPurpose.PASSWORD_CHANGE))
                .thenReturn(Optional.empty());
        when(secureRandom.nextInt(1_000_000)).thenReturn(246810);

        final EmailVerificationOtp[] stored = new EmailVerificationOtp[1];
        when(otpRepository.save(any(EmailVerificationOtp.class))).thenAnswer(inv -> {
            stored[0] = inv.getArgument(0);
            return stored[0];
        });

        SendEmailOtpRequest sendReq = new SendEmailOtpRequest();
        sendReq.setEmail("phunv@gmail.com");
        service.sendPasswordChangeOtp(101L, sendReq);

        when(otpRepository.findByUserIdAndPurpose(101L, EmailVerificationPurpose.PASSWORD_CHANGE))
                .thenReturn(Optional.of(stored[0]));
        when(passwordEncoder.matches("OldPass123", "hashed-old")).thenReturn(true);
        when(passwordEncoder.matches("NewPass456", "hashed-old")).thenReturn(false);
        when(passwordEncoder.encode("NewPass456")).thenReturn("hashed-new");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        ChangePasswordRequest changeReq = new ChangePasswordRequest();
        changeReq.setCurrentPassword("OldPass123");
        changeReq.setNewPassword("NewPass456");
        changeReq.setEmail("phunv@gmail.com");
        changeReq.setOtp("246810");

        service.changePassword(101L, changeReq);

        assertThat(verifiedEmailUser.getPasswordHash()).isEqualTo("hashed-new");
        verify(otpRepository).delete(stored[0]);
        verify(userRepository).save(verifiedEmailUser);
    }

    @Test
    @DisplayName("changePassword: tài khoản đã có email nhưng thiếu mã OTP Gmail bị chặn")
    void changePassword_withVerifiedEmail_missingOtp_throwsValidation() {
        when(userRepository.findById(101L)).thenReturn(Optional.of(verifiedEmailUser));
        when(passwordEncoder.matches("OldPass123", "hashed-old")).thenReturn(true);
        when(passwordEncoder.matches("NewPass456", "hashed-old")).thenReturn(false);

        ChangePasswordRequest changeReq = new ChangePasswordRequest();
        changeReq.setCurrentPassword("OldPass123");
        changeReq.setNewPassword("NewPass456");
        changeReq.setEmail("phunv@gmail.com");
        changeReq.setOtp("");

        assertThatThrownBy(() -> service.changePassword(101L, changeReq))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("6 chữ số");

        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("changePassword: tài khoản chưa liên kết email đổi mật khẩu được bằng mật khẩu hiện tại")
    void changePassword_withoutEmail_updatesPasswordWithCurrentPasswordOnly() {
        when(userRepository.findById(100L)).thenReturn(Optional.of(usernameOnlyUser));
        when(passwordEncoder.matches("OldPass123", "hashed-old")).thenReturn(true);
        when(passwordEncoder.matches("NewPass456", "hashed-old")).thenReturn(false);
        when(passwordEncoder.encode("NewPass456")).thenReturn("hashed-new");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        ChangePasswordRequest changeReq = new ChangePasswordRequest();
        changeReq.setCurrentPassword("OldPass123");
        changeReq.setNewPassword("NewPass456");

        service.changePassword(100L, changeReq);

        assertThat(usernameOnlyUser.getPasswordHash()).isEqualTo("hashed-new");
        verify(userRepository).save(usernameOnlyUser);
    }
}
