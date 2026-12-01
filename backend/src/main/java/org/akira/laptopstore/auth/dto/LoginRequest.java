package org.akira.laptopstore.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class LoginRequest {
    @NotBlank(message = "Tên đăng nhập là bắt buộc")
    @Size(max = 40, message = "Tên đăng nhập tối đa 40 ký tự")
    private String username;

    @NotBlank(message = "Password is required")
    private String password;
}
