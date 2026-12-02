package org.akira.laptopstore.integration;

import org.mockito.Mockito;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.mail.javamail.JavaMailSender;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;

/**
 * Thay JavaMailSender bằng mock no-op ngay từ lúc context khởi động, để integration test
 * không bao giờ chạm tới SMTP thật (listener đổi trạng thái đơn gửi mail bất đồng bộ).
 */
@TestConfiguration(proxyBeanMethods = false)
public class NoOpMailTestConfig {

    @Bean
    @Primary
    JavaMailSender javaMailSender() {
        JavaMailSender sender = Mockito.mock(JavaMailSender.class);
        Mockito.when(sender.createMimeMessage())
                .thenAnswer(inv -> new MimeMessage((Session) null));
        return sender;
    }
}
