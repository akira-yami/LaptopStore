package org.akira.laptopstore.order.service;

import org.akira.laptopstore.cart.service.CartService;
import org.akira.laptopstore.catalog.service.CatalogCheckoutService;
import org.akira.laptopstore.inventory.service.InventoryService;
import org.akira.laptopstore.order.dto.response.OrderDashboardAnalyticsResponse;
import org.akira.laptopstore.order.dto.response.RevenuePointResponse;
import org.akira.laptopstore.order.dto.response.TopSellingProductResponse;
import org.akira.laptopstore.order.entity.enums.OrderStatus;
import org.akira.laptopstore.order.mapper.OrderMapper;
import org.akira.laptopstore.order.repository.OrderItemRepository;
import org.akira.laptopstore.order.repository.OrderRepository;
import org.akira.laptopstore.order.repository.OrderStatusHistoryRepository;
import org.akira.laptopstore.order.service.impl.OrderCheckoutSupport;
import org.akira.laptopstore.order.service.impl.OrderExpirationTxHelper;
import org.akira.laptopstore.order.service.impl.OrderServiceImpl;
import org.akira.laptopstore.promotion.service.CouponService;
import org.akira.laptopstore.promotion.service.LoyaltyService;
import org.akira.laptopstore.user.service.AddressService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderDashboardAnalyticsServiceTest {

    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @Mock private OrderRepository orders;
    @Mock private OrderItemRepository orderItems;
    @Mock private OrderStatusHistoryRepository histories;
    @Mock private CartService cartService;
    @Mock private CatalogCheckoutService catalogCheckoutService;
    @Mock private InventoryService inventoryService;
    @Mock private AddressService addressService;
    @Mock private CouponService couponService;
    @Mock private LoyaltyService loyaltyService;
    @Mock private ApplicationEventPublisher eventPublisher;

    private OrderServiceImpl service;

    @BeforeEach
    void setUp() {
        OrderCheckoutSupport checkoutSupport = new OrderCheckoutSupport(addressService, couponService);
        OrderExpirationTxHelper expirationTxHelper = new OrderExpirationTxHelper(
                orders, orderItems, histories, inventoryService, couponService, eventPublisher);
        service = new OrderServiceImpl(
                orders,
                orderItems,
                histories,
                new OrderMapper(),
                cartService,
                catalogCheckoutService,
                inventoryService,
                couponService,
                loyaltyService,
                checkoutSupport,
                expirationTxHelper,
                eventPublisher
        );
    }

    @Test
    void getDashboardAnalyticsForAdminBuildsContinuousDailyRevenueSeriesAndTopProducts() {
        LocalDate today = LocalDate.now(VIETNAM_ZONE);
        LocalDate twoDaysAgo = today.minusDays(2);
        Instant todayMorning = today.atTime(9, 30).atZone(VIETNAM_ZONE).toInstant();
        Instant todayEvening = today.atTime(18, 15).atZone(VIETNAM_ZONE).toInstant();
        Instant twoDaysAgoNoon = twoDaysAgo.atTime(12, 0).atZone(VIETNAM_ZONE).toInstant();

        when(orders.findStatusAmountsSince(eq(OrderStatus.DELIVERED), any(Instant.class)))
                .thenReturn(List.of(
                        new Object[]{twoDaysAgoNoon, new BigDecimal("18000000")},
                        new Object[]{todayMorning, new BigDecimal("25000000")},
                        new Object[]{todayEvening, new BigDecimal("15000000")}
                ));
        when(orderItems.findTopSellingProductsByOrderStatus(eq(OrderStatus.DELIVERED), eq(PageRequest.of(0, 5))))
                .thenReturn(List.of(
                        new Object[]{101L, "ThinkPad X1 Carbon", 12L, new BigDecimal("420000000")},
                        new Object[]{102L, "MacBook Air M3", 8L, new BigDecimal("240000000")}
                ));

        OrderDashboardAnalyticsResponse result = service.getDashboardAnalytics(7, 5, true);

        assertNotNull(result.getRevenueSeries());
        assertEquals(7, result.getRevenueSeries().size());

        RevenuePointResponse todayPoint = result.getRevenueSeries().get(6);
        assertEquals(today.toString(), todayPoint.getDate());
        assertEquals(new BigDecimal("40000000"), todayPoint.getRevenue());
        assertEquals(2L, todayPoint.getOrderCount());

        RevenuePointResponse yesterdayPoint = result.getRevenueSeries().get(5);
        assertEquals(today.minusDays(1).toString(), yesterdayPoint.getDate());
        assertEquals(BigDecimal.ZERO, yesterdayPoint.getRevenue());
        assertEquals(0L, yesterdayPoint.getOrderCount());

        RevenuePointResponse twoDaysAgoPoint = result.getRevenueSeries().get(4);
        assertEquals(twoDaysAgo.toString(), twoDaysAgoPoint.getDate());
        assertEquals(new BigDecimal("18000000"), twoDaysAgoPoint.getRevenue());
        assertEquals(1L, twoDaysAgoPoint.getOrderCount());

        assertEquals(2, result.getTopSellingProducts().size());
        TopSellingProductResponse first = result.getTopSellingProducts().get(0);
        assertEquals(101L, first.getProductId());
        assertEquals("ThinkPad X1 Carbon", first.getProductName());
        assertEquals(12L, first.getTotalQuantitySold());
        assertEquals(new BigDecimal("420000000"), first.getTotalRevenue());
    }

    @Test
    void getDashboardAnalyticsForStaffOmitsRevenueSeriesAndMasksProductRevenue() {
        when(orderItems.findTopSellingProductsByOrderStatus(eq(OrderStatus.DELIVERED), eq(PageRequest.of(0, 5))))
                .thenReturn(List.<Object[]>of(
                        new Object[]{101L, "ThinkPad X1 Carbon", 12L, new BigDecimal("420000000")}
                ));

        OrderDashboardAnalyticsResponse result = service.getDashboardAnalytics(7, 5, false);

        verify(orders, never()).findStatusAmountsSince(any(), any());
        assertNull(result.getRevenueSeries());
        assertEquals(1, result.getTopSellingProducts().size());
        assertEquals(101L, result.getTopSellingProducts().get(0).getProductId());
        assertEquals("ThinkPad X1 Carbon", result.getTopSellingProducts().get(0).getProductName());
        assertEquals(12L, result.getTopSellingProducts().get(0).getTotalQuantitySold());
        assertNull(result.getTopSellingProducts().get(0).getTotalRevenue());
    }

    @Test
    void getDashboardAnalyticsClampsOutOfRangeParamsAndHandlesEmptyData() {
        when(orders.findStatusAmountsSince(eq(OrderStatus.DELIVERED), any(Instant.class)))
                .thenReturn(List.of());
        when(orderItems.findTopSellingProductsByOrderStatus(eq(OrderStatus.DELIVERED), eq(PageRequest.of(0, 5))))
                .thenReturn(List.of());

        OrderDashboardAnalyticsResponse defaultClamped = service.getDashboardAnalytics(0, -3, true);
        assertEquals(30, defaultClamped.getRevenueSeries().size());
        assertTrue(defaultClamped.getTopSellingProducts().isEmpty());

        when(orderItems.findTopSellingProductsByOrderStatus(eq(OrderStatus.DELIVERED), eq(PageRequest.of(0, 20))))
                .thenReturn(List.of());

        OrderDashboardAnalyticsResponse maxClamped = service.getDashboardAnalytics(999, 100, true);
        assertEquals(365, maxClamped.getRevenueSeries().size());
        verify(orderItems).findTopSellingProductsByOrderStatus(OrderStatus.DELIVERED, PageRequest.of(0, 20));
    }
}
