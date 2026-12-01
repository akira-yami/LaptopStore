package org.akira.laptopstore.payment.service.Impl;

import java.time.Duration;
import java.time.Instant;

import org.akira.laptopstore.order.event.OrderCancelledEvent;
import org.akira.laptopstore.order.event.OrderCreatedEvent;
import org.akira.laptopstore.payment.entity.Payment;
import org.akira.laptopstore.payment.enums.PaymentMethod;
import org.akira.laptopstore.payment.enums.PaymentStatus;
import org.akira.laptopstore.payment.repository.PaymentRepository;
import org.akira.laptopstore.payment.service.StoreCreditService;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Lắng nghe sự kiện vòng đời đơn hàng trong cùng transaction để đồng bộ dữ liệu
 * Payment
 * mà không tạo phụ thuộc ngược từ module order sang module payment.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderLifecyclePaymentListener {

    private static final Duration ONLINE_PAYMENT_DEADLINE = Duration.ofMinutes(15);

    private final PaymentRepository paymentRepository;
    private final StoreCreditService storeCreditService;

    /**
     * Khởi tạo bản ghi Payment khi tạo đơn và trừ số dư nếu đơn thanh toán bằng
     * StoreCredit.
     */
    @EventListener
    public void onOrderCreated(OrderCreatedEvent event) {
        if (event == null || event.orderId() == null || event.paymentMethod() == null) {
            return;
        }
        if (paymentRepository.existsByOrderId(event.orderId())) {
            return;
        }

        PaymentMethod method = switch (event.paymentMethod()) {
            case COD -> PaymentMethod.COD;
            case VNPAY -> PaymentMethod.VNPAY;
            case STORE_CREDIT -> PaymentMethod.STORE_CREDIT;
        };
        PaymentStatus status = PaymentStatus.PENDING;
        if (method == PaymentMethod.STORE_CREDIT) {
            storeCreditService.payForOrder(event.userId(), event.orderId(), event.totalAmount());
            status = PaymentStatus.PAID;
        }
        Instant createdAt = event.createdAt() != null ? event.createdAt() : Instant.now();
        Instant expiresAt = method == PaymentMethod.VNPAY
                ? createdAt.plus(ONLINE_PAYMENT_DEADLINE)
                : null;

        Payment payment = Payment.builder()
                .orderId(event.orderId())
                .method(method)
                .amount(event.totalAmount())
                .status(status)
                .expiresAt(expiresAt)
                .build();
        paymentRepository.save(payment);
    }

    /**
     * Đồng bộ trạng thái Payment khi đơn hàng bị hủy hoặc hết hạn thanh toán
     * online:
     * - Payment còn PENDING: hết hạn -> FAILED, hủy chủ động -> CANCELLED.
     * - Payment đã PAID (VNPAY/STORE_CREDIT) mà đơn bị hủy: hoàn tiền vào
     * StoreCredit và chuyển Payment sang REFUNDED,
     * trừ khi việc hoàn tiền đã được xử lý ở luồng duyệt yêu cầu hoàn tiền
     * (paidRefundHandledExternally = true).
     */
    @EventListener
    public void onOrderCancelled(OrderCancelledEvent event) {
        if (event == null || event.orderId() == null) {
            return;
        }
        paymentRepository.findByOrderIdForUpdate(event.orderId()).ifPresent(payment -> {
            if (payment.getStatus() == PaymentStatus.PENDING) {
                PaymentStatus nextStatus = event.expired() ? PaymentStatus.FAILED : PaymentStatus.CANCELLED;
                payment.setStatus(nextStatus);
                payment.setUpdatedAt(Instant.now());
                paymentRepository.save(payment);
                log.info("Đã đồng bộ Payment paymentId={} của đơn orderId={} sang trạng thái {}",
                        payment.getId(), event.orderId(), nextStatus);
                return;
            }

            // Đơn đã thanh toán bị hủy: hoàn tiền vào ví, trừ khi luồng duyệt hoàn tiền đã
            // lo phần tiền.
            if (payment.getStatus() == PaymentStatus.PAID
                    && !event.expired()
                    && !event.paidRefundHandledExternally()
                    && event.userId() != null) {
                boolean credited = storeCreditService.creditCancellation(
                        event.userId(), event.orderId(), payment.getAmount());
                if (credited) {
                    payment.setStatus(PaymentStatus.REFUNDED);
                    payment.setUpdatedAt(Instant.now());
                    paymentRepository.save(payment);
                    log.info(
                            "Đã hoàn {} vào StoreCredit và chuyển Payment paymentId={} của đơn orderId={} sang REFUNDED",
                            payment.getAmount(), payment.getId(), event.orderId());
                }
            }
        });
    }
}
