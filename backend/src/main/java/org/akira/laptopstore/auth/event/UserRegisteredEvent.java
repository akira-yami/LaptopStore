package org.akira.laptopstore.auth.event;

import java.time.Instant;

/**
 * Sự kiện nội bộ phát ra khi người dùng mới đăng ký tài khoản thành công.
 * Module mail lắng nghe AFTER_COMMIT để gửi email chào mừng tới người dùng.
 */
public record UserRegisteredEvent(
        Long userId,
        String email,
        String fullName,
        Instant registeredAt
) {
}
