package org.akira.laptopstore.payment.service.Impl;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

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
import org.akira.laptopstore.order.service.OrderPaymentService;
import lombok.RequiredArgsConstructor;
import org.akira.laptopstore.payment.enums.PaymentProvider;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class VnPayCallbackServiceImpl
                implements VnPayCallbackService {

        private final VnPayGateway vnPayGateway;

        private final PaymentRepository paymentRepository;

        private final PaymentTransactionRepository paymentTransactionRepository;
        private final OrderPaymentService orderPaymentService;

        @Override
        @Transactional
        public VnPayIpnResponse handleIpn(
                        Map<String, String> params) {

                // Bước 1: kiểm tra chữ ký VNPay
                if (!vnPayGateway.verifySignature(params)) {

                        return VnPayIpnResponse
                                        .invalidSignature();
                }

                // Bước 2: kiểm tra đúng TMN Code của merchant
                if (!vnPayGateway.isExpectedTmnCode(
                                params.get("vnp_TmnCode"))) {

                        return VnPayIpnResponse
                                        .invalidSignature();
                }

                // Bước 3: lấy TxnRef
                String transactionRef = params.get("vnp_TxnRef");

                if (!StringUtils.hasText(
                                transactionRef)) {

                        return VnPayIpnResponse
                                        .notFound();
                }

                // Bước 4: tìm transaction của hệ thống mình
                PaymentTransaction transaction = paymentTransactionRepository
                                .findByProviderAndProviderReferenceForUpdate(
                                                PaymentProvider.VNPAY,
                                                transactionRef)
                                .orElse(null);

                if (transaction == null) {

                        return VnPayIpnResponse
                                        .notFound();
                }

                // Bước 5: lấy payment tương ứng
                Payment payment = paymentRepository
                                .findByIdForUpdate(
                                                transaction
                                                                .getPayment()
                                                                .getId())
                                .orElse(null);

                if (payment == null) {

                        return VnPayIpnResponse
                                        .notFound();
                }

                // Bước 6: kiểm tra amount
                BigDecimal callbackAmount = parseVnpAmount(
                                params.get("vnp_Amount"));

                if (callbackAmount == null
                                || payment
                                                .getAmount()
                                                .compareTo(callbackAmount) != 0) {

                        return VnPayIpnResponse
                                        .invalidAmount();
                }

                // Bước 7: transaction đã xử lý rồi
                if (transaction.getStatus() != PaymentTransactionStatus.PENDING) {

                        return VnPayIpnResponse
                                        .alreadyProcessed();
                }

                // Bước 8: lấy mã giao dịch VNPay
                Long providerTransactionId = parseLong(
                                params.get(
                                                "vnp_TransactionNo"));

                if (providerTransactionId != null) {

                        var existingTransaction = paymentTransactionRepository
                                        .findByProviderTransactionId(
                                                        providerTransactionId);

                        if (existingTransaction.isPresent()
                                        && !existingTransaction.get()
                                                        .getId()
                                                        .equals(transaction.getId())) {

                                return VnPayIpnResponse.systemError();
                        }
                }

                // Bước 9: kiểm tra giao dịch thành công
                boolean success = "00".equals(
                                params.get(
                                                "vnp_ResponseCode"))
                                &&
                                "00".equals(
                                                params.get(
                                                                "vnp_TransactionStatus"));

                if (success) {

                        transaction.setStatus(
                                        PaymentTransactionStatus.SUCCESS);

                        payment.setStatus(
                                        PaymentStatus.PAID);

                        payment.setUpdatedAt(
                                        Instant.now());

                        boolean orderConfirmed = orderPaymentService.confirmOnlinePayment(
                                        payment.getOrderId());

                        if (!orderConfirmed) {

                                log.warn("Late VNPay payment detected. "
                                                + "Payment ID={}, Order ID={} "
                                                + "was already CANCELLED. "
                                                + "Payment recorded as PAID but "
                                                + "order remains CANCELLED.",
                                                payment.getId(),
                                                payment.getOrderId());
                        }
                } else {

                        transaction.setStatus(
                                        PaymentTransactionStatus.FAILED);

                        /*
                         * Payment vẫn PENDING vì khách
                         * có thể thử thanh toán lại
                         * nếu chưa hết hạn.
                         */
                        if (payment.getStatus() != PaymentStatus.PAID) {

                                payment.setStatus(
                                                PaymentStatus.PENDING);

                                payment.setUpdatedAt(
                                                Instant.now());
                        }
                }

                // Bước 10: lưu DB
                paymentTransactionRepository.save(transaction);

                paymentRepository.save(payment);

                return VnPayIpnResponse.success();
        }

        @Override
        @Transactional(readOnly = true)
        public VnPayReturnResponse inspectReturn(
                        Map<String, String> params) {

                boolean signatureValid = vnPayGateway
                                .verifySignature(params)
                                &&
                                vnPayGateway
                                                .isExpectedTmnCode(
                                                                params.get(
                                                                                "vnp_TmnCode"));

                boolean successful = signatureValid
                                &&
                                "00".equals(
                                                params.get(
                                                                "vnp_ResponseCode"))
                                &&
                                "00".equals(
                                                params.get(
                                                                "vnp_TransactionStatus"));

                String txnRef = params.get("vnp_TxnRef");
                Long orderId = StringUtils.hasText(txnRef)
                                ? paymentTransactionRepository.findByProviderReference(txnRef)
                                                .map(tx -> tx.getPayment() != null ? tx.getPayment().getOrderId() : null)
                                                .orElse(null)
                                : null;

                return VnPayReturnResponse
                                .builder()
                                .signatureValid(
                                                signatureValid)
                                .successful(
                                                successful)
                                .transactionRef(
                                                txnRef)
                                .responseCode(
                                                params.get(
                                                                "vnp_ResponseCode"))
                                .transactionStatus(
                                                params.get(
                                                                "vnp_TransactionStatus"))
                                .transactionNo(
                                                params.get(
                                                                "vnp_TransactionNo"))
                                .orderId(orderId)
                                .message(
                                                successful
                                                                ? "Thanh toán VNPay thành công."
                                                                : "Giao dịch chưa được xác nhận hoặc đã bị hủy.")
                                .build();
        }

        private BigDecimal parseVnpAmount(
                        String rawAmount) {

                try {

                        if (!StringUtils.hasText(
                                        rawAmount)) {

                                return null;
                        }

                        return new BigDecimal(
                                        rawAmount)
                                        .movePointLeft(2);

                } catch (NumberFormatException ex) {

                        return null;
                }
        }

        private Long parseLong(
                        String value) {

                try {

                        return StringUtils.hasText(
                                        value)
                                                        ? Long.valueOf(value)
                                                        : null;

                } catch (NumberFormatException ex) {

                        return null;
                }
        }
}
