package org.akira.laptopstore.mail.listener;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.akira.laptopstore.mail.service.EmailService;
import org.akira.laptopstore.mail.template.OrderEmailTemplateBuilder;
import org.akira.laptopstore.mail.template.OrderEmailTemplateBuilder.EmailContent;
import org.akira.laptopstore.order.event.OrderCreatedEvent;
import org.akira.laptopstore.order.event.OrderStatusChangedEvent;
import org.akira.laptopstore.user.dto.UserProfileResponse;
import org.akira.laptopstore.user.service.UserService;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.util.StringUtils;

/**
 * Bộ lắng nghe sự kiện đơn hàng để gửi email thông báo tự động cho khách hàng.
 * - Tại sao thay đổi: Tách biệt hoàn toàn việc gửi email thông báo ra khỏi OrderServiceImpl thông qua Domain Event.
 * - Giữ theo cách cũ thì ảnh hưởng xấu gì: Nếu nhúng EmailService trực tiếp vào module order sẽ tạo phụ thuộc chéo
 *   dễ gây vòng lặp ArchUnit và làm chậm giao dịch đặt hàng/cập nhật trạng thái khi SMTP lag.
 * - Xử lý theo cách mới được lợi gì:
 *   + Dùng {@code AFTER_COMMIT} đảm bảo chỉ gửi email khi dữ liệu DB đã lưu thành công (không gửi thư ảo nếu rollback).
 *   + Dùng {@code @Async("mailTaskExecutor")} giúp API trả kết quả ngay lập tức và cô lập lỗi SMTP khỏi luồng nghiệp vụ.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderEmailNotificationListener {

    private final UserService userService;
    private final EmailService emailService;

    @Async("mailTaskExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onOrderCreated(OrderCreatedEvent event) {
        if (event == null || event.orderId() == null || event.userId() == null) {
            return;
        }
        try {
            UserProfileResponse profile = resolveCustomerProfile(event.userId());
            if (profile == null) {
                return;
            }
            EmailContent email = OrderEmailTemplateBuilder.buildOrderCreatedEmail(profile.getFullName(), event);
            emailService.sendHtmlEmail(profile.getEmail().trim(), email.subject(), email.htmlBody());
        } catch (Exception ex) {
            log.error("[EMAIL-ORDER] Lỗi không mong muốn khi gửi email xác nhận đơn orderId={}: {}",
                    event.orderId(), ex.getMessage(), ex);
        }
    }

    @Async("mailTaskExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onOrderStatusChanged(OrderStatusChangedEvent event) {
        if (event == null || event.orderId() == null || event.userId() == null || event.toStatus() == null) {
            return;
        }
        if (event.fromStatus() == event.toStatus()) {
            return;
        }
        try {
            UserProfileResponse profile = resolveCustomerProfile(event.userId());
            if (profile == null) {
                return;
            }
            EmailContent email = OrderEmailTemplateBuilder.buildOrderStatusChangedEmail(profile.getFullName(), event);
            emailService.sendHtmlEmail(profile.getEmail().trim(), email.subject(), email.htmlBody());
        } catch (Exception ex) {
            log.error("[EMAIL-ORDER] Lỗi không mong muốn khi gửi email cập nhật trạng thái orderId={} -> {}: {}",
                    event.orderId(), event.toStatus(), ex.getMessage(), ex);
        }
    }

    private UserProfileResponse resolveCustomerProfile(Long userId) {
        UserProfileResponse profile = userService.getProfile(userId);
        if (profile == null || !StringUtils.hasText(profile.getEmail())) {
            log.warn("[EMAIL-ORDER] Bỏ qua gửi email vì userId={} không có địa chỉ email hợp lệ", userId);
            return null;
        }
        return profile;
    }
}
