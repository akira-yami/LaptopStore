package org.akira.laptopstore.mail.service;

import lombok.RequiredArgsConstructor;
import org.akira.laptopstore.user.service.UserEmailOtpSender;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SmtpUserEmailOtpSender implements UserEmailOtpSender {

    private final EmailService emailService;

    @Override
    public void sendVerificationEmail(String to, String subject, String htmlBody) {
        boolean sent = emailService.sendHtmlEmail(to, subject, htmlBody);
        if (!sent) {
            throw new IllegalStateException("SMTP email delivery failed for recipient: " + to);
        }
    }
}
