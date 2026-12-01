package org.akira.laptopstore.order.service;

import org.akira.laptopstore.order.dto.RefundEligibility;

public interface OrderRefundService {
    RefundEligibility prepareRefund(Long orderId);

    Long confirmRefund(Long orderId, Long adminId, Long refundRequestId);

    void releaseRefundHold(Long orderId);
}
