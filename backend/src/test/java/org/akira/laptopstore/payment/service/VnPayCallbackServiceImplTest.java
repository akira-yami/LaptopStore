package org.akira.laptopstore.payment.service;

import org.akira.laptopstore.order.service.OrderPaymentService;
import org.akira.laptopstore.payment.dto.response.VnPayIpnResponse;
import org.akira.laptopstore.payment.dto.response.VnPayReturnResponse;
import org.akira.laptopstore.payment.entity.Payment;
import org.akira.laptopstore.payment.entity.PaymentTransaction;
import org.akira.laptopstore.payment.enums.PaymentMethod;
import org.akira.laptopstore.payment.enums.PaymentProvider;
import org.akira.laptopstore.payment.enums.PaymentStatus;
import org.akira.laptopstore.payment.enums.PaymentTransactionStatus;
import org.akira.laptopstore.payment.integration.VnPayGateway;
import org.akira.laptopstore.payment.repository.PaymentRepository;
import org.akira.laptopstore.payment.repository.PaymentTransactionRepository;
import org.akira.laptopstore.payment.service.Impl.VnPayCallbackServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VnPayCallbackServiceImplTest {

    @Mock private VnPayGateway vnPayGateway;
    @Mock private PaymentRepository paymentRepository;
    @Mock private PaymentTransactionRepository paymentTransactionRepository;
    @Mock private OrderPaymentService orderPaymentService;

    private VnPayCallbackServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new VnPayCallbackServiceImpl(
                vnPayGateway,
                paymentRepository,
                paymentTransactionRepository,
                orderPaymentService
        );
    }

    @Test
    @DisplayName("inspectReturn khi chữ ký, TMN code và số tiền hợp lệ + mã 00 sẽ chốt Payment=PAID và gọi confirmOnlinePayment")
    void inspectReturn_validSuccessCallback_confirmsPaymentAndOrder() {
        Payment payment = pendingVnpayPayment(11L, 11L, new BigDecimal("18190000.00"));
        PaymentTransaction tx = pendingTx(8L, payment, "59442cce891d4d21a03139f115e03b17");
        Map<String, String> params = vnpParams("59442cce891d4d21a03139f115e03b17", "1819000000", "00", "00", "15009999");

        when(vnPayGateway.verifySignature(params)).thenReturn(true);
        when(vnPayGateway.isExpectedTmnCode("TMN01")).thenReturn(true);
        when(paymentTransactionRepository.findByProviderAndProviderReferenceForUpdate(
                PaymentProvider.VNPAY, "59442cce891d4d21a03139f115e03b17")).thenReturn(Optional.of(tx));
        when(paymentRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(payment));
        when(paymentTransactionRepository.findByProviderTransactionId(15009999L)).thenReturn(Optional.empty());
        when(orderPaymentService.confirmOnlinePayment(11L)).thenReturn(true);

        VnPayReturnResponse response = service.inspectReturn(params);

        assertTrue(response.isSignatureValid());
        assertTrue(response.isSuccessful());
        assertEquals(11L, response.getOrderId());
        assertEquals(Boolean.TRUE, response.getOrderConfirmed());
        assertEquals(PaymentTransactionStatus.SUCCESS, tx.getStatus());
        assertEquals(15009999L, tx.getProviderTransactionId());
        assertEquals(PaymentStatus.PAID, payment.getStatus());
        verify(orderPaymentService).confirmOnlinePayment(11L);
        verify(paymentTransactionRepository).save(tx);
        verify(paymentRepository).save(payment);
    }

    @Test
    @DisplayName("inspectReturn idempotent khi giao dịch đã SUCCESS từ IPN trước đó")
    void inspectReturn_alreadyProcessedSuccess_returnsSuccessWithoutMutatingAgain() {
        Payment payment = pendingVnpayPayment(11L, 11L, new BigDecimal("18190000.00"));
        payment.setStatus(PaymentStatus.PAID);
        PaymentTransaction tx = pendingTx(8L, payment, "ref-done");
        tx.setStatus(PaymentTransactionStatus.SUCCESS);
        tx.setProviderTransactionId(15009999L);

        Map<String, String> params = vnpParams("ref-done", "1819000000", "00", "00", "15009999");

        when(vnPayGateway.verifySignature(params)).thenReturn(true);
        when(vnPayGateway.isExpectedTmnCode("TMN01")).thenReturn(true);
        when(paymentTransactionRepository.findByProviderAndProviderReferenceForUpdate(
                PaymentProvider.VNPAY, "ref-done")).thenReturn(Optional.of(tx));
        when(paymentRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(payment));

        VnPayReturnResponse response = service.inspectReturn(params);

        assertTrue(response.isSignatureValid());
        assertTrue(response.isSuccessful());
        assertEquals(11L, response.getOrderId());
        verifyNoInteractions(orderPaymentService);
        verify(paymentTransactionRepository, never()).save(any());
        verify(paymentRepository, never()).save(any());
    }

    @Test
    @DisplayName("inspectReturn khi sai chữ ký hoặc lệch số tiền không được cập nhật Payment/Order")
    void inspectReturn_invalidSignatureOrAmount_doesNotConfirm() {
        Map<String, String> badSig = vnpParams("ref-bad", "1819000000", "00", "00", "15009999");
        when(vnPayGateway.verifySignature(badSig)).thenReturn(false);

        VnPayReturnResponse badSigRes = service.inspectReturn(badSig);
        assertFalse(badSigRes.isSignatureValid());
        assertFalse(badSigRes.isSuccessful());
        verifyNoInteractions(orderPaymentService);

        Payment payment = pendingVnpayPayment(12L, 12L, new BigDecimal("18190000.00"));
        PaymentTransaction tx = pendingTx(9L, payment, "ref-amt");
        Map<String, String> badAmt = vnpParams("ref-amt", "100000", "00", "00", "15009999");
        when(vnPayGateway.verifySignature(badAmt)).thenReturn(true);
        when(vnPayGateway.isExpectedTmnCode("TMN01")).thenReturn(true);
        when(paymentTransactionRepository.findByProviderAndProviderReferenceForUpdate(
                PaymentProvider.VNPAY, "ref-amt")).thenReturn(Optional.of(tx));
        when(paymentRepository.findByIdForUpdate(12L)).thenReturn(Optional.of(payment));

        VnPayReturnResponse badAmtRes = service.inspectReturn(badAmt);
        assertTrue(badAmtRes.isSignatureValid());
        assertFalse(badAmtRes.isSuccessful());
        assertEquals(PaymentStatus.PENDING, payment.getStatus());
        assertEquals(PaymentTransactionStatus.PENDING, tx.getStatus());
        verifyNoInteractions(orderPaymentService);
    }

    @Test
    @DisplayName("inspectReturn khi khách hủy trên VNPay (responseCode=24) đánh dấu transaction FAILED, giữ Payment PENDING")
    void inspectReturn_userCancelledAtGateway_marksTransactionFailedAndKeepsPaymentPending() {
        Payment payment = pendingVnpayPayment(13L, 13L, new BigDecimal("18190000.00"));
        PaymentTransaction tx = pendingTx(10L, payment, "ref-cancel");
        Map<String, String> params = vnpParams("ref-cancel", "1819000000", "24", "02", "0");

        when(vnPayGateway.verifySignature(params)).thenReturn(true);
        when(vnPayGateway.isExpectedTmnCode("TMN01")).thenReturn(true);
        when(paymentTransactionRepository.findByProviderAndProviderReferenceForUpdate(
                PaymentProvider.VNPAY, "ref-cancel")).thenReturn(Optional.of(tx));
        when(paymentRepository.findByIdForUpdate(13L)).thenReturn(Optional.of(payment));

        VnPayReturnResponse response = service.inspectReturn(params);

        assertTrue(response.isSignatureValid());
        assertFalse(response.isSuccessful());
        assertEquals(PaymentTransactionStatus.FAILED, tx.getStatus());
        assertNull(tx.getProviderTransactionId());
        assertEquals(PaymentStatus.PENDING, payment.getStatus());
        verifyNoInteractions(orderPaymentService);
    }

    @Test
    @DisplayName("inspectReturn khi đơn đã hết hạn CANCELLED vẫn ghi nhận Payment PAID nhưng orderConfirmed=false")
    void inspectReturn_lateCallbackAfterOrderCancelled_recordsPaidAndReportsOrderNotConfirmed() {
        Payment payment = pendingVnpayPayment(14L, 14L, new BigDecimal("18190000.00"));
        PaymentTransaction tx = pendingTx(11L, payment, "ref-late");
        Map<String, String> params = vnpParams("ref-late", "1819000000", "00", "00", "15010001");

        when(vnPayGateway.verifySignature(params)).thenReturn(true);
        when(vnPayGateway.isExpectedTmnCode("TMN01")).thenReturn(true);
        when(paymentTransactionRepository.findByProviderAndProviderReferenceForUpdate(
                PaymentProvider.VNPAY, "ref-late")).thenReturn(Optional.of(tx));
        when(paymentRepository.findByIdForUpdate(14L)).thenReturn(Optional.of(payment));
        when(paymentTransactionRepository.findByProviderTransactionId(15010001L)).thenReturn(Optional.empty());
        when(orderPaymentService.confirmOnlinePayment(14L)).thenReturn(false);

        VnPayReturnResponse response = service.inspectReturn(params);

        assertTrue(response.isSuccessful());
        assertEquals(Boolean.FALSE, response.getOrderConfirmed());
        assertEquals(PaymentStatus.PAID, payment.getStatus());
        assertEquals(PaymentTransactionStatus.SUCCESS, tx.getStatus());
    }

    @Test
    @DisplayName("handleIpn lưu providerTransactionId khi thành công")
    void handleIpn_persistsProviderTransactionIdOnSuccess() {
        Payment payment = pendingVnpayPayment(15L, 15L, new BigDecimal("18190000.00"));
        PaymentTransaction tx = pendingTx(12L, payment, "ref-ipn");
        Map<String, String> params = vnpParams("ref-ipn", "1819000000", "00", "00", "15010002");

        when(vnPayGateway.verifySignature(params)).thenReturn(true);
        when(vnPayGateway.isExpectedTmnCode("TMN01")).thenReturn(true);
        when(paymentTransactionRepository.findByProviderAndProviderReferenceForUpdate(
                PaymentProvider.VNPAY, "ref-ipn")).thenReturn(Optional.of(tx));
        when(paymentRepository.findByIdForUpdate(15L)).thenReturn(Optional.of(payment));
        when(paymentTransactionRepository.findByProviderTransactionId(15010002L)).thenReturn(Optional.empty());
        when(orderPaymentService.confirmOnlinePayment(15L)).thenReturn(true);

        VnPayIpnResponse res = service.handleIpn(params);

        assertEquals("00", res.rspCode());
        assertEquals(15010002L, tx.getProviderTransactionId());
        assertEquals(PaymentStatus.PAID, payment.getStatus());
    }

    private Payment pendingVnpayPayment(Long id, Long orderId, BigDecimal amount) {
        return Payment.builder()
                .id(id)
                .orderId(orderId)
                .method(PaymentMethod.VNPAY)
                .amount(amount)
                .status(PaymentStatus.PENDING)
                .build();
    }

    private PaymentTransaction pendingTx(Long id, Payment payment, String ref) {
        return PaymentTransaction.builder()
                .id(id)
                .payment(payment)
                .provider(PaymentProvider.VNPAY)
                .providerReference(ref)
                .amount(payment.getAmount())
                .status(PaymentTransactionStatus.PENDING)
                .build();
    }

    private Map<String, String> vnpParams(String ref, String amount, String rspCode, String txStatus, String txNo) {
        return Map.of(
                "vnp_TmnCode", "TMN01",
                "vnp_TxnRef", ref,
                "vnp_Amount", amount,
                "vnp_ResponseCode", rspCode,
                "vnp_TransactionStatus", txStatus,
                "vnp_TransactionNo", txNo,
                "vnp_SecureHash", "signed"
        );
    }
}
