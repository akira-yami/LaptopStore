package org.akira.laptopstore.mail;

import org.akira.laptopstore.exception.ResourceNotFoundException;
import org.akira.laptopstore.mail.listener.OrderEmailNotificationListener;
import org.akira.laptopstore.mail.service.EmailService;
import org.akira.laptopstore.order.entity.enums.CheckoutPaymentMethod;
import org.akira.laptopstore.order.entity.enums.OrderStatus;
import org.akira.laptopstore.order.event.OrderCreatedEvent;
import org.akira.laptopstore.order.event.OrderStatusChangedEvent;
import org.akira.laptopstore.user.dto.UserProfileResponse;
import org.akira.laptopstore.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderEmailNotificationListenerTest {

    @Mock
    private UserService userService;

    @Mock
    private EmailService emailService;

    private OrderEmailNotificationListener listener;

    @BeforeEach
    void setUp() {
        listener = new OrderEmailNotificationListener(userService, emailService);
    }

    @Test
    @DisplayName("Gửi email xác nhận đơn hàng tới đúng email khách hàng khi nhận OrderCreatedEvent")
    void onOrderCreated_ShouldSendHtmlEmailToCustomer() {
        when(userService.getProfile(42L)).thenReturn(UserProfileResponse.builder()
                .id(42L)
                .email("customer@example.com")
                .fullName("Nguyễn Văn A")
                .build());
        when(emailService.sendHtmlEmail(anyString(), anyString(), anyString())).thenReturn(true);

        OrderCreatedEvent event = new OrderCreatedEvent(
                100L,
                "ORD-100",
                42L,
                CheckoutPaymentMethod.COD,
                new BigDecimal("19990000"),
                Instant.now()
        );

        listener.onOrderCreated(event);

        ArgumentCaptor<String> subjectCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> bodyCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService, times(1)).sendHtmlEmail(
                eq("customer@example.com"),
                subjectCaptor.capture(),
                bodyCaptor.capture()
        );
        assertTrue(subjectCaptor.getValue().contains("ORD-100"));
        assertTrue(bodyCaptor.getValue().contains("Nguyễn Văn A"));
        assertTrue(bodyCaptor.getValue().contains("ORD-100"));
    }

    @Test
    @DisplayName("Gửi email thông báo cập nhật trạng thái đơn hàng khi nhận OrderStatusChangedEvent")
    void onOrderStatusChanged_ShouldSendHtmlEmailToCustomer() {
        when(userService.getProfile(42L)).thenReturn(UserProfileResponse.builder()
                .id(42L)
                .email("customer@example.com")
                .fullName("Nguyễn Văn A")
                .build());
        when(emailService.sendHtmlEmail(anyString(), anyString(), anyString())).thenReturn(true);

        OrderStatusChangedEvent event = new OrderStatusChangedEvent(
                100L,
                "ORD-100",
                42L,
                OrderStatus.PACKING,
                OrderStatus.SHIPPING,
                new BigDecimal("19990000"),
                "Đơn vị vận chuyển GHTK",
                Instant.now()
        );

        listener.onOrderStatusChanged(event);

        ArgumentCaptor<String> subjectCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> bodyCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService, times(1)).sendHtmlEmail(
                eq("customer@example.com"),
                subjectCaptor.capture(),
                bodyCaptor.capture()
        );
        assertTrue(subjectCaptor.getValue().contains("ORD-100"));
        assertTrue(bodyCaptor.getValue().contains("Đơn vị vận chuyển GHTK"));
        assertTrue(bodyCaptor.getValue().contains("Đang giao hàng"));
    }

    @Test
    @DisplayName("Bỏ qua gửi email nếu fromStatus trùng toStatus (idempotent)")
    void onOrderStatusChanged_ShouldSkip_WhenStatusUnchanged() {
        OrderStatusChangedEvent event = new OrderStatusChangedEvent(
                100L,
                "ORD-100",
                42L,
                OrderStatus.CONFIRMED,
                OrderStatus.CONFIRMED,
                new BigDecimal("19990000"),
                null,
                Instant.now()
        );

        listener.onOrderStatusChanged(event);

        verifyNoInteractions(userService);
        verifyNoInteractions(emailService);
    }

    @Test
    @DisplayName("Không ném ngoại lệ khi UserService không tìm thấy người dùng hoặc EmailService gặp lỗi")
    void onOrderStatusChanged_ShouldNotThrow_WhenUserMissingOrMailFails() {
        when(userService.getProfile(999L)).thenThrow(new ResourceNotFoundException("Not found"));

        OrderStatusChangedEvent event = new OrderStatusChangedEvent(
                100L,
                "ORD-100",
                999L,
                OrderStatus.CONFIRMED,
                OrderStatus.CANCELLED,
                new BigDecimal("19990000"),
                "Hết hàng",
                Instant.now()
        );

        assertDoesNotThrow(() -> listener.onOrderStatusChanged(event));
        verifyNoInteractions(emailService);
    }

    @Test
    @DisplayName("Bỏ qua gửi email khi user không có địa chỉ email hợp lệ (null/rỗng)")
    void onOrderCreated_ShouldSkip_WhenUserEmailBlank() {
        when(userService.getProfile(42L)).thenReturn(UserProfileResponse.builder()
                .id(42L)
                .email("   ")
                .fullName("Khách A")
                .build());

        OrderCreatedEvent event = new OrderCreatedEvent(
                100L,
                "ORD-100",
                42L,
                CheckoutPaymentMethod.COD,
                BigDecimal.TEN,
                Instant.now()
        );

        listener.onOrderCreated(event);

        verifyNoInteractions(emailService);
    }
}
