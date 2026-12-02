package org.akira.laptopstore.payment.service.Impl;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.akira.laptopstore.common.exception.InvalidPaymentException;
import org.akira.laptopstore.common.exception.InvalidPaymentStatusException;
import org.akira.laptopstore.common.exception.PaymentAlreadyExistsException;
import org.akira.laptopstore.common.exception.PaymentNotFoundException;
import org.akira.laptopstore.exception.BusinessException;
import org.akira.laptopstore.order.service.OrderQueryService;
import org.akira.laptopstore.payment.dto.request.RecordCodPaymentRequest;
import org.akira.laptopstore.payment.dto.request.StartPaymentRequest;
import org.akira.laptopstore.payment.dto.response.PaymentResponse;
import org.akira.laptopstore.payment.dto.response.PaymentSessionResponse;
import org.akira.laptopstore.payment.entity.Payment;
import org.akira.laptopstore.payment.entity.PaymentTransaction;
import org.akira.laptopstore.payment.enums.PaymentMethod;
import org.akira.laptopstore.payment.enums.PaymentProvider;
import org.akira.laptopstore.payment.enums.PaymentStatus;
import org.akira.laptopstore.payment.enums.PaymentTransactionStatus;
import org.akira.laptopstore.payment.integration.VnPayGateway;
import org.akira.laptopstore.payment.repository.PaymentRepository;
import org.akira.laptopstore.payment.repository.PaymentTransactionRepository;
import org.akira.laptopstore.payment.service.PaymentService;
import org.akira.laptopstore.payment.service.PaymentTransactionService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PaymentImpl implements PaymentService {

        private static final int MAX_VNPAY_ATTEMPTS = 5;
        private static final Duration VNPAY_SESSION_REUSE_WINDOW = Duration.ofSeconds(15);

        private final PaymentRepository paymentRepository;
        private final OrderQueryService orderQueryService;
        private final PaymentTransactionService paymentTransactionService;
        private final PaymentTransactionRepository paymentTransactionRepository;

        private final VnPayGateway vnPayGateway;

        @Override
        @Transactional
        public PaymentResponse startPayment(Long userId, StartPaymentRequest request) {
                orderQueryService.validateOrderOwner(
                                request.getOrderId(),
                                userId);

                if (request.getMethod() == PaymentMethod.VNPAY) {

                        orderQueryService.validateOrderForOnlinePayment(
                                        request.getOrderId());

                } else if (request.getMethod() == PaymentMethod.COD) {

                        orderQueryService.validateOrderForCodPayment(
                                        request.getOrderId());

                } else {

                        throw new InvalidPaymentException(
                                        "Unsupported payment method");
                }
                // Idempotent: vì OrderCreatedEvent đã tự khởi tạo Payment PENDING cùng
                // transaction tạo đơn,
                // nên nếu client gọi lại POST /payments với cùng phương thức và Payment còn
                // PENDING thì trả về bản ghi sẵn có.
                Payment existing = paymentRepository.findByOrderId(request.getOrderId()).orElse(null);
                if (existing != null) {
                        if (existing.getMethod() == request.getMethod()
                                        && existing.getStatus() == PaymentStatus.PENDING) {
                                return toResponse(existing);
                        }
                        throw new PaymentAlreadyExistsException(
                                        "Payment already exists for this order");
                }

                // contract to orderservice
                BigDecimal amount = orderQueryService.getOrderTotalAmount(
                                request.getOrderId());
                Instant expiresAt = null;

                if (request.getMethod() == PaymentMethod.VNPAY) {

                        expiresAt = orderQueryService.getOnlinePaymentDeadline(
                                        request.getOrderId());
                }

                Payment payment = Payment.builder()
                                .orderId(request.getOrderId())
                                .method(request.getMethod())
                                .amount(amount)
                                .status(PaymentStatus.PENDING)
                                .expiresAt(expiresAt)
                                .build();

                Payment saved = paymentRepository.save(payment);
                //

                return toResponse(saved);
        }

        @Override
        public PaymentResponse getById(Long userId, Long id) {

                Payment payment = paymentRepository.findById(id)
                                .orElseThrow(
                                                () -> new PaymentNotFoundException(
                                                                "Payment not found: " + id));

                orderQueryService.validateOrderOwner(payment.getOrderId(), userId);

                return toResponse(payment);
        }

        @Override
        public PaymentResponse getByOrderId(Long userId, Long orderId) {

                orderQueryService.validateOrderOwner(
                                orderId,
                                userId);

                Payment payment = paymentRepository.findByOrderId(orderId)
                                .orElseThrow(
                                                () -> new PaymentNotFoundException(
                                                                "Payment not found for order: " + orderId));

                return toResponse(payment);
        }

        @Override
        @Transactional(readOnly = true)
        public List<PaymentResponse> getByOrderIdsForStaff(Collection<Long> orderIds) {
                if (orderIds == null || orderIds.isEmpty()) {
                        return List.of();
                }
                return paymentRepository.findByOrderIdIn(orderIds).stream()
                                .map(this::toResponse)
                                .toList();
        }

        @Transactional
        @Override
        public PaymentResponse recordCodPayment(Long actorId, RecordCodPaymentRequest request) {
                if (actorId == null || actorId <= 0) {
                        throw new InvalidPaymentException("Invalid collector actor");
                }
                Payment payment = paymentRepository

                                .findByOrderIdForUpdate(request.getOrderId())
                                .orElseThrow(
                                                () -> new PaymentNotFoundException(
                                                                "Payment not found for order: "
                                                                                + request.getOrderId()));

                if (payment.getMethod() != PaymentMethod.COD) {

                        throw new InvalidPaymentException(
                                        "Payment method is not COD");
                }

                if (payment.getStatus() != PaymentStatus.PENDING) {

                        throw new InvalidPaymentStatusException(
                                        "Only PENDING payment can be marked as paid");
                }
                // Chống xung đột lợi ích: staff/admin đồng thời là khách của đơn không được tự
                // thu COD đơn của chính mình.
                if (actorId.equals(orderQueryService.getOrderOwnerId(request.getOrderId()))) {
                        throw new BusinessException(HttpStatus.FORBIDDEN, "SELF_ORDER_OPERATION_FORBIDDEN",
                                        "Không thể tự thu tiền đơn hàng của chính mình");
                }
                orderQueryService.validateOrderDelivered(request.getOrderId());

                Instant now = Instant.now();
                payment.setStatus(PaymentStatus.PAID);
                payment.setCollectedByUserId(actorId);
                payment.setCollectedAt(now);
                payment.setUpdatedAt(now);

                Payment saved = paymentRepository.save(payment);

                return toResponse(saved);
        }

        public PaymentResponse toResponse(Payment payment) {

                return PaymentResponse.builder()
                                .id(payment.getId())
                                .orderId(payment.getOrderId())
                                .method(payment.getMethod())
                                .amount(payment.getAmount())
                                .status(payment.getStatus())
                                .createdAt(payment.getCreatedAt())
                                .expiresAt(payment.getExpiresAt())
                                .collectedByUserId(payment.getCollectedByUserId())
                                .collectedAt(payment.getCollectedAt())
                                .build();
        }

        @Override
        @Transactional
        public PaymentSessionResponse createVnpaySession(
                        Long userId,
                        Long paymentId,
                        String clientIp) {

                return createVnpaySession(userId, paymentId, clientIp, null);
        }

        @Override
        @Transactional
        public PaymentSessionResponse createVnpaySession(
                        Long userId,
                        Long paymentId,
                        String clientIp,
                        String requestOrigin) {

                Payment payment = paymentRepository
                                .findByIdForUpdate(paymentId)
                                .orElseThrow(
                                                () -> new PaymentNotFoundException(
                                                                "Payment not found"));

                orderQueryService.validateOrderOwner(
                                payment.getOrderId(),
                                userId);

                if (payment.getMethod() != PaymentMethod.VNPAY) {

                        throw new InvalidPaymentException(
                                        "Payment is not VNPAY");
                }

                if (payment.getStatus() == PaymentStatus.PAID || payment.getStatus() == PaymentStatus.REFUNDED) {

                        throw new InvalidPaymentStatusException(
                                        "Payment is already paid or refunded");
                }

                if (payment.getStatus() == PaymentStatus.CANCELLED) {

                        throw new InvalidPaymentStatusException(
                                        "Payment is cancelled");
                }

                orderQueryService.validateOrderForOnlinePayment(
                                payment.getOrderId());

                if (payment.getExpiresAt() == null) {

                        payment.setExpiresAt(
                                        orderQueryService.getOnlinePaymentDeadline(
                                                        payment.getOrderId()));
                }
                if (!Instant.now().isBefore(payment.getExpiresAt())) {

                        throw new InvalidPaymentStatusException(
                                        "Payment has expired");
                }

                List<PaymentTransaction> existingTxs = paymentTransactionRepository.findByPaymentId(paymentId);
                boolean hasSuccessTx = existingTxs.stream()
                                .anyMatch(tx -> tx.getStatus() == PaymentTransactionStatus.SUCCESS);
                if (hasSuccessTx) {
                        throw new InvalidPaymentStatusException("Thanh toán đã hoàn tất");
                }

                Instant now = Instant.now();
                PaymentTransaction recentPending = existingTxs.stream()
                                .filter(tx -> tx.getStatus() == PaymentTransactionStatus.PENDING
                                                && tx.getCreatedAt() != null
                                                && tx.getCreatedAt().plus(VNPAY_SESSION_REUSE_WINDOW).isAfter(now))
                                .max(Comparator.comparing(PaymentTransaction::getCreatedAt))
                                .orElse(null);
                if (recentPending != null) {
                        String reusedUrl = buildVnpayUrl(
                                        payment.getAmount(),
                                        recentPending.getProviderReference(),
                                        clientIp,
                                        payment.getExpiresAt(),
                                        requestOrigin);
                        return PaymentSessionResponse.builder()
                                        .paymentId(payment.getId())
                                        .paymentUrl(reusedUrl)
                                        .expiresAt(payment.getExpiresAt())
                                        .build();
                }

                if (existingTxs.size() >= MAX_VNPAY_ATTEMPTS) {
                        throw new BusinessException(
                                        HttpStatus.TOO_MANY_REQUESTS,
                                        "VNPAY_ATTEMPT_LIMIT_EXCEEDED",
                                        "Bạn đã vượt quá số lần thử thanh toán VNPay cho đơn hàng này (tối đa "
                                                        + MAX_VNPAY_ATTEMPTS + " lần)");
                }

                for (PaymentTransaction staleTx : existingTxs) {
                        if (staleTx.getStatus() == PaymentTransactionStatus.PENDING) {
                                staleTx.setStatus(PaymentTransactionStatus.FAILED);
                                paymentTransactionRepository.save(staleTx);
                        }
                }

                String reference = UUID.randomUUID()
                                .toString()
                                .replace("-", "");

                Instant expiresAt = payment.getExpiresAt();

                paymentTransactionService
                                .createPendingTransaction(
                                                payment.getId(),
                                                PaymentProvider.VNPAY,
                                                null,
                                                reference);

                payment.setStatus(PaymentStatus.PENDING);

                paymentRepository.save(payment);

                String paymentUrl = buildVnpayUrl(
                                payment.getAmount(),
                                reference,
                                clientIp,
                                expiresAt,
                                requestOrigin);

                return PaymentSessionResponse.builder()
                                .paymentId(payment.getId())
                                .paymentUrl(paymentUrl)
                                .expiresAt(expiresAt)
                                .build();
        }

        private String buildVnpayUrl(
                        BigDecimal amount,
                        String reference,
                        String clientIp,
                        Instant expiresAt,
                        String requestOrigin) {
                String localReturnUrl = resolveLocalReturnUrl(requestOrigin);
                return localReturnUrl != null
                                ? vnPayGateway.createPaymentUrl(amount, reference, clientIp, expiresAt, localReturnUrl)
                                : vnPayGateway.createPaymentUrl(amount, reference, clientIp, expiresAt);
        }

        /**
         * Chỉ ghi đè vnp_ReturnUrl khi request xuất phát từ loopback localhost (tránh
         * Open Redirect
         * nhưng vẫn đảm bảo chạy local không bị callback nhầm sang URL production trong
         * .env).
         */
        private String resolveLocalReturnUrl(String requestOrigin) {
                if (requestOrigin == null || requestOrigin.isBlank()) {
                        return null;
                }
                try {
                        URI uri = URI.create(requestOrigin.trim());
                        String scheme = uri.getScheme();
                        String host = uri.getHost();
                        if (scheme == null || host == null) {
                                return null;
                        }
                        String normalizedScheme = scheme.toLowerCase(Locale.ROOT);
                        if (!"http".equals(normalizedScheme) && !"https".equals(normalizedScheme)) {
                                return null;
                        }
                        String normalizedHost = host.toLowerCase(Locale.ROOT);
                        boolean isLocalhost = "localhost".equals(normalizedHost)
                                        || "127.0.0.1".equals(normalizedHost)
                                        || "::1".equals(normalizedHost)
                                        || "[::1]".equals(normalizedHost);
                        if (!isLocalhost) {
                                return null;
                        }
                        String portSuffix = uri.getPort() > 0 ? ":" + uri.getPort() : "";
                        return normalizedScheme + "://" + host + portSuffix + "/payment/vnpay-return";
                } catch (IllegalArgumentException ex) {
                        return null;
                }
        }

        @Override
        @Transactional
        public int expirePendingPayments() {

                Instant now = Instant.now();

                var expiredPayments = paymentRepository.findByStatusAndExpiresAtBefore(
                                PaymentStatus.PENDING,
                                now);

                int count = 0;

                for (Payment payment : expiredPayments) {

                        // COD không dùng expiresAt nên chỉ xử lý
                        // payment online thực sự có deadline.
                        if (payment.getExpiresAt() == null) {
                                continue;
                        }

                        payment.setStatus(PaymentStatus.FAILED);
                        payment.setUpdatedAt(now);

                        paymentRepository.save(payment);

                        count++;
                }

                return count;
        }
}