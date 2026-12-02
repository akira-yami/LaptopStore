package org.akira.laptopstore.payment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import org.akira.laptopstore.exception.BusinessException;
import org.akira.laptopstore.order.service.OrderQueryService;
import org.akira.laptopstore.order.service.OrderRefundService;
import org.akira.laptopstore.payment.entity.RefundRequest;
import org.akira.laptopstore.payment.enums.RefundRequestStatus;
import org.akira.laptopstore.payment.repository.PaymentRepository;
import org.akira.laptopstore.payment.repository.RefundRequestEvidenceRepository;
import org.akira.laptopstore.payment.repository.RefundRequestRepository;
import org.akira.laptopstore.payment.service.Impl.RefundRequestServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class RefundRequestServiceImplTest {

    @Mock
    private OrderQueryService orderQueryService;
    @Mock
    private OrderRefundService orderRefundService;
    @Mock
    private PaymentRepository paymentRepository;
    @Mock
    private RefundRequestRepository refundRepository;
    @Mock
    private RefundRequestEvidenceRepository evidenceRepository;
    @Mock
    private StoreCreditService storeCreditService;

    @InjectMocks
    private RefundRequestServiceImpl refundService;

    private RefundRequest pendingRefund(long requestId, long orderId) {
        return RefundRequest.builder()
                .id(requestId)
                .orderId(orderId)
                .amount(new BigDecimal("100000"))
                .reason("Khách đổi ý")
                .status(RefundRequestStatus.PENDING)
                .createdAt(Instant.now())
                .build();
    }

    @Test
    void reviewRejectsWhenAdminIsOrderOwner() {
        RefundRequest refund = pendingRefund(5L, 300L);
        when(refundRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(refund));
        when(orderQueryService.getOrderOwnerId(300L)).thenReturn(77L);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> refundService.review(77L, 5L, true, "ok"));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        assertEquals("SELF_REFUND_DECISION_FORBIDDEN", ex.getCode());
        assertEquals(RefundRequestStatus.PENDING, refund.getStatus());
        verify(orderRefundService, never()).confirmRefund(anyLong(), anyLong(), anyLong());
        verify(orderRefundService, never()).releaseRefundHold(anyLong());
        verify(refundRepository, never()).save(any());
    }

    @Test
    void reviewProceedsWhenAdminIsNotOrderOwner() {
        RefundRequest refund = pendingRefund(6L, 301L);
        when(refundRepository.findByIdForUpdate(6L)).thenReturn(Optional.of(refund));
        when(orderQueryService.getOrderOwnerId(301L)).thenReturn(42L);
        when(refundRepository.save(any(RefundRequest.class))).thenAnswer(inv -> inv.getArgument(0));
        when(evidenceRepository.findEvidenceIds(any())).thenReturn(java.util.List.of());
        when(orderQueryService.getOrderStatuses(any()))
                .thenReturn(java.util.Map.of(301L, org.akira.laptopstore.order.entity.enums.OrderStatus.CONFIRMED));

        var response = refundService.review(99L, 6L, false, "Không đủ điều kiện");

        assertEquals(RefundRequestStatus.REJECTED, response.status());
        assertEquals(99L, refund.getReviewedByUserId());
        verify(orderRefundService).releaseRefundHold(301L);
    }
}
