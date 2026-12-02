package org.akira.laptopstore.integration.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.akira.laptopstore.exception.BusinessException;
import org.akira.laptopstore.exception.ValidationException;
import org.akira.laptopstore.integration.AbstractPostgresIT;
import org.akira.laptopstore.order.entity.Order;
import org.akira.laptopstore.order.entity.enums.CheckoutPaymentMethod;
import org.akira.laptopstore.order.entity.enums.OrderStatus;
import org.akira.laptopstore.order.event.OrderCancelledEvent;
import org.akira.laptopstore.order.event.OrderCreatedEvent;
import org.akira.laptopstore.order.repository.OrderRepository;
import org.akira.laptopstore.order.service.OrderService;
import org.akira.laptopstore.payment.entity.Payment;
import org.akira.laptopstore.payment.enums.PaymentMethod;
import org.akira.laptopstore.payment.enums.PaymentStatus;
import org.akira.laptopstore.payment.enums.RefundRequestStatus;
import org.akira.laptopstore.payment.repository.PaymentRepository;
import org.akira.laptopstore.payment.repository.RefundRequestRepository;
import org.akira.laptopstore.payment.service.RefundRequestService;
import org.akira.laptopstore.payment.service.StoreCreditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Integration test hoàn tiền (RefundRequest), StoreCredit và đồng bộ Payment khi đơn bị hủy.
 *
 * Không @Transactional ở cấp class: các service dùng SELECT ... FOR UPDATE và transaction riêng,
 * nên dữ liệu phải commit thật. Mỗi test tự tạo user/order riêng nên không cần dọn.
 */
class RefundAndStoreCreditIT extends AbstractPostgresIT {

    private static final BigDecimal AMOUNT = new BigDecimal("1500000.00");

    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    TransactionTemplate tx;
    @Autowired
    ApplicationEventPublisher events;
    @Autowired
    OrderRepository orderRepository;
    @Autowired
    PaymentRepository paymentRepository;
    @Autowired
    RefundRequestRepository refundRepository;
    @Autowired
    RefundRequestService refundService;
    @Autowired
    StoreCreditService storeCreditService;
    @Autowired
    OrderService orderService;

    private Long userId;
    private Long adminId;

    @BeforeEach
    void createUsers() {
        userId = newUser();
        adminId = newUser();
    }

    // ================================================================ gửi yêu cầu hoàn tiền

    @Test
    void submit_paidConfirmedOrder_createsPendingRequest_andHoldsOrder() {
        Long orderId = seedOrder(OrderStatus.CONFIRMED, PaymentMethod.VNPAY, PaymentStatus.PAID);

        var response = refundService.submit(userId, orderId, "Đổi ý, muốn hủy", null);

        assertThat(response.status()).isEqualTo(RefundRequestStatus.PENDING);
        assertThat(response.amount()).isEqualByComparingTo(AMOUNT);
        assertThat(response.creditedToStoreCredit()).isFalse();
        assertThat(orderRepository.findById(orderId).orElseThrow().isRefundHold()).isTrue();
        assertThat(walletEntries(userId)).isZero();
    }

    @Test
    void submit_secondRequestWhileOnePending_isRejected() {
        Long orderId = seedOrder(OrderStatus.CONFIRMED, PaymentMethod.VNPAY, PaymentStatus.PAID);
        refundService.submit(userId, orderId, "Lần 1", null);

        assertThatThrownBy(() -> refundService.submit(userId, orderId, "Lần 2", null))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode()).isEqualTo("REFUND_REQUEST_EXISTS");

        assertThat(refundCount(orderId)).isEqualTo(1);
    }

    @Test
    void submit_byAnotherUser_isDenied() {
        Long orderId = seedOrder(OrderStatus.CONFIRMED, PaymentMethod.VNPAY, PaymentStatus.PAID);

        assertThatThrownBy(() -> refundService.submit(adminId, orderId, "Không phải đơn của tôi", null))
                .isInstanceOf(AccessDeniedException.class);

        assertThat(refundCount(orderId)).isZero();
    }

    @Test
    void submit_orderStatusNotEligible_isRejected() {
        Long pendingPayment = seedOrder(OrderStatus.PENDING_PAYMENT, PaymentMethod.VNPAY, PaymentStatus.PENDING);
        Long waitingConfirmation = seedOrder(OrderStatus.WAITING_CONFIRMATION, PaymentMethod.COD, PaymentStatus.PENDING);
        Long shipping = seedOrder(OrderStatus.SHIPPING, PaymentMethod.VNPAY, PaymentStatus.PAID);

        for (Long orderId : List.of(pendingPayment, waitingConfirmation, shipping)) {
            assertThatThrownBy(() -> refundService.submit(userId, orderId, "Muốn hoàn", null))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getCode()).isEqualTo("REFUND_NOT_ALLOWED_FOR_STATUS");
            assertThat(refundCount(orderId)).isZero();
        }
    }

    @Test
    void submit_blankOrTooLongReason_isRejected_andOrderNotHeld() {
        Long orderId = seedOrder(OrderStatus.CONFIRMED, PaymentMethod.VNPAY, PaymentStatus.PAID);

        assertThatThrownBy(() -> refundService.submit(userId, orderId, "   ", null))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> refundService.submit(userId, orderId, "x".repeat(1001), null))
                .isInstanceOf(ValidationException.class);

        assertThat(refundCount(orderId)).isZero();
        assertThat(orderRepository.findById(orderId).orElseThrow().isRefundHold()).isFalse();
    }

    // ================================================================ duyệt hoàn tiền

    @Test
    void approve_preDeliveryPaidOrder_cancelsOrder_refundsPayment_creditsWalletOnce() {
        Long orderId = seedOrder(OrderStatus.CONFIRMED, PaymentMethod.VNPAY, PaymentStatus.PAID);
        Long requestId = refundService.submit(userId, orderId, "Đổi ý", null).id();

        var response = refundService.review(adminId, requestId, true, "OK");

        assertThat(response.status()).isEqualTo(RefundRequestStatus.APPROVED);
        assertThat(response.creditedToStoreCredit()).isTrue();
        assertThat(response.reviewedByUserId()).isEqualTo(adminId);

        Order order = orderRepository.findById(orderId).orElseThrow();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(order.isRefundHold()).isFalse();
        assertThat(payment(orderId).getStatus()).isEqualTo(PaymentStatus.REFUNDED);

        assertThat(balance(userId)).isEqualByComparingTo(AMOUNT);
        // Listener hủy đơn không được cộng thêm lần nữa (paidRefundHandledExternally = true).
        assertThat(walletEntries(userId)).isEqualTo(1);
        assertThat(entryKinds(userId)).containsExactly("REFUND");
    }

    @Test
    void approve_deliveredOrder_returnsOrder_refundsPayment_creditsWallet() {
        Long orderId = seedOrder(OrderStatus.DELIVERED, PaymentMethod.VNPAY, PaymentStatus.PAID);
        Long requestId = refundService.submit(userId, orderId, "Sản phẩm lỗi", null).id();

        refundService.review(adminId, requestId, true, "Chấp nhận trả hàng");

        assertThat(orderRepository.findById(orderId).orElseThrow().getStatus()).isEqualTo(OrderStatus.RETURNED);
        assertThat(payment(orderId).getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(balance(userId)).isEqualByComparingTo(AMOUNT);
        assertThat(walletEntries(userId)).isEqualTo(1);
    }

    @Test
    void approve_whenPaymentNotPaid_cancelsOrder_butCreditsNothing() {
        // COD chưa thu tiền: duyệt hủy đơn nhưng không có tiền để hoàn vào ví.
        Long orderId = seedOrder(OrderStatus.CONFIRMED, PaymentMethod.COD, PaymentStatus.PENDING);
        Long requestId = refundService.submit(userId, orderId, "Không muốn nhận", null).id();

        var response = refundService.review(adminId, requestId, true, null);

        assertThat(response.creditedToStoreCredit()).isFalse();
        assertThat(orderRepository.findById(orderId).orElseThrow().getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(walletEntries(userId)).isZero();
        assertThat(balance(userId)).isZero();
    }

    @Test
    void reject_requiresNote_releasesHold_andDoesNotRefund() {
        Long orderId = seedOrder(OrderStatus.CONFIRMED, PaymentMethod.VNPAY, PaymentStatus.PAID);
        Long requestId = refundService.submit(userId, orderId, "Đổi ý", null).id();

        assertThatThrownBy(() -> refundService.review(adminId, requestId, false, "  "))
                .isInstanceOf(ValidationException.class);
        assertThat(refundRepository.findById(requestId).orElseThrow().getStatus())
                .isEqualTo(RefundRequestStatus.PENDING);

        var response = refundService.review(adminId, requestId, false, "Không đủ điều kiện");

        assertThat(response.status()).isEqualTo(RefundRequestStatus.REJECTED);
        assertThat(response.creditedToStoreCredit()).isFalse();
        Order order = orderRepository.findById(orderId).orElseThrow();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(order.isRefundHold()).isFalse();
        assertThat(payment(orderId).getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(walletEntries(userId)).isZero();
    }

    @Test
    void afterRejection_userCanSubmitAgain() {
        Long orderId = seedOrder(OrderStatus.CONFIRMED, PaymentMethod.VNPAY, PaymentStatus.PAID);
        Long first = refundService.submit(userId, orderId, "Lần 1", null).id();
        refundService.review(adminId, first, false, "Thiếu minh chứng");

        var second = refundService.submit(userId, orderId, "Lần 2 có thêm thông tin", null);

        assertThat(second.id()).isNotEqualTo(first);
        assertThat(second.status()).isEqualTo(RefundRequestStatus.PENDING);
        assertThat(refundCount(orderId)).isEqualTo(2);
    }

    @Test
    void review_sameDecisionTwice_isIdempotent_creditsOnce() {
        Long orderId = seedOrder(OrderStatus.CONFIRMED, PaymentMethod.VNPAY, PaymentStatus.PAID);
        Long requestId = refundService.submit(userId, orderId, "Đổi ý", null).id();

        refundService.review(adminId, requestId, true, null);
        var again = refundService.review(adminId, requestId, true, null);

        assertThat(again.status()).isEqualTo(RefundRequestStatus.APPROVED);
        assertThat(walletEntries(userId)).isEqualTo(1);
        assertThat(balance(userId)).isEqualByComparingTo(AMOUNT);
    }

    @Test
    void review_oppositeDecisionAfterReview_isConflict() {
        Long orderId = seedOrder(OrderStatus.CONFIRMED, PaymentMethod.VNPAY, PaymentStatus.PAID);
        Long requestId = refundService.submit(userId, orderId, "Đổi ý", null).id();
        refundService.review(adminId, requestId, true, null);

        assertThatThrownBy(() -> refundService.review(adminId, requestId, false, "Đổi ý từ chối"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode()).isEqualTo("REFUND_REQUEST_REVIEWED");

        assertThat(refundRepository.findById(requestId).orElseThrow().getStatus())
                .isEqualTo(RefundRequestStatus.APPROVED);
        assertThat(walletEntries(userId)).isEqualTo(1);
    }

    @Test
    void review_unknownRequest_isNotFound() {
        assertThatThrownBy(() -> refundService.review(adminId, 999_999_999L, true, null))
                .isInstanceOf(org.akira.laptopstore.exception.ResourceNotFoundException.class);
    }

    @Test
    void approve_concurrently_creditsWalletExactlyOnce() throws Exception {
        Long orderId = seedOrder(OrderStatus.CONFIRMED, PaymentMethod.VNPAY, PaymentStatus.PAID);
        Long requestId = refundService.submit(userId, orderId, "Đổi ý", null).id();

        runConcurrently(5, () -> refundService.review(adminId, requestId, true, null));

        assertThat(walletEntries(userId)).isEqualTo(1);
        assertThat(balance(userId)).isEqualByComparingTo(AMOUNT);
        assertThat(payment(orderId).getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(orderRepository.findById(orderId).orElseThrow().getStatus()).isEqualTo(OrderStatus.CANCELLED);
    }

    // ================================================================ hủy đơn đã thanh toán (listener)

    @Test
    void cancelPaidOrder_creditsWallet_andMarksPaymentRefunded() {
        Long orderId = seedOrder(OrderStatus.CANCELLED, PaymentMethod.VNPAY, PaymentStatus.PAID);

        publishCancelled(orderId, false, false);

        assertThat(payment(orderId).getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(balance(userId)).isEqualByComparingTo(AMOUNT);
        assertThat(entryKinds(userId)).containsExactly("CANCELLATION");
    }

    @Test
    void cancelPaidOrder_publishedTwice_creditsOnlyOnce() {
        Long orderId = seedOrder(OrderStatus.CANCELLED, PaymentMethod.VNPAY, PaymentStatus.PAID);

        publishCancelled(orderId, false, false);
        publishCancelled(orderId, false, false);

        assertThat(walletEntries(userId)).isEqualTo(1);
        assertThat(balance(userId)).isEqualByComparingTo(AMOUNT);
    }

    @Test
    void cancelPaidOrder_whenRefundHandledExternally_doesNotCredit() {
        Long orderId = seedOrder(OrderStatus.CANCELLED, PaymentMethod.VNPAY, PaymentStatus.PAID);

        publishCancelled(orderId, false, true);

        assertThat(payment(orderId).getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(walletEntries(userId)).isZero();
    }

    @Test
    void expiredOrder_marksPendingPaymentFailed_withoutCredit() {
        Long orderId = seedOrder(OrderStatus.CANCELLED, PaymentMethod.VNPAY, PaymentStatus.PENDING);

        publishCancelled(orderId, true, false);

        assertThat(payment(orderId).getStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(walletEntries(userId)).isZero();
    }

    @Test
    void userCancelsUnpaidOnlineOrder_marksPaymentCancelled_withoutCredit() {
        Long orderId = seedOrder(OrderStatus.PENDING_PAYMENT, PaymentMethod.VNPAY, PaymentStatus.PENDING);

        orderService.cancelOrder(userId, orderId, "Không muốn mua nữa");

        assertThat(orderRepository.findById(orderId).orElseThrow().getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(payment(orderId).getStatus()).isEqualTo(PaymentStatus.CANCELLED);
        assertThat(walletEntries(userId)).isZero();
    }

    @Test
    void userCannotDirectlyCancelConfirmedPaidOrder_mustUseRefundRequest() {
        Long orderId = seedOrder(OrderStatus.CONFIRMED, PaymentMethod.VNPAY, PaymentStatus.PAID);

        assertThatThrownBy(() -> orderService.cancelOrder(userId, orderId, "Muốn hủy"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode()).isEqualTo("REFUND_NOT_ALLOWED_FOR_STATUS");

        assertThat(payment(orderId).getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(walletEntries(userId)).isZero();
    }

    // ================================================================ StoreCredit

    @Test
    void wallet_withoutEntries_hasZeroBalance() {
        var wallet = storeCreditService.getWallet(userId);

        assertThat(wallet.balance()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(wallet.entries()).isEmpty();
    }

    @Test
    void wallet_returnsLatestEntriesNewestFirst_withBalanceAfter() {
        Long orderId = seedOrder(OrderStatus.CONFIRMED, PaymentMethod.VNPAY, PaymentStatus.PAID);
        Long requestId = refundService.submit(userId, orderId, "Đổi ý", null).id();
        refundService.review(adminId, requestId, true, null);

        var wallet = storeCreditService.getWallet(userId);

        assertThat(wallet.balance()).isEqualByComparingTo(AMOUNT);
        assertThat(wallet.entries()).hasSize(1);
        assertThat(wallet.entries().getFirst().kind()).isEqualTo("REFUND");
        assertThat(wallet.entries().getFirst().balanceAfter()).isEqualByComparingTo(AMOUNT);
    }

    @Test
    void payWithStoreCredit_debitsWallet_andMarksPaymentPaid() {
        setBalance(userId, new BigDecimal("2000000.00"));
        Long orderId = seedOrderOnly(OrderStatus.CONFIRMED, CheckoutPaymentMethod.STORE_CREDIT);

        publishCreated(orderId, CheckoutPaymentMethod.STORE_CREDIT);

        Payment payment = payment(orderId);
        assertThat(payment.getMethod()).isEqualTo(PaymentMethod.STORE_CREDIT);
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(balance(userId)).isEqualByComparingTo("500000.00");
        assertThat(entryKinds(userId)).containsExactly("PURCHASE");
    }

    @Test
    void payWithStoreCredit_insufficientBalance_failsAndLeavesNothingBehind() {
        setBalance(userId, new BigDecimal("100000.00"));
        Long orderId = seedOrderOnly(OrderStatus.CONFIRMED, CheckoutPaymentMethod.STORE_CREDIT);

        assertThatThrownBy(() -> publishCreated(orderId, CheckoutPaymentMethod.STORE_CREDIT))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode()).isEqualTo("INSUFFICIENT_STORE_CREDIT");

        assertThat(balance(userId)).isEqualByComparingTo("100000.00");
        assertThat(walletEntries(userId)).isZero();
        assertThat(paymentRepository.existsByOrderId(orderId)).isFalse();
    }

    @Test
    void payWithStoreCredit_concurrentOrders_neverOverdrawWallet() throws Exception {
        setBalance(userId, AMOUNT); // đủ cho đúng 1 đơn
        Long first = seedOrderOnly(OrderStatus.CONFIRMED, CheckoutPaymentMethod.STORE_CREDIT);
        Long second = seedOrderOnly(OrderStatus.CONFIRMED, CheckoutPaymentMethod.STORE_CREDIT);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch go = new CountDownLatch(1);
        try {
            List<Future<Boolean>> results = new ArrayList<>();
            for (Long orderId : List.of(first, second)) {
                results.add(pool.submit(() -> {
                    go.await();
                    try {
                        publishCreated(orderId, CheckoutPaymentMethod.STORE_CREDIT);
                        return true;
                    } catch (BusinessException ex) {
                        return false;
                    }
                }));
            }
            go.countDown();
            long succeeded = 0;
            for (Future<Boolean> f : results) {
                if (f.get()) {
                    succeeded++;
                }
            }
            assertThat(succeeded).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }

        assertThat(balance(userId)).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(entryKinds(userId)).containsExactly("PURCHASE");
    }

    // ================================================================ helpers

    private Long newUser() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return jdbc.queryForObject(
                "INSERT INTO users (email, password_hash, username) VALUES (?, 'x', ?) RETURNING id",
                Long.class, "it-" + suffix + "@test.local", "it_" + suffix);
    }

    private Long seedOrderOnly(OrderStatus status, CheckoutPaymentMethod method) {
        String code = "IT-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        return orderRepository.save(Order.builder()
                .userId(userId)
                .orderCode(code)
                .status(status)
                .paymentMethod(method)
                .subtotal(AMOUNT)
                .discountAmount(BigDecimal.ZERO)
                .shippingFee(BigDecimal.ZERO)
                .totalAmount(AMOUNT)
                .recipientName("Nguyen Van A")
                .recipientPhone("0900000000")
                .shippingAddress("1 Test Street")
                .build()).getId();
    }

    private Long seedOrder(OrderStatus orderStatus, PaymentMethod method, PaymentStatus paymentStatus) {
        CheckoutPaymentMethod checkoutMethod = switch (method) {
            case COD -> CheckoutPaymentMethod.COD;
            case VNPAY -> CheckoutPaymentMethod.VNPAY;
            case STORE_CREDIT -> CheckoutPaymentMethod.STORE_CREDIT;
        };
        Long orderId = seedOrderOnly(orderStatus, checkoutMethod);
        paymentRepository.save(Payment.builder()
                .orderId(orderId)
                .method(method)
                .amount(AMOUNT)
                .status(paymentStatus)
                .expiresAt(method == PaymentMethod.VNPAY ? Instant.now().plusSeconds(900) : null)
                .build());
        return orderId;
    }

    private Payment payment(Long orderId) {
        return paymentRepository.findByOrderId(orderId).orElseThrow();
    }

    private void publishCancelled(Long orderId, boolean expired, boolean handledExternally) {
        tx.executeWithoutResult(s -> events.publishEvent(
                new OrderCancelledEvent(orderId, userId, expired, handledExternally)));
    }

    private void publishCreated(Long orderId, CheckoutPaymentMethod method) {
        tx.executeWithoutResult(s -> events.publishEvent(
                new OrderCreatedEvent(orderId, userId, method, AMOUNT, Instant.now())));
    }

    private void setBalance(Long user, BigDecimal balance) {
        jdbc.update("INSERT INTO store_credit_wallets (user_id, balance) VALUES (?, ?)", user, balance);
    }

    private BigDecimal balance(Long user) {
        List<BigDecimal> rows = jdbc.queryForList(
                "SELECT balance FROM store_credit_wallets WHERE user_id = ?", BigDecimal.class, user);
        return rows.isEmpty() ? BigDecimal.ZERO : rows.getFirst();
    }

    private int walletEntries(Long user) {
        return jdbc.queryForObject("SELECT count(*) FROM store_credit_entries WHERE user_id = ?", Integer.class, user);
    }

    private List<String> entryKinds(Long user) {
        return jdbc.queryForList("SELECT kind FROM store_credit_entries WHERE user_id = ? ORDER BY id",
                String.class, user);
    }

    private int refundCount(Long orderId) {
        return jdbc.queryForObject("SELECT count(*) FROM refund_requests WHERE order_id = ?", Integer.class, orderId);
    }

    /** Chạy cùng một việc trên nhiều thread bắt đầu đồng thời; ném lại lỗi đầu tiên nếu có. */
    private static void runConcurrently(int threads, Runnable task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    task.run();
                    return null;
                }));
            }
            ready.await();
            go.countDown();
            for (Future<?> f : futures) {
                f.get();
            }
        } finally {
            pool.shutdownNow();
        }
    }
}
