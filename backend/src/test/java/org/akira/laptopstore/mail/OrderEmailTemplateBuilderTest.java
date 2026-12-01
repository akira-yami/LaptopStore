package org.akira.laptopstore.mail;

import org.akira.laptopstore.mail.template.OrderEmailTemplateBuilder;
import org.akira.laptopstore.order.entity.enums.CheckoutPaymentMethod;
import org.akira.laptopstore.order.entity.enums.OrderStatus;
import org.akira.laptopstore.order.event.OrderCreatedEvent;
import org.akira.laptopstore.order.event.OrderStatusChangedEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class OrderEmailTemplateBuilderTest {

    @Test
    @DisplayName("Tạo nội dung HTML xác nhận đặt hàng mới (OrderCreatedEvent) đầy đủ thông tin")
    void buildOrderCreatedEmail_ShouldContainOrderCodeAmountAndPaymentMethod() {
        OrderCreatedEvent event = new OrderCreatedEvent(
                101L,
                "ORD-20261130-001",
                42L,
                CheckoutPaymentMethod.VNPAY,
                new BigDecimal("25990000"),
                Instant.parse("2026-11-30T04:00:00Z")
        );

        OrderEmailTemplateBuilder.EmailContent content =
                OrderEmailTemplateBuilder.buildOrderCreatedEmail("Nguyễn Văn A", event);

        assertTrue(content.subject().contains("ORD-20261130-001"));
        assertTrue(content.htmlBody().contains("Nguyễn Văn A"));
        assertTrue(content.htmlBody().contains("ORD-20261130-001"));
        assertTrue(content.htmlBody().contains("25.990.000"));
        assertTrue(content.htmlBody().contains("VNPay"));
    }

    @ParameterizedTest
    @EnumSource(OrderStatus.class)
    @DisplayName("Render email cập nhật trạng thái cho tất cả OrderStatus không lỗi và chứa mã đơn")
    void buildOrderStatusChangedEmail_ShouldSupportAllOrderStatuses(OrderStatus targetStatus) {
        OrderStatusChangedEvent event = new OrderStatusChangedEvent(
                202L,
                "ORD-20261130-202",
                9L,
                OrderStatus.CONFIRMED,
                targetStatus,
                new BigDecimal("18500000"),
                "Ghi chú giao hàng",
                Instant.parse("2026-11-30T05:00:00Z")
        );

        OrderEmailTemplateBuilder.EmailContent content =
                OrderEmailTemplateBuilder.buildOrderStatusChangedEmail("Trần Thị B", event);

        assertNotNull(content.subject());
        assertFalse(content.subject().isBlank());
        assertTrue(content.subject().contains("ORD-20261130-202"));
        assertTrue(content.htmlBody().contains("Trần Thị B"));
        assertTrue(content.htmlBody().contains("Ghi chú giao hàng"));
    }

    @Test
    @DisplayName("Phải escape HTML các ký tự nguy hiểm trong tên khách hàng và ghi chú để chống XSS")
    void buildOrderStatusChangedEmail_ShouldEscapeHtmlSpecialCharacters() {
        OrderStatusChangedEvent event = new OrderStatusChangedEvent(
                303L,
                "ORD-<script>alert(1)</script>",
                9L,
                OrderStatus.SHIPPING,
                OrderStatus.CANCELLED,
                new BigDecimal("12000000"),
                "<img src=x onerror=alert(1)>",
                Instant.now()
        );

        OrderEmailTemplateBuilder.EmailContent content =
                OrderEmailTemplateBuilder.buildOrderStatusChangedEmail("<b>Hacker</b>", event);

        assertFalse(content.htmlBody().contains("<script>"));
        assertFalse(content.htmlBody().contains("<img src=x"));
        assertFalse(content.htmlBody().contains("<b>Hacker</b>"));
        assertTrue(content.htmlBody().contains("&lt;b&gt;Hacker&lt;/b&gt;"));
    }

    @Test
    @DisplayName("Fallback sang mã #orderId khi orderCode bị null và xử lý null totalAmount an toàn")
    void buildOrderCreatedEmail_ShouldFallbackToOrderId_WhenOrderCodeNull() {
        OrderCreatedEvent event = new OrderCreatedEvent(
                777L,
                null,
                42L,
                CheckoutPaymentMethod.COD,
                null,
                Instant.now()
        );

        OrderEmailTemplateBuilder.EmailContent content =
                OrderEmailTemplateBuilder.buildOrderCreatedEmail(null, event);

        assertTrue(content.subject().contains("#777"));
        assertTrue(content.htmlBody().contains("Quý khách"));
        assertTrue(content.htmlBody().contains("#777"));
    }
}
