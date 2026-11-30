package org.akira.laptopstore.mail;

import org.akira.laptopstore.auth.event.UserRegisteredEvent;
import org.akira.laptopstore.mail.listener.AccountEmailNotificationListener;
import org.akira.laptopstore.mail.service.EmailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AccountEmailNotificationListenerTest {

    @Mock
    private EmailService emailService;

    private AccountEmailNotificationListener listener;

    @BeforeEach
    void setUp() {
        listener = new AccountEmailNotificationListener(emailService);
    }

    @Test
    @DisplayName("Gửi email chào mừng khi người dùng mới đăng ký tài khoản thành công")
    void onUserRegistered_ShouldSendWelcomeHtmlEmail() {
        when(emailService.sendHtmlEmail(anyString(), anyString(), anyString())).thenReturn(true);

        UserRegisteredEvent event = new UserRegisteredEvent(
                55L,
                "newuser@example.com",
                "Lê Minh C",
                Instant.now()
        );

        listener.onUserRegistered(event);

        ArgumentCaptor<String> subjectCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> bodyCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService, times(1)).sendHtmlEmail(
                eq("newuser@example.com"),
                subjectCaptor.capture(),
                bodyCaptor.capture()
        );
        assertTrue(subjectCaptor.getValue().contains("LaptopStore"));
        assertTrue(bodyCaptor.getValue().contains("Lê Minh C"));
    }

    @Test
    @DisplayName("Bỏ qua gửi email chào mừng khi event null hoặc email trống và không ném ngoại lệ")
    void onUserRegistered_ShouldHandleInvalidEventGracefully() {
        assertDoesNotThrow(() -> listener.onUserRegistered(null));
        assertDoesNotThrow(() -> listener.onUserRegistered(
                new UserRegisteredEvent(1L, " ", "User", Instant.now())));
        verifyNoInteractions(emailService);
    }
}
