package org.akira.laptopstore.order.event;

import org.akira.laptopstore.order.entity.enums.CheckoutPaymentMethod;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Sự kiện nội bộ phát ra trong cùng transaction khi đơn hàng vừa được tạo thành công.
 * - Module payment lắng nghe trong cùng transaction để ghi bản thanh toán và xử lý StoreCredit.
 * - Module mail lắng nghe AFTER_COMMIT để gửi email xác nhận đặt hàng tới khách hàng.
 */
public record OrderCreatedEvent(
        Long orderId,
        String orderCode,
        Long userId,
        CheckoutPaymentMethod paymentMethod,
        BigDecimal totalAmount,
        Instant createdAt
) {
    /**
     * Constructor tương thích ngược cho các caller/test cũ chưa truyền orderCode.
     */
    public OrderCreatedEvent(
            Long orderId,
            Long userId,
            CheckoutPaymentMethod paymentMethod,
            BigDecimal totalAmount,
            Instant createdAt
    ) {
        this(orderId, null, userId, paymentMethod, totalAmount, createdAt);
    }
}
