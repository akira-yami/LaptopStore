package org.akira.laptopstore.order.service;

import org.akira.laptopstore.order.entity.Order;
import org.akira.laptopstore.order.entity.OrderStatusHistory;
import org.akira.laptopstore.order.entity.enums.CheckoutPaymentMethod;
import org.akira.laptopstore.order.entity.enums.OrderStatus;
import org.akira.laptopstore.order.event.OrderStatusChangedEvent;
import org.akira.laptopstore.order.repository.OrderRepository;
import org.akira.laptopstore.order.repository.OrderStatusHistoryRepository;
import org.akira.laptopstore.order.service.impl.OrderPaymentServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderPaymentServiceImplTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private OrderStatusHistoryRepository orderStatusHistoryRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private OrderPaymentServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new OrderPaymentServiceImpl(orderRepository, orderStatusHistoryRepository, eventPublisher);
    }

    @Test
    @DisplayName("confirmOnlinePayment chuyển PENDING_PAYMENT -> CONFIRMED và phát OrderStatusChangedEvent")
    void confirmOnlinePayment_ShouldPublishOrderStatusChangedEvent() {
        Order order = Order.builder()
                .id(15L)
                .orderCode("ORD-15")
                .userId(42L)
                .status(OrderStatus.PENDING_PAYMENT)
                .paymentMethod(CheckoutPaymentMethod.VNPAY)
                .totalAmount(new BigDecimal("25000000"))
                .build();
        when(orderRepository.findByIdForUpdate(15L)).thenReturn(Optional.of(order));

        boolean confirmed = service.confirmOnlinePayment(15L);

        assertTrue(confirmed);
        assertEquals(OrderStatus.CONFIRMED, order.getStatus());
        verify(orderRepository).save(order);
        ArgumentCaptor<OrderStatusHistory> historyCaptor = ArgumentCaptor.forClass(OrderStatusHistory.class);
        verify(orderStatusHistoryRepository).save(historyCaptor.capture());
        assertEquals("Thanh toán trực tuyến VNPay thành công", historyCaptor.getValue().getNote());

        ArgumentCaptor<OrderStatusChangedEvent> eventCaptor = ArgumentCaptor.forClass(OrderStatusChangedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        OrderStatusChangedEvent event = eventCaptor.getValue();
        assertEquals(15L, event.orderId());
        assertEquals("ORD-15", event.orderCode());
        assertEquals(42L, event.userId());
        assertEquals(OrderStatus.PENDING_PAYMENT, event.fromStatus());
        assertEquals(OrderStatus.CONFIRMED, event.toStatus());
    }

    @Test
    @DisplayName("confirmOnlinePayment idempotent khi đơn đã CONFIRMED và không phát event trùng")
    void confirmOnlinePayment_WhenAlreadyConfirmed_ShouldReturnTrueWithoutPublishingEvent() {
        Order order = Order.builder()
                .id(16L)
                .status(OrderStatus.CONFIRMED)
                .build();
        when(orderRepository.findByIdForUpdate(16L)).thenReturn(Optional.of(order));

        assertTrue(service.confirmOnlinePayment(16L));
        verifyNoInteractions(eventPublisher);
    }

    @Test
    @DisplayName("confirmOnlinePayment trả về false khi đơn đã CANCELLED và không phát event")
    void confirmOnlinePayment_WhenCancelled_ShouldReturnFalseWithoutPublishingEvent() {
        Order order = Order.builder()
                .id(17L)
                .status(OrderStatus.CANCELLED)
                .build();
        when(orderRepository.findByIdForUpdate(17L)).thenReturn(Optional.of(order));

        assertFalse(service.confirmOnlinePayment(17L));
        verifyNoInteractions(eventPublisher);
    }
}
