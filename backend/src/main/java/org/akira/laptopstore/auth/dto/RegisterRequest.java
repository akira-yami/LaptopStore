package org.akira.laptopstore.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.akira.laptopstore.common.validation.ValidVietnamPhone;

@Getter
@Setter
public class RegisterRequest {
    @NotBlank(message = "Tên đăng nhập là bắt buộc")
    @Pattern(regexp = "[a-zA-Z0-9][a-zA-Z0-9._-]{2,39}",
            message = "Tên đăng nhập gồm 3–40 ký tự, bắt đầu bằng chữ hoặc số và chỉ dùng chữ cái không dấu, số, dấu chấm, gạch dưới hoặc gạch ngang")
    private String username;

    @NotBlank(message = "Password is required")
    @Size(min = 6, message = "Password must be at least 6 characters")
    private String password;

    @NotBlank(message = "Full name is required")
    @Size(max = 150)
    private String fullName;

    @Size(max = 20)
    @ValidVietnamPhone
    private String phone;
}
