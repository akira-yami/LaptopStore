package org.akira.laptopstore.mail.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MailUserEmailOtpSenderTest {

    @Mock
    private EmailService emailService;

    @InjectMocks
    private MailUserEmailOtpSender sender;

    @Test
    @DisplayName("sendVerificationEmail: thành công khi EmailService trả true")
    void sendVerificationEmail_whenSent_succeeds() {
        when(emailService.sendHtmlEmail("user@gmail.com", "Subject", "<p>123456</p>")).thenReturn(true);

        assertThatCode(() -> sender.sendVerificationEmail("user@gmail.com", "Subject", "<p>123456</p>"))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("sendVerificationEmail: ném IllegalStateException khi EmailService trả false")
    void sendVerificationEmail_whenFailed_throwsException() {
        when(emailService.sendHtmlEmail("user@gmail.com", "Subject", "<p>123456</p>")).thenReturn(false);

        assertThatThrownBy(() -> sender.sendVerificationEmail("user@gmail.com", "Subject", "<p>123456</p>"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("OTP email delivery failed");
    }
}
