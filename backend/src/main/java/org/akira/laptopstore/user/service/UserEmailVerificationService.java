package org.akira.laptopstore.user.service;

import org.akira.laptopstore.user.dto.ChangePasswordRequest;
import org.akira.laptopstore.user.dto.SendEmailOtpRequest;
import org.akira.laptopstore.user.dto.SendEmailOtpResponse;
import org.akira.laptopstore.user.dto.UserProfileResponse;
import org.akira.laptopstore.user.dto.VerifyEmailOtpRequest;

public interface UserEmailVerificationService {

    SendEmailOtpResponse sendEmailOtp(Long userId, SendEmailOtpRequest request);

    UserProfileResponse verifyEmailOtp(Long userId, VerifyEmailOtpRequest request);

    SendEmailOtpResponse sendPasswordChangeOtp(Long userId, SendEmailOtpRequest request);

    void changePassword(Long userId, ChangePasswordRequest request);
}
