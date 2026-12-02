package org.akira.laptopstore.payment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.akira.laptopstore.common.exception.InvalidPaymentStatusException;
import org.akira.laptopstore.common.exception.PaymentAlreadyExistsException;
import org.akira.laptopstore.order.service.OrderQueryService;
import org.akira.laptopstore.payment.dto.request.RecordCodPaymentRequest;
import org.akira.laptopstore.payment.dto.request.StartPaymentRequest;
import org.akira.laptopstore.payment.entity.Payment;
import org.akira.laptopstore.payment.entity.PaymentTransaction;
import org.akira.laptopstore.payment.enums.PaymentMethod;
import org.akira.laptopstore.payment.enums.PaymentProvider;
import org.akira.laptopstore.payment.enums.PaymentStatus;
import org.akira.laptopstore.payment.enums.PaymentTransactionStatus;
import org.akira.laptopstore.payment.integration.VnPayGateway;
import org.akira.laptopstore.payment.repository.PaymentRepository;
import org.akira.laptopstore.payment.repository.PaymentTransactionRepository;
import org.akira.laptopstore.payment.service.Impl.PaymentImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentImplTest {

        @Mock
        private PaymentRepository paymentRepository;
        @Mock
        private OrderQueryService orderQueryService;
        @Mock
        private PaymentTransactionService paymentTransactionService;
        @Mock
        private PaymentTransactionRepository paymentTransactionRepository;
        @Mock
        private VnPayGateway vnPayGateway;

        @InjectMocks
        private PaymentImpl paymentService;

        @Test
        void startPaymentReturnsExistingPendingPaymentIdempotentlyWhenMethodMatches() {
                Payment existing = Payment.builder()
                                .id(30L)
                                .orderId(125L)
                                .method(PaymentMethod.COD)
                                .amount(new BigDecimal("20000000"))
                                .status(PaymentStatus.PENDING)
                                .createdAt(Instant.now())
                                .build();
                lenient().when(paymentRepository.existsByOrderId(125L)).thenReturn(true);
                lenient().when(paymentRepository.findByOrderId(125L)).thenReturn(Optional.of(existing));

                StartPaymentRequest request = new StartPaymentRequest();
                request.setOrderId(125L);
                request.setMethod(PaymentMethod.COD);

                var response = paymentService.startPayment(42L, request);

                assertEquals(30L, response.getId());
                assertEquals(PaymentMethod.COD, response.getMethod());
                assertEquals(PaymentStatus.PENDING, response.getStatus());
                verify(paymentRepository, never()).save(any());
        }

        @Test
        void startPaymentThrowsWhenExistingPaymentHasDifferentMethodOrNonPendingStatus() {
                Payment paid = Payment.builder()
                                .id(31L)
                                .orderId(126L)
                                .method(PaymentMethod.VNPAY)
                                .amount(new BigDecimal("20000000"))
                                .status(PaymentStatus.PAID)
                                .createdAt(Instant.now())
                                .build();
                lenient().when(paymentRepository.existsByOrderId(126L)).thenReturn(true);
                lenient().when(paymentRepository.findByOrderId(126L)).thenReturn(Optional.of(paid));

                StartPaymentRequest request = new StartPaymentRequest();
                request.setOrderId(126L);
                request.setMethod(PaymentMethod.VNPAY);

                assertThrows(PaymentAlreadyExistsException.class, () -> paymentService.startPayment(42L, request));
        }

        @Test
        void getByOrderIdsForStaffReturnsMatchingPaymentsAndEmptyForEmptyInput() {
                assertTrue(paymentService.getByOrderIdsForStaff(List.of()).isEmpty());
                assertTrue(paymentService.getByOrderIdsForStaff(null).isEmpty());

                Payment cod = Payment.builder().id(1L).orderId(10L).method(PaymentMethod.COD)
                                .status(PaymentStatus.PENDING).amount(BigDecimal.TEN).build();
                Payment vnpay = Payment.builder().id(2L).orderId(11L).method(PaymentMethod.VNPAY)
                                .status(PaymentStatus.PAID).amount(BigDecimal.TEN).build();
                when(paymentRepository.findByOrderIdIn(List.of(10L, 11L))).thenReturn(List.of(cod, vnpay));

                var result = paymentService.getByOrderIdsForStaff(List.of(10L, 11L));

                assertEquals(2, result.size());
                assertEquals(PaymentMethod.COD, result.get(0).getMethod());
                assertEquals(PaymentStatus.PAID, result.get(1).getStatus());
        }

        @Test
        void createVnpaySessionSupersedesAbandonedPendingTransactionAndCreatesNewSession() {
                Instant deadline = Instant.now().plusSeconds(600);
                Payment payment = Payment.builder()
                                .id(55L)
                                .orderId(200L)
                                .method(PaymentMethod.VNPAY)
                                .amount(new BigDecimal("25000000"))
                                .status(PaymentStatus.PENDING)
                                .expiresAt(deadline)
                                .build();
                PaymentTransaction abandonedTx = PaymentTransaction.builder()
                                .id(901L)
                                .payment(payment)
                                .provider(PaymentProvider.VNPAY)
                                .providerReference("old-ref")
                                .amount(new BigDecimal("25000000"))
                                .status(PaymentTransactionStatus.PENDING)
                                .createdAt(Instant.now().minusSeconds(120))
                                .build();

                when(paymentRepository.findByIdForUpdate(55L)).thenReturn(Optional.of(payment));
                when(paymentTransactionRepository.findByPaymentId(55L)).thenReturn(List.of(abandonedTx));
                when(vnPayGateway.createPaymentUrl(eq(new BigDecimal("25000000")), anyString(), eq("127.0.0.1"),
                                eq(deadline)))
                                .thenReturn("https://sandbox.vnpayment.vn/pay/new");

                var session = paymentService.createVnpaySession(42L, 55L, "127.0.0.1");

                assertEquals(PaymentTransactionStatus.FAILED, abandonedTx.getStatus());
                verify(paymentTransactionRepository).save(abandonedTx);
                verify(paymentTransactionService).createPendingTransaction(eq(55L), eq(PaymentProvider.VNPAY), isNull(),
                                anyString());
                assertEquals("https://sandbox.vnpayment.vn/pay/new", session.getPaymentUrl());
        }

        @Test
        void createVnpaySessionThrowsWhenPaidCancelledOrExpired() {
                Payment paid = Payment.builder().id(60L).orderId(201L).method(PaymentMethod.VNPAY)
                                .status(PaymentStatus.PAID).expiresAt(Instant.now().plusSeconds(300)).build();
                when(paymentRepository.findByIdForUpdate(60L)).thenReturn(Optional.of(paid));
                assertThrows(InvalidPaymentStatusException.class,
                                () -> paymentService.createVnpaySession(42L, 60L, "127.0.0.1"));

                Payment expired = Payment.builder().id(61L).orderId(202L).method(PaymentMethod.VNPAY)
                                .status(PaymentStatus.PENDING).expiresAt(Instant.now().minusSeconds(10)).build();
                when(paymentRepository.findByIdForUpdate(61L)).thenReturn(Optional.of(expired));
                assertThrows(InvalidPaymentStatusException.class,
                                () -> paymentService.createVnpaySession(42L, 61L, "127.0.0.1"));

                Payment cancelled = Payment.builder().id(62L).orderId(203L).method(PaymentMethod.VNPAY)
                                .status(PaymentStatus.CANCELLED).expiresAt(Instant.now().plusSeconds(300)).build();
                when(paymentRepository.findByIdForUpdate(62L)).thenReturn(Optional.of(cancelled));
                assertThrows(InvalidPaymentStatusException.class,
                                () -> paymentService.createVnpaySession(42L, 62L, "127.0.0.1"));

                Payment refunded = Payment.builder().id(63L).orderId(204L).method(PaymentMethod.VNPAY)
                                .status(PaymentStatus.REFUNDED).expiresAt(Instant.now().plusSeconds(300)).build();
                when(paymentRepository.findByIdForUpdate(63L)).thenReturn(Optional.of(refunded));
                assertThrows(InvalidPaymentStatusException.class,
                                () -> paymentService.createVnpaySession(42L, 63L, "127.0.0.1"));
        }

        @Test
        void recordCodPaymentRecordsCollectorAndTimestamp() {
                Payment pendingCod = Payment.builder()
                                .id(70L)
                                .orderId(300L)
                                .method(PaymentMethod.COD)
                                .amount(new BigDecimal("19000000"))
                                .status(PaymentStatus.PENDING)
                                .createdAt(Instant.now())
                                .build();
                when(paymentRepository.findByOrderIdForUpdate(300L)).thenReturn(Optional.of(pendingCod));
                when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

                RecordCodPaymentRequest request = new RecordCodPaymentRequest();
                request.setOrderId(300L);

                var response = paymentService.recordCodPayment(84L, request);

                assertEquals(PaymentStatus.PAID, response.getStatus());
                assertEquals(84L, response.getCollectedByUserId());
                assertNotNull(response.getCollectedAt());
                assertEquals(84L, pendingCod.getCollectedByUserId());
                assertEquals(response.getCollectedAt(), pendingCod.getCollectedAt());
                verify(orderQueryService).validateOrderDelivered(300L);
        }

        @Test
        void recordCodPaymentRejectsWhenActorIsOrderOwner() {
                Payment pendingCod = Payment.builder()
                                .id(71L)
                                .orderId(301L)
                                .method(PaymentMethod.COD)
                                .amount(new BigDecimal("19000000"))
                                .status(PaymentStatus.PENDING)
                                .createdAt(Instant.now())
                                .build();
                when(paymentRepository.findByOrderIdForUpdate(301L)).thenReturn(Optional.of(pendingCod));
                when(orderQueryService.getOrderOwnerId(301L)).thenReturn(84L);

                RecordCodPaymentRequest request = new RecordCodPaymentRequest();
                request.setOrderId(301L);

                var ex = assertThrows(org.akira.laptopstore.exception.BusinessException.class,
                                () -> paymentService.recordCodPayment(84L, request));
                assertEquals(org.springframework.http.HttpStatus.FORBIDDEN, ex.getStatus());
                assertEquals("SELF_ORDER_OPERATION_FORBIDDEN", ex.getCode());
                verify(paymentRepository, never()).save(any());
                verify(orderQueryService, never()).validateOrderDelivered(anyLong());
        }

        @Test
        void recordCodPaymentSucceedsWhenCollectorIsDifferentStaff() {
                Payment pendingCod = Payment.builder()
                                .id(72L)
                                .orderId(302L)
                                .method(PaymentMethod.COD)
                                .amount(new BigDecimal("19000000"))
                                .status(PaymentStatus.PENDING)
                                .createdAt(Instant.now())
                                .build();
                when(paymentRepository.findByOrderIdForUpdate(302L)).thenReturn(Optional.of(pendingCod));
                when(orderQueryService.getOrderOwnerId(302L)).thenReturn(500L);
                when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

                RecordCodPaymentRequest request = new RecordCodPaymentRequest();
                request.setOrderId(302L);

                var response = paymentService.recordCodPayment(84L, request);

                assertEquals(PaymentStatus.PAID, response.getStatus());
                assertEquals(84L, response.getCollectedByUserId());
                verify(orderQueryService).validateOrderDelivered(302L);
        }

        @Test
        void createVnpaySessionUsesLocalhostReturnUrlWhenRequestOriginIsLocalhost() {
                Instant deadline = Instant.now().plusSeconds(900);
                Payment payment = Payment.builder()
                                .id(55L)
                                .orderId(100L)
                                .method(PaymentMethod.VNPAY)
                                .amount(new BigDecimal("25000000"))
                                .status(PaymentStatus.PENDING)
                                .expiresAt(deadline)
                                .build();

                when(paymentRepository.findByIdForUpdate(55L)).thenReturn(Optional.of(payment));
                when(paymentTransactionRepository.findByPaymentId(55L)).thenReturn(List.of());
                when(vnPayGateway.createPaymentUrl(
                                eq(new BigDecimal("25000000")),
                                anyString(),
                                eq("127.0.0.1"),
                                eq(deadline),
                                eq("http://localhost:5173/payment/vnpay-return")))
                                .thenReturn("https://sandbox.vnpayment.vn/pay/local");

                var session = paymentService.createVnpaySession(42L, 55L, "127.0.0.1", "http://localhost:5173");

                assertEquals("https://sandbox.vnpayment.vn/pay/local", session.getPaymentUrl());
                verify(vnPayGateway).createPaymentUrl(
                                eq(new BigDecimal("25000000")),
                                anyString(),
                                eq("127.0.0.1"),
                                eq(deadline),
                                eq("http://localhost:5173/payment/vnpay-return"));
        }

        @Test
        void createVnpaySessionIgnoresUntrustedExternalOrigin() {
                Instant deadline = Instant.now().plusSeconds(900);
                Payment payment = Payment.builder()
                                .id(55L)
                                .orderId(100L)
                                .method(PaymentMethod.VNPAY)
                                .amount(new BigDecimal("25000000"))
                                .status(PaymentStatus.PENDING)
                                .expiresAt(deadline)
                                .build();

                when(paymentRepository.findByIdForUpdate(55L)).thenReturn(Optional.of(payment));
                when(paymentTransactionRepository.findByPaymentId(55L)).thenReturn(List.of());
                when(vnPayGateway.createPaymentUrl(eq(new BigDecimal("25000000")), anyString(), eq("127.0.0.1"),
                                eq(deadline)))
                                .thenReturn("https://sandbox.vnpayment.vn/pay/default");

                var session = paymentService.createVnpaySession(42L, 55L, "127.0.0.1", "https://evil.example.com");

                assertEquals("https://sandbox.vnpayment.vn/pay/default", session.getPaymentUrl());
                verify(vnPayGateway).createPaymentUrl(eq(new BigDecimal("25000000")), anyString(), eq("127.0.0.1"),
                                eq(deadline));
        }

        @Test
        void createVnpaySessionReusesRecentPendingTransactionWithinCooldown() {
                Instant deadline = Instant.now().plusSeconds(600);
                Payment payment = Payment.builder()
                                .id(55L)
                                .orderId(200L)
                                .method(PaymentMethod.VNPAY)
                                .amount(new BigDecimal("25000000"))
                                .status(PaymentStatus.PENDING)
                                .expiresAt(deadline)
                                .build();
                PaymentTransaction recentPending = PaymentTransaction.builder()
                                .id(902L)
                                .payment(payment)
                                .provider(PaymentProvider.VNPAY)
                                .providerReference("recent-ref-123")
                                .amount(new BigDecimal("25000000"))
                                .status(PaymentTransactionStatus.PENDING)
                                .createdAt(Instant.now().minusSeconds(5))
                                .build();

                when(paymentRepository.findByIdForUpdate(55L)).thenReturn(Optional.of(payment));
                when(paymentTransactionRepository.findByPaymentId(55L)).thenReturn(List.of(recentPending));
                when(vnPayGateway.createPaymentUrl(eq(new BigDecimal("25000000")), eq("recent-ref-123"),
                                eq("127.0.0.1"), eq(deadline)))
                                .thenReturn("https://sandbox.vnpayment.vn/pay/reused");

                var session = paymentService.createVnpaySession(42L, 55L, "127.0.0.1");

                assertEquals("https://sandbox.vnpayment.vn/pay/reused", session.getPaymentUrl());
                assertEquals(PaymentTransactionStatus.PENDING, recentPending.getStatus());
                verify(paymentTransactionRepository, never()).save(any(PaymentTransaction.class));
                verify(paymentTransactionService, never()).createPendingTransaction(anyLong(), any(), any(),
                                anyString());
        }

        @Test
        void createVnpaySessionRejectsWhenAttemptLimitExceeded() {
                Instant deadline = Instant.now().plusSeconds(600);
                Payment payment = Payment.builder()
                                .id(55L)
                                .orderId(200L)
                                .method(PaymentMethod.VNPAY)
                                .amount(new BigDecimal("25000000"))
                                .status(PaymentStatus.PENDING)
                                .expiresAt(deadline)
                                .build();
                List<PaymentTransaction> fiveFailedTxs = java.util.stream.IntStream.range(0, 5)
                                .mapToObj(i -> PaymentTransaction.builder()
                                                .id(1000L + i)
                                                .payment(payment)
                                                .provider(PaymentProvider.VNPAY)
                                                .providerReference("ref-" + i)
                                                .amount(new BigDecimal("25000000"))
                                                .status(PaymentTransactionStatus.FAILED)
                                                .createdAt(Instant.now().minusSeconds(120L + i))
                                                .build())
                                .toList();

                when(paymentRepository.findByIdForUpdate(55L)).thenReturn(Optional.of(payment));
                when(paymentTransactionRepository.findByPaymentId(55L)).thenReturn(fiveFailedTxs);

                var ex = assertThrows(org.akira.laptopstore.exception.BusinessException.class,
                                () -> paymentService.createVnpaySession(42L, 55L, "127.0.0.1"));
                assertEquals(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS, ex.getStatus());
                assertEquals("VNPAY_ATTEMPT_LIMIT_EXCEEDED", ex.getCode());
                verify(paymentTransactionService, never()).createPendingTransaction(anyLong(), any(), any(),
                                anyString());
        }
}
