package org.akira.laptopstore.order.dto;

import org.akira.laptopstore.order.entity.enums.OrderStatus;

import java.math.BigDecimal;

public record RefundEligibility(Long orderId, OrderStatus status, BigDecimal totalAmount) {
}
