package org.akira.laptopstore.user.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SendEmailOtpResponse {

    private String email;
    private long expiresInSeconds;
    private long resendCooldownSeconds;
    private String message;
}
