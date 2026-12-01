package org.akira.laptopstore.payment.service.Impl;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

import org.akira.laptopstore.order.service.OrderPaymentService;
import org.akira.laptopstore.payment.dto.response.VnPayIpnResponse;
import org.akira.laptopstore.payment.dto.response.VnPayReturnResponse;
import org.akira.laptopstore.payment.entity.Payment;
import org.akira.laptopstore.payment.entity.PaymentTransaction;
import org.akira.laptopstore.payment.enums.PaymentProvider;
import org.akira.laptopstore.payment.enums.PaymentStatus;
import org.akira.laptopstore.payment.enums.PaymentTransactionStatus;
import org.akira.laptopstore.payment.integration.VnPayGateway;
import org.akira.laptopstore.payment.repository.PaymentRepository;
import org.akira.laptopstore.payment.repository.PaymentTransactionRepository;
import org.akira.laptopstore.payment.service.VnPayCallbackService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class VnPayCallbackServiceImpl implements VnPayCallbackService {

    private final VnPayGateway vnPayGateway;
    private final PaymentRepository paymentRepository;
    private final PaymentTransactionRepository paymentTransactionRepository;
    private final OrderPaymentService orderPaymentService;

    private enum CallbackOutcome {
        INVALID_SIGNATURE,
        ORDER_NOT_FOUND,
        INVALID_AMOUNT,
        ALREADY_SUCCESS,
        ALREADY_FAILED,
        CONFIRMED,
        CONFIRMED_LATE_ORDER_CANCELLED,
        FAILED_AT_GATEWAY,
        DUPLICATE_PROVIDER_TX
    }

    private record CallbackResult(CallbackOutcome outcome, Long orderId, boolean orderConfirmed) {}

    @Override
    @Transactional
    public VnPayIpnResponse handleIpn(Map<String, String> params) {
        CallbackResult result = processVerifiedCallback(params);
        return switch (result.outcome()) {
            case INVALID_SIGNATURE -> VnPayIpnResponse.invalidSignature();
            case ORDER_NOT_FOUND -> VnPayIpnResponse.notFound();
            case INVALID_AMOUNT -> VnPayIpnResponse.invalidAmount();
            case ALREADY_SUCCESS, ALREADY_FAILED -> VnPayIpnResponse.alreadyProcessed();
            case DUPLICATE_PROVIDER_TX -> VnPayIpnResponse.systemError();
            case CONFIRMED, CONFIRMED_LATE_ORDER_CANCELLED, FAILED_AT_GATEWAY -> VnPayIpnResponse.success();
        };
    }

    @Override
    @Transactional
    public VnPayReturnResponse inspectReturn(Map<String, String> params) {
        String txnRef = params.get("vnp_TxnRef");
        String responseCode = params.get("vnp_ResponseCode");
        String transactionStatus = params.get("vnp_TransactionStatus");
        String transactionNo = params.get("vnp_TransactionNo");

        CallbackResult result = processVerifiedCallback(params);
        boolean signatureValid = result.outcome() != CallbackOutcome.INVALID_SIGNATURE;
        boolean gatewayReportedSuccess = "00".equals(responseCode) && "00".equals(transactionStatus);

        boolean successful = switch (result.outcome()) {
            case CONFIRMED, CONFIRMED_LATE_ORDER_CANCELLED -> true;
            case ALREADY_SUCCESS -> gatewayReportedSuccess;
            default -> false;
        };

        Boolean orderConfirmed = switch (result.outcome()) {
            case CONFIRMED -> Boolean.TRUE;
            case CONFIRMED_LATE_ORDER_CANCELLED -> Boolean.FALSE;
            case ALREADY_SUCCESS -> successful ? result.orderConfirmed() : null;
            default -> null;
        };

        String message = switch (result.outcome()) {
            case INVALID_SIGNATURE -> "Chữ ký giao dịch VNPay không hợp lệ.";
            case INVALID_AMOUNT -> "Số tiền giao dịch VNPay không khớp với đơn hàng.";
            case CONFIRMED, ALREADY_SUCCESS -> successful
                    ? "Thanh toán VNPay thành công."
                    : "Giao dịch chưa được xác nhận hoặc đã bị hủy.";
            case CONFIRMED_LATE_ORDER_CANCELLED ->
                    "Thanh toán VNPay đã được ghi nhận, nhưng đơn hàng đã hết hạn hủy trước đó.";
            case ORDER_NOT_FOUND, ALREADY_FAILED, FAILED_AT_GATEWAY, DUPLICATE_PROVIDER_TX ->
                    "Giao dịch chưa được xác nhận hoặc đã bị hủy.";
        };

        return VnPayReturnResponse.builder()
                .signatureValid(signatureValid)
                .successful(successful)
                .transactionRef(txnRef)
                .responseCode(responseCode)
                .transactionStatus(transactionStatus)
                .transactionNo(transactionNo)
                .orderId(result.orderId())
                .orderConfirmed(orderConfirmed)
                .message(message)
                .build();
    }

    /**
     * Xác minh chữ ký HMAC-SHA512, TMN code, số tiền khớp với Payment và chốt giao dịch
     * idempotent trong cùng transaction cho cả IPN server-to-server lẫn Return URL.
     */
    private CallbackResult processVerifiedCallback(Map<String, String> params) {
        if (!vnPayGateway.verifySignature(params) || !vnPayGateway.isExpectedTmnCode(params.get("vnp_TmnCode"))) {
            return new CallbackResult(CallbackOutcome.INVALID_SIGNATURE, null, false);
        }

        String transactionRef = params.get("vnp_TxnRef");
        if (!StringUtils.hasText(transactionRef)) {
            return new CallbackResult(CallbackOutcome.ORDER_NOT_FOUND, null, false);
        }

        PaymentTransaction transaction = paymentTransactionRepository
                .findByProviderAndProviderReferenceForUpdate(PaymentProvider.VNPAY, transactionRef)
                .orElse(null);
        if (transaction == null) {
            return new CallbackResult(CallbackOutcome.ORDER_NOT_FOUND, null, false);
        }

        Payment payment = paymentRepository
                .findByIdForUpdate(transaction.getPayment().getId())
                .orElse(null);
        if (payment == null) {
            return new CallbackResult(CallbackOutcome.ORDER_NOT_FOUND, null, false);
        }

        BigDecimal callbackAmount = parseVnpAmount(params.get("vnp_Amount"));
        if (callbackAmount == null || payment.getAmount().compareTo(callbackAmount) != 0) {
            return new CallbackResult(CallbackOutcome.INVALID_AMOUNT, payment.getOrderId(), false);
        }

        if (transaction.getStatus() == PaymentTransactionStatus.SUCCESS) {
            return new CallbackResult(CallbackOutcome.ALREADY_SUCCESS, payment.getOrderId(),
                    payment.getStatus() == PaymentStatus.PAID);
        }
        if (transaction.getStatus() != PaymentTransactionStatus.PENDING) {
            return new CallbackResult(CallbackOutcome.ALREADY_FAILED, payment.getOrderId(), false);
        }

        Long providerTransactionId = parsePositiveLong(params.get("vnp_TransactionNo"));
        if (providerTransactionId != null) {
            var existingTransaction = paymentTransactionRepository.findByProviderTransactionId(providerTransactionId);
            if (existingTransaction.isPresent()
                    && !existingTransaction.get().getId().equals(transaction.getId())) {
                return new CallbackResult(CallbackOutcome.DUPLICATE_PROVIDER_TX, payment.getOrderId(), false);
            }
        }

        boolean success = "00".equals(params.get("vnp_ResponseCode"))
                && "00".equals(params.get("vnp_TransactionStatus"));

        if (success) {
            transaction.setStatus(PaymentTransactionStatus.SUCCESS);
            if (providerTransactionId != null) {
                transaction.setProviderTransactionId(providerTransactionId);
            }
            payment.setStatus(PaymentStatus.PAID);
            payment.setUpdatedAt(Instant.now());

            boolean orderConfirmed = orderPaymentService.confirmOnlinePayment(payment.getOrderId());
            if (!orderConfirmed) {
                log.warn("Late VNPay payment detected. Payment ID={}, Order ID={} was already CANCELLED. "
                                + "Payment recorded as PAID but order remains CANCELLED.",
                        payment.getId(), payment.getOrderId());
            }

            paymentTransactionRepository.save(transaction);
            paymentRepository.save(payment);

            return new CallbackResult(
                    orderConfirmed ? CallbackOutcome.CONFIRMED : CallbackOutcome.CONFIRMED_LATE_ORDER_CANCELLED,
                    payment.getOrderId(),
                    orderConfirmed);
        }

        transaction.setStatus(PaymentTransactionStatus.FAILED);
        if (payment.getStatus() != PaymentStatus.PAID && payment.getStatus() != PaymentStatus.REFUNDED) {
            payment.setStatus(PaymentStatus.PENDING);
            payment.setUpdatedAt(Instant.now());
        }

        paymentTransactionRepository.save(transaction);
        paymentRepository.save(payment);

        return new CallbackResult(CallbackOutcome.FAILED_AT_GATEWAY, payment.getOrderId(), false);
    }

    private BigDecimal parseVnpAmount(String rawAmount) {
        try {
            if (!StringUtils.hasText(rawAmount)) {
                return null;
            }
            return new BigDecimal(rawAmount).movePointLeft(2);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private Long parsePositiveLong(String value) {
        try {
            if (!StringUtils.hasText(value)) {
                return null;
            }
            long parsed = Long.parseLong(value);
            return parsed > 0 ? parsed : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
