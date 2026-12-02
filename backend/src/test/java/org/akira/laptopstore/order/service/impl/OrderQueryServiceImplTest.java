package org.akira.laptopstore.order.service.impl;

import org.akira.laptopstore.order.dto.response.OrderItemReviewInfo;
import org.akira.laptopstore.order.entity.Order;
import org.akira.laptopstore.order.entity.OrderItem;
import org.akira.laptopstore.order.entity.enums.OrderStatus;
import org.akira.laptopstore.order.repository.OrderItemRepository;
import org.akira.laptopstore.order.repository.OrderRepository;
import org.akira.laptopstore.user.dto.PublicUserProfile;
import org.akira.laptopstore.user.service.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderQueryServiceImplTest {

    @Mock private OrderRepository orderRepository;
    @Mock private OrderItemRepository orderItemRepository;
    @Mock private UserService userService;

    @InjectMocks private OrderQueryServiceImpl orderQueryService;

    @Test
    void getOrderItemsForReviewEnrichesReviewerNameAndAvatarInBatch() {
        Order order1 = Order.builder().id(10L).userId(42L).orderCode("ORD-10").status(OrderStatus.DELIVERED).build();
        Order order2 = Order.builder().id(11L).userId(99L).orderCode("ORD-11").status(OrderStatus.DELIVERED).build();
        OrderItem item1 = OrderItem.builder()
                .id(101L).order(order1).productId(7L).variantId(70L)
                .productName("HP Envy 16").variantName("16GB - 512GB").build();
        OrderItem item2 = OrderItem.builder()
                .id(102L).order(order2).productId(7L).variantId(71L)
                .productName("HP Envy 16").variantName("32GB - 1TB").build();

        when(orderItemRepository.findAllWithOrderByIdIn(List.of(101L, 102L))).thenReturn(List.of(item1, item2));
        when(userService.getPublicProfiles(List.of(42L, 99L))).thenReturn(Map.of(
                42L, new PublicUserProfile(42L, "Phan Anh Khang", "/api/v1/users/42/avatar?v=1")
        ));

        List<OrderItemReviewInfo> infos = orderQueryService.getOrderItemsForReview(List.of(101L, 102L));

        assertEquals(2, infos.size());
        assertEquals("ORD-10", infos.get(0).getOrderCode());
        assertEquals("Phan Anh Khang", infos.get(0).getReviewerName());
        assertEquals("/api/v1/users/42/avatar?v=1", infos.get(0).getReviewerAvatarUrl());
        assertNull(infos.get(1).getReviewerName());
        assertNull(infos.get(1).getReviewerAvatarUrl());
        verify(userService).getPublicProfiles(List.of(42L, 99L));
    }

    @Test
    void getOrderItemForReviewEnrichesReviewerInfo() {
        Order order = Order.builder().id(10L).userId(42L).status(OrderStatus.DELIVERED).build();
        OrderItem item = OrderItem.builder()
                .id(101L).order(order).productId(7L).variantId(70L)
                .productName("HP Envy 16").variantName("16GB - 512GB").build();
        when(orderItemRepository.findById(101L)).thenReturn(Optional.of(item));
        when(userService.getPublicProfiles(List.of(42L))).thenReturn(Map.of(
                42L, new PublicUserProfile(42L, "Phan Anh Khang", "https://cdn.example.com/a.jpg")
        ));

        OrderItemReviewInfo info = orderQueryService.getOrderItemForReview(101L);

        assertEquals("Phan Anh Khang", info.getReviewerName());
        assertEquals("https://cdn.example.com/a.jpg", info.getReviewerAvatarUrl());
    }
}
