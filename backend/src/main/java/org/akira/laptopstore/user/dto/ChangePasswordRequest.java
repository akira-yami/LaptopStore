package org.akira.laptopstore.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ChangePasswordRequest {

    @NotBlank(message = "Mật khẩu hiện tại không được để trống")
    private String currentPassword;

    @NotBlank(message = "Mật khẩu mới không được để trống")
    @Size(min = 6, max = 100, message = "Mật khẩu mới phải từ 6 đến 100 ký tự")
    private String newPassword;

    /** Bắt buộc khi tài khoản đã liên kết/xác thực email. */
    private String email;

    /** Mã OTP 6 chữ số gửi qua Gmail, bắt buộc khi tài khoản đã xác thực email. */
    private String otp;
}
