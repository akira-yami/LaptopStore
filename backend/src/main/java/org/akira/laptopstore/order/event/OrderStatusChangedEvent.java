package org.akira.laptopstore.order.event;

import org.akira.laptopstore.order.entity.enums.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Sự kiện nội bộ phát ra khi trạng thái đơn hàng thay đổi
 * (nhân viên cập nhật, thanh toán online thành công, khách hủy, quá hạn hoặc hoàn trả).
 * Module mail lắng nghe AFTER_COMMIT để gửi email thông báo cho khách hàng.
 */
public record OrderStatusChangedEvent(
        Long orderId,
        String orderCode,
        Long userId,
        OrderStatus fromStatus,
        OrderStatus toStatus,
        BigDecimal totalAmount,
        String note,
        Instant changedAt
) {
}
