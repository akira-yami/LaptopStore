package org.akira.laptopstore.order.mapper;

import org.akira.laptopstore.order.dto.response.OrderItemResponse;
import org.akira.laptopstore.order.dto.response.OrderResponse;
import org.akira.laptopstore.order.dto.response.OrderSummaryResponse;
import org.akira.laptopstore.order.dto.response.OrderStatusHistoryResponse;
import org.akira.laptopstore.order.entity.Order;
import org.akira.laptopstore.order.entity.OrderItem;
import org.akira.laptopstore.order.entity.OrderStatusHistory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Component
public class OrderMapper {

    public OrderResponse toResponse(Order order, List<OrderItem> items,
                                    List<OrderStatusHistory> statusHistories) {
        return toResponse(order, items, statusHistories, Map.of());
    }

    public OrderResponse toResponse(Order order, List<OrderItem> items,
                                    List<OrderStatusHistory> statusHistories,
                                    Map<Long, String> actorNames) {
        Map<Long, String> safeActorNames = actorNames != null ? actorNames : Map.of();
        return new OrderResponse(
                order.getId(), order.getUserId(), order.getOrderCode(), order.getStatus(),
                order.getSubtotal(), order.getDiscountAmount(), order.getShippingFee(), order.getTotalAmount(),
                order.getRecipientName(), order.getRecipientPhone(), order.getShippingAddress(),
                order.getCouponCodeSnapshot(),
                order.getNote(),
                items.stream().map(this::toItemResponse).toList(),
                statusHistories.stream().map(h -> toStatusHistoryResponse(h, safeActorNames)).toList(),
                order.getCreatedAt(), order.getUpdatedAt(), order.getPaymentMethod(),
                order.getCancellationRequestReason(), order.isRefundHold()
        );
    }

    public OrderSummaryResponse toSummaryResponse(Order order, int totalItems) {
        return new OrderSummaryResponse(
                order.getId(), order.getOrderCode(), order.getStatus(), totalItems,
                order.getTotalAmount(), order.getRecipientName(), order.getCreatedAt(),
                order.getCancellationRequestReason(), order.isRefundHold()
        );
    }

    public OrderItemResponse toItemResponse(OrderItem item) {
        BigDecimal lineTotal = item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity()));
        return new OrderItemResponse(
                item.getId(), item.getProductId(), item.getVariantId(), item.getProductName(),
                item.getVariantName(), item.getSku(), item.getUnitPrice(), item.getQuantity(), lineTotal
        );
    }

    public OrderStatusHistoryResponse toStatusHistoryResponse(OrderStatusHistory history) {
        return toStatusHistoryResponse(history, Map.of());
    }

    public OrderStatusHistoryResponse toStatusHistoryResponse(OrderStatusHistory history, Map<Long, String> actorNames) {
        Long actorId = history.getChangedByUserId();
        String actorName = actorId == null ? "Hệ thống" : actorNames.get(actorId);
        return new OrderStatusHistoryResponse(
                history.getId(), history.getFromStatus(), history.getToStatus(),
                history.getChangedAt(), actorId, history.getNote(), actorName
        );
    }
}
