package org.akira.laptopstore.user.service.impl;

import org.akira.laptopstore.exception.BusinessException;
import org.akira.laptopstore.exception.ResourceNotFoundException;
import org.akira.laptopstore.exception.ValidationException;
import org.akira.laptopstore.user.dto.SendEmailOtpRequest;
import org.akira.laptopstore.user.dto.SendEmailOtpResponse;
import org.akira.laptopstore.user.dto.UserProfileResponse;
import org.akira.laptopstore.user.dto.VerifyEmailOtpRequest;
import org.akira.laptopstore.user.entity.EmailVerificationOtp;
import org.akira.laptopstore.user.entity.Role;
import org.akira.laptopstore.user.entity.User;
import org.akira.laptopstore.user.repository.EmailVerificationOtpRepository;
import org.akira.laptopstore.user.repository.UserRepository;
import org.akira.laptopstore.user.service.UserEmailOtpSender;
import org.akira.laptopstore.user.service.UserEmailVerificationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.stream.Collectors;

@Service
public class UserEmailVerificationServiceImpl implements UserEmailVerificationService {

    private static final long OTP_TTL_SECONDS = 300L;
    private static final long RESEND_COOLDOWN_SECONDS = 60L;
    private static final int MAX_FAILED_ATTEMPTS = 5;

    private final UserRepository userRepository;
    private final EmailVerificationOtpRepository otpRepository;
    private final UserEmailOtpSender emailOtpSender;
    private final SecureRandom secureRandom;
    private final Clock clock;

    @Autowired
    public UserEmailVerificationServiceImpl(
            UserRepository userRepository,
            EmailVerificationOtpRepository otpRepository,
            UserEmailOtpSender emailOtpSender,
            SecureRandom secureRandom
    ) {
        this(userRepository, otpRepository, emailOtpSender, secureRandom, Clock.systemUTC());
    }

    public UserEmailVerificationServiceImpl(
            UserRepository userRepository,
            EmailVerificationOtpRepository otpRepository,
            UserEmailOtpSender emailOtpSender,
            SecureRandom secureRandom,
            Clock clock
    ) {
        this.userRepository = userRepository;
        this.otpRepository = otpRepository;
        this.emailOtpSender = emailOtpSender;
        this.secureRandom = secureRandom;
        this.clock = clock;
    }

    @Override
    @Transactional
    public SendEmailOtpResponse sendEmailOtp(Long userId, SendEmailOtpRequest request) {
        User user = findUserOrThrow(userId);
        String normalizedEmail = normalizeEmail(request != null ? request.getEmail() : null);

        if (user.getEmail() != null && user.getEmail().equalsIgnoreCase(normalizedEmail)) {
            throw new ValidationException("Email này đã được liên kết với tài khoản của bạn");
        }

        ensureEmailAvailable(userId, normalizedEmail);

        Instant now = clock.instant();
        EmailVerificationOtp record = otpRepository.findByUserId(userId).orElse(null);
        if (record != null && record.getLastSentAt() != null) {
            long elapsed = Duration.between(record.getLastSentAt(), now).getSeconds();
            if (elapsed < RESEND_COOLDOWN_SECONDS) {
                long remaining = RESEND_COOLDOWN_SECONDS - elapsed;
                throw new BusinessException(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "EMAIL_OTP_COOLDOWN",
                        "Vui lòng đợi " + remaining + " giây trước khi gửi lại mã xác thực"
                );
            }
        }

        String otp = String.format("%06d", secureRandom.nextInt(1_000_000));
        String otpHash = hashOtp(userId, normalizedEmail, otp);

        if (record == null) {
            record = EmailVerificationOtp.builder()
                    .userId(userId)
                    .createdAt(now)
                    .build();
        }
        record.setEmail(normalizedEmail);
        record.setOtpHash(otpHash);
        record.setExpiresAt(now.plusSeconds(OTP_TTL_SECONDS));
        record.setFailedAttempts(0);
        record.setLastSentAt(now);
        otpRepository.save(record);

        try {
            emailOtpSender.sendVerificationEmail(
                    normalizedEmail,
                    "[LaptopStore] Mã xác thực email tài khoản",
                    buildOtpEmailHtml(user, otp)
            );
        } catch (RuntimeException ex) {
            throw new BusinessException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "EMAIL_DELIVERY_FAILED",
                    "Không thể gửi mã xác thực tới Gmail lúc này. Vui lòng kiểm tra địa chỉ email hoặc thử lại sau."
            );
        }

        return SendEmailOtpResponse.builder()
                .email(normalizedEmail)
                .expiresInSeconds(OTP_TTL_SECONDS)
                .resendCooldownSeconds(RESEND_COOLDOWN_SECONDS)
                .message("Đã gửi mã xác thực 6 chữ số tới " + normalizedEmail)
                .build();
    }

    @Override
    @Transactional(noRollbackFor = {ValidationException.class, BusinessException.class})
    public UserProfileResponse verifyEmailOtp(Long userId, VerifyEmailOtpRequest request) {
        User user = findUserOrThrow(userId);
        String normalizedEmail = normalizeEmail(request != null ? request.getEmail() : null);
        String otp = request != null && request.getOtp() != null ? request.getOtp().trim() : "";

        EmailVerificationOtp record = otpRepository.findByUserId(userId)
                .orElseThrow(() -> new ValidationException("Không tìm thấy yêu cầu xác thực email. Vui lòng gửi mã mới."));

        if (!normalizedEmail.equalsIgnoreCase(record.getEmail())) {
            throw new ValidationException("Email xác thực không khớp với email đã nhận mã");
        }

        Instant now = clock.instant();
        if (now.isAfter(record.getExpiresAt())) {
            otpRepository.delete(record);
            throw new ValidationException("Mã xác thực đã hết hạn. Vui lòng yêu cầu gửi lại mã mới.");
        }

        if (record.getFailedAttempts() >= MAX_FAILED_ATTEMPTS) {
            otpRepository.delete(record);
            throw new BusinessException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "EMAIL_OTP_MAX_ATTEMPTS",
                    "Bạn đã nhập sai mã quá số lần cho phép. Vui lòng yêu cầu gửi lại mã mới."
            );
        }

        String candidateHash = hashOtp(userId, normalizedEmail, otp);
        boolean matched = MessageDigest.isEqual(
                candidateHash.getBytes(StandardCharsets.UTF_8),
                record.getOtpHash().getBytes(StandardCharsets.UTF_8)
        );
        if (!matched) {
            record.setFailedAttempts(record.getFailedAttempts() + 1);
            otpRepository.save(record);
            throw new ValidationException("Mã xác thực không chính xác. Vui lòng kiểm tra lại hộp thư Gmail.");
        }

        ensureEmailAvailable(userId, normalizedEmail);

        user.setEmail(normalizedEmail);
        User updated = userRepository.save(user);
        otpRepository.delete(record);
        return toProfileResponse(updated);
    }

    private void ensureEmailAvailable(Long userId, String normalizedEmail) {
        userRepository.findByEmailIgnoreCase(normalizedEmail)
                .filter(existing -> !existing.getId().equals(userId))
                .ifPresent(existing -> {
                    throw new BusinessException(
                            HttpStatus.CONFLICT,
                            "EMAIL_ALREADY_IN_USE",
                            "Địa chỉ email này đã được liên kết với một tài khoản khác"
                    );
                });
    }

    private User findUserOrThrow(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
    }

    private String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new ValidationException("Email không được để trống");
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String hashOtp(Long userId, String normalizedEmail, String otp) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest((userId + ":" + normalizedEmail + ":" + otp).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm not available", ex);
        }
    }

    private String buildOtpEmailHtml(User user, String otp) {
        String displayName = (user.getFullName() != null && !user.getFullName().isBlank())
                ? user.getFullName().trim()
                : user.getUsername();
        return """
                <div style="font-family:Segoe UI,Arial,sans-serif;max-width:520px;margin:0 auto;padding:24px;border:1px solid #e5e7eb;border-radius:12px;">
                  <h2 style="margin:0 0 12px;color:#111827;">Xác thực địa chỉ Email — LaptopStore</h2>
                  <p style="color:#374151;line-height:1.6;">Xin chào <strong>%s</strong>,</p>
                  <p style="color:#374151;line-height:1.6;">Bạn vừa yêu cầu thêm địa chỉ email này vào tài khoản <strong>%s</strong>. Vui lòng nhập mã xác thực 6 chữ số dưới đây:</p>
                  <div style="margin:20px 0;padding:16px;background:#fff7ed;border:1px dashed #fb923c;border-radius:10px;text-align:center;">
                    <span style="font-size:28px;font-weight:700;letter-spacing:8px;color:#c2410c;">%s</span>
                  </div>
                  <p style="color:#6b7280;font-size:13px;">Mã xác thực có hiệu lực trong <strong>5 phút</strong>. Nếu bạn không thực hiện yêu cầu này, hãy bỏ qua email này.</p>
                </div>
                """.formatted(escapeHtml(displayName), escapeHtml(user.getUsername()), otp);
    }

    private String escapeHtml(String input) {
        if (input == null) {
            return "";
        }
        return input
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private UserProfileResponse toProfileResponse(User user) {
        return UserProfileResponse.builder()
                .id(user.getId())
                .username(user.getUsername())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .phone(user.getPhone())
                .avatarUrl(user.getAvatarUrl())
                .status(user.getStatus())
                .roles(user.getRoles().stream().map(Role::getName).collect(Collectors.toSet()))
                .createdAt(user.getCreatedAt())
                .build();
    }
}
