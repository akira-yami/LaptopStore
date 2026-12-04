package org.akira.laptopstore.mail.service.impl;

import org.akira.laptopstore.mail.service.EmailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

class BrevoMailClientTest {
    private static final String SEND_URL = "https://api.brevo.com/v3/smtp/email";
    private static final String API_KEY = "test-key";
    private static final String SENDER = "sender@example.com";
    private static final String DEFAULT_RECIPIENT = "admin@example.com";

    private MockRestServiceServer server;
    private JavaMailSender smtp;
    private EmailService emailService;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        BrevoMailClient brevo = new BrevoMailClient(builder.build(), API_KEY, SENDER);
        smtp = mock(JavaMailSender.class);
        emailService = new EmailServiceImpl(smtp, Optional.of(brevo), SENDER, DEFAULT_RECIPIENT);
    }

    @Test
    void postsOtpHtmlToBrevo() {
        server.expect(requestTo(SEND_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("api-key", API_KEY))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        {
                          "sender": {"name": "LaptopStore", "email": "sender@example.com"},
                          "to": [{"email": "customer@example.com"}],
                          "subject": "Mã xác thực",
                          "htmlContent": "<p>Mã OTP thử nghiệm</p>"
                        }
                        """, JsonCompareMode.STRICT))
                .andRespond(withStatus(HttpStatus.CREATED)
                        .contentType(MediaType.APPLICATION_JSON).body("{\"messageId\":\"<test@brevo.example>\"}"));

        assertThat(emailService.sendHtmlEmail(" customer@example.com ", "Mã xác thực", "<p>Mã OTP thử nghiệm</p>"))
                .isTrue();
        server.verify();
        verifyNoInteractions(smtp);
    }

    @Test
    void postsPlainTextToDefaultRecipient() {
        server.expect(requestTo(SEND_URL))
                .andExpect(content().json("""
                        {
                          "sender": {"name": "LaptopStore", "email": "sender@example.com"},
                          "to": [{"email": "admin@example.com"}],
                          "subject": "Thử gửi",
                          "textContent": "Nội dung kiểm thử"
                        }
                        """, JsonCompareMode.STRICT))
                .andRespond(withStatus(HttpStatus.CREATED)
                        .contentType(MediaType.APPLICATION_JSON).body("{\"messageId\":\"<test@brevo.example>\"}"));

        assertThat(emailService.sendSimpleEmail(" ", "Thử gửi", "Nội dung kiểm thử")).isTrue();
        server.verify();
        verifyNoInteractions(smtp);
    }

    @Test
    void returnsFailureWithoutUsingSmtpWhenBrevoRejectsAnEmail() {
        server.expect(requestTo(SEND_URL)).andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThat(emailService.sendHtmlEmail(DEFAULT_RECIPIENT, "Thử gửi", "<p>Nội dung kiểm thử</p>"))
                .isFalse();
        server.verify();
        verifyNoInteractions(smtp);
    }

    @Test
    void enablesBrevoOnlyWhenConfigured() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
                .withUserConfiguration(EmailServiceImpl.class, BrevoMailClient.class)
                .withBean(JavaMailSender.class, () -> smtp);

        runner.run(context -> assertThat(context).doesNotHaveBean(BrevoMailClient.class));
        runner.withPropertyValues(
                "app.mail.provider=brevo",
                "app.mail.brevo.api-key=" + API_KEY,
                "app.mail.brevo.sender-email=" + SENDER)
                .run(context -> assertThat(context).hasSingleBean(BrevoMailClient.class).hasSingleBean(EmailService.class));
    }
}
