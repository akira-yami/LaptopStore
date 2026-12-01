package org.akira.laptopstore.user.service;

public interface UserEmailOtpSender {

    void sendVerificationEmail(String to, String subject, String htmlBody);
}
