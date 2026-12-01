package org.akira.laptopstore.order.event;

/**
 * Sự kiện nội bộ phát ra trong cùng transaction khi đơn hàng chuyển sang trạng
 * thái CANCELLED
 * (do khách hủy, staff hủy hoặc quá hạn thanh toán online).
 * Module payment lắng nghe để đồng bộ hủy/hết hạn bản ghi Payment còn đang
 * PENDING,
 * và hoàn tiền vào StoreCredit cho đơn đã thanh toán (PAID) bị hủy.
 *
 * @param orderId                     ID đơn hàng bị hủy
 * @param userId                      ID chủ đơn, dùng để cộng StoreCredit khi
 *                                    hoàn tiền tự động
 * @param expired                     true nếu đơn bị tự động hủy do quá hạn
 *                                    thanh toán online
 * @param paidRefundHandledExternally true nếu việc hoàn tiền cho payment PAID
 *                                    đã được xử lý ở nơi khác
 *                                    (ví dụ luồng duyệt yêu cầu hoàn tiền),
 *                                    listener payment không được cộng lần nữa
 */
public record OrderCancelledEvent(
                Long orderId,
                Long userId,
                boolean expired,
                boolean paidRefundHandledExternally) {
}
