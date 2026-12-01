package org.akira.laptopstore.user.dto;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.akira.laptopstore.common.validation.ValidVietnamPhone;

@Getter
@Setter
public class UpdateProfileRequest {
    @Size(max = 150, message = "Full name cannot exceed 150 characters")
    private String fullName;

    @Size(max = 20, message = "Phone cannot exceed 20 characters")
    @ValidVietnamPhone
    private String phone;
}
