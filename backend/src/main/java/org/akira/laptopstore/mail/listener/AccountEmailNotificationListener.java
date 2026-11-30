package org.akira.laptopstore.mail.listener;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.akira.laptopstore.auth.event.UserRegisteredEvent;
import org.akira.laptopstore.mail.service.EmailService;
import org.akira.laptopstore.mail.template.OrderEmailTemplateBuilder;
import org.akira.laptopstore.mail.template.OrderEmailTemplateBuilder.EmailContent;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.util.StringUtils;

/**
 * Bộ lắng nghe sự kiện đăng ký tài khoản để gửi email chào mừng người dùng mới.
 * Chạy bất đồng bộ sau khi giao dịch đăng ký tài khoản đã commit thành công.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AccountEmailNotificationListener {

    private final EmailService emailService;

    @Async("mailTaskExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onUserRegistered(UserRegisteredEvent event) {
        if (event == null || !StringUtils.hasText(event.email())) {
            return;
        }
        try {
            EmailContent email = OrderEmailTemplateBuilder.buildWelcomeEmail(event.fullName());
            emailService.sendHtmlEmail(event.email().trim(), email.subject(), email.htmlBody());
        } catch (Exception ex) {
            log.error("[EMAIL-AUTH] Lỗi không mong muốn khi gửi email chào mừng tới userId={}: {}",
                    event.userId(), ex.getMessage(), ex);
        }
    }
}
