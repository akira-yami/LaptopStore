package org.akira.laptopstore.ai.tool;

import org.akira.laptopstore.ai.dto.ContextualChatResponse.ProductCard;
import org.akira.laptopstore.ai.service.ChatbotCatalogService;
import org.akira.laptopstore.ai.service.result.ChatbotContext;
import org.akira.laptopstore.catalog.dto.request.ProductSearchCriteria;
import org.akira.laptopstore.catalog.dto.response.BrandResponse;
import org.akira.laptopstore.catalog.dto.response.CatalogProductAiSnapshot;
import org.akira.laptopstore.catalog.dto.response.CatalogVariantAiSnapshot;
import org.akira.laptopstore.catalog.dto.response.CategoryResponse;
import org.akira.laptopstore.catalog.dto.response.ProductSummaryResponse;
import org.akira.laptopstore.catalog.service.BrandService;
import org.akira.laptopstore.catalog.service.CatalogAiQueryService;
import org.akira.laptopstore.catalog.service.CategoryService;
import org.akira.laptopstore.catalog.service.ProductService;
import org.akira.laptopstore.exception.ResourceNotFoundException;
import org.akira.laptopstore.order.dto.response.OrderItemResponse;
import org.akira.laptopstore.order.dto.response.OrderResponse;
import org.akira.laptopstore.order.dto.response.OrderSummaryResponse;
import org.akira.laptopstore.order.entity.enums.CheckoutPaymentMethod;
import org.akira.laptopstore.order.entity.enums.OrderStatus;
import org.akira.laptopstore.order.service.OrderService;
import org.akira.laptopstore.promotion.dto.response.AvailableCouponResponse;
import org.akira.laptopstore.promotion.enums.DiscountType;
import org.akira.laptopstore.promotion.service.CouponService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ChatbotToolsTest {

    @Mock private BrandService brandService;
    @Mock private CategoryService categoryService;
    @Mock private ProductService productService;
    @Mock private CatalogAiQueryService catalogAiQueryService;
    @Mock private ChatbotCatalogService chatbotCatalogService;
    @Mock private OrderService orderService;
    @Mock private CouponService couponService;

    private ChatbotTools tools;

    @BeforeEach
    void setUp() {
        tools = new ChatbotTools(
                brandService,
                categoryService,
                productService,
                catalogAiQueryService,
                chatbotCatalogService,
                orderService,
                couponService
        );
    }

    private ToolContext contextWith(Long userId, Map<Long, ProductCard> collectedCards) {
        Map<String, Object> map = new LinkedHashMap<>();
        if (userId != null) {
            map.put(ChatbotTools.USER_ID_CONTEXT_KEY, userId);
        }
        map.put(ChatbotTools.COLLECTED_CARDS_CONTEXT_KEY, collectedCards);
        return new ToolContext(map);
    }

    private CatalogVariantAiSnapshot variant(long variantId, long productId, String name, BigDecimal price, int qty) {
        return new CatalogVariantAiSnapshot(
                variantId, productId, name, "SKU-" + variantId,
                "16GB", "512GB", "Đen", price, qty, true, true,
                "Core i7", "RTX 4060", "15.6 inch", "76Wh", "2.1 kg", "Windows 11", "/uploads/" + productId + ".jpg",
                price.add(BigDecimal.valueOf(1_000_000)), price
        );
    }

    private CatalogProductAiSnapshot productSnapshot(long productId, String name, CatalogVariantAiSnapshot... variants) {
        return new CatalogProductAiSnapshot(
                productId, name, "Mô tả " + name, 1L, "ASUS", 2L, "Laptop Gaming",
                "Core i7", "RTX 4060", "15.6 inch", "76Wh", "2.1 kg", "Windows 11",
                true, "/uploads/" + productId + ".jpg", List.of(variants)
        );
    }

    @Test
    void listBrandsAndCategoriesReturnActiveCatalogData() {
        when(brandService.findAllBrands()).thenReturn(List.of(
                BrandResponse.builder().id(1L).name("ASUS").description("Gaming & Văn phòng").active(true).build(),
                BrandResponse.builder().id(2L).name("Hidden").active(false).build()
        ));
        when(categoryService.findAllCategories()).thenReturn(List.of(
                CategoryResponse.builder().id(10L).name("Laptop Gaming").description("Hiệu năng cao").active(true).build()
        ));

        var brands = tools.listBrands();
        var categories = tools.listCategories();

        assertThat(brands).hasSize(1);
        assertThat(brands.getFirst().name()).isEqualTo("ASUS");
        assertThat(categories).hasSize(1);
        assertThat(categories.getFirst().name()).isEqualTo("Laptop Gaming");
    }

    @Test
    void searchProductsFiltersActiveCatalogAndRecordsVerifiedCards() {
        ProductSummaryResponse summary = new ProductSummaryResponse();
        summary.setId(10L);
        summary.setName("ASUS ROG Strix");
        summary.setBrandName("ASUS");
        summary.setCategoryName("Laptop Gaming");
        summary.setActive(true);
        summary.setStatus("ACTIVE");
        summary.setStartingPrice(BigDecimal.valueOf(32_000_000));

        when(productService.searchAndFilterProducts(any(ProductSearchCriteria.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(summary), PageRequest.of(0, 5), 50));
        var v = variant(101L, 10L, "ASUS ROG Strix", BigDecimal.valueOf(32_000_000), 3);
        when(catalogAiQueryService.getProductsForAiByIds(List.of(10L)))
                .thenReturn(List.of(productSnapshot(10L, "ASUS ROG Strix", v)));

        Map<Long, ProductCard> collected = new LinkedHashMap<>();
        var result = tools.searchProducts(
                "ROG", "ASUS", "Laptop Gaming", "16GB", "512GB",
                BigDecimal.valueOf(25_000_000), BigDecimal.valueOf(40_000_000), "asc",
                true, 0,
                contextWith(null, collected)
        );

        ArgumentCaptor<ProductSearchCriteria> criteriaCaptor = ArgumentCaptor.forClass(ProductSearchCriteria.class);
        verify(productService).searchAndFilterProducts(criteriaCaptor.capture(), any(Pageable.class));
        assertThat(criteriaCaptor.getValue().getStatus()).isEqualTo("ACTIVE");
        assertThat(criteriaCaptor.getValue().getBrandName()).isEqualTo("ASUS");
        assertThat(criteriaCaptor.getValue().isInStockOnly()).isTrue();
        assertThat(result.totalMatchedProducts()).isEqualTo(50);
        assertThat(result.hasMore()).isTrue();
        assertThat(result.products()).hasSize(1);
        var variant = result.products().getFirst().variants().getFirst();
        assertThat(variant.stockQuantity()).isEqualTo(3);
        assertThat(variant.price()).isEqualByComparingTo("32000000");
        assertThat(variant.listPrice()).isEqualByComparingTo("33000000");
        assertThat(variant.discountPrice()).isEqualByComparingTo("32000000");
        assertThat(collected).containsKey(101L);
    }

    @Test
    void searchProductsFallsBackToSemanticSearchWhenStructuredSearchEmpty() {
        when(productService.searchAndFilterProducts(any(ProductSearchCriteria.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        ProductCard card = new ProductCard(20L, 201L, "ThinkPad X1", BigDecimal.valueOf(38_000_000), null);
        when(chatbotCatalogService.resolve("lập trình pin trâu", List.of()))
                .thenReturn(new ChatbotContext("ThinkPad X1 context", List.of(card)));

        Map<Long, ProductCard> collected = new LinkedHashMap<>();
        var result = tools.searchProducts(
                "lập trình pin trâu", null, null, null, null, null, null, null,
                null, null,
                contextWith(null, collected)
        );

        assertThat(result.source()).isEqualTo("SEMANTIC_FALLBACK");
        assertThat(result.totalMatchedProducts()).isZero();
        assertThat(result.semanticSummary()).contains("ThinkPad X1");
        assertThat(collected).containsKey(201L);
    }

    @Test
    void strictSearchDoesNotOfferSemanticMatchesWhenNoProductFitsTheFilters() {
        when(productService.searchAndFilterProducts(any(ProductSearchCriteria.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        var result = tools.searchProducts("ThinkPad", "Lenovo", null, null, null,
                null, BigDecimal.valueOf(10_000_000), "asc", true, 0,
                contextWith(null, new LinkedHashMap<>()));

        assertThat(result.totalMatchedProducts()).isZero();
        assertThat(result.source()).isEqualTo("STRUCTURED");
        verifyNoInteractions(chatbotCatalogService);
    }

    @Test
    void semanticSearchProductsDegradesCleanlyOnModelError() {
        when(chatbotCatalogService.resolve("gaming", List.of()))
                .thenThrow(new NonTransientAiException("embedding down"));

        Map<Long, ProductCard> collected = new LinkedHashMap<>();
        var result = tools.semanticSearchProducts("gaming", contextWith(null, collected));

        assertThat(result.available()).isFalse();
        assertThat(collected).isEmpty();
    }

    @Test
    void getProductDetailReturnsActiveProductAndRejectsInactive() {
        var v = variant(301L, 30L, "MacBook Air M3", BigDecimal.valueOf(27_000_000), 5);
        when(catalogAiQueryService.getProductForAi(30L))
                .thenReturn(Optional.of(productSnapshot(30L, "MacBook Air M3", v)));
        when(catalogAiQueryService.getProductForAi(31L)).thenReturn(Optional.empty());

        Map<Long, ProductCard> collected = new LinkedHashMap<>();
        var found = tools.getProductDetail(30L, contextWith(null, collected));
        var missing = tools.getProductDetail(31L, contextWith(null, collected));

        assertThat(found.found()).isTrue();
        assertThat(found.product().name()).isEqualTo("MacBook Air M3");
        assertThat(collected).containsKey(301L);
        assertThat(missing.found()).isFalse();
    }

    @Test
    void getMyOrdersRequiresAuthenticatedUserFromToolContextAndReadsOnlyOwnOrders() {
        Map<Long, ProductCard> collected = new LinkedHashMap<>();
        var anonymousResult = tools.getMyOrders(null, 5, contextWith(null, collected));

        assertThat(anonymousResult.authenticated()).isFalse();
        verifyNoInteractions(orderService);

        OrderSummaryResponse summary = new OrderSummaryResponse(
                100L, "ORD-100", OrderStatus.SHIPPING, 1,
                BigDecimal.valueOf(25_000_000), "Nguyễn Văn A", Instant.parse("2026-11-30T10:00:00Z"), null
        );
        when(orderService.getOwnOrders(eq(42L), eq(List.of(OrderStatus.SHIPPING)), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(summary)));

        var authResult = tools.getMyOrders("shipping", 50, contextWith(42L, collected));

        assertThat(authResult.authenticated()).isTrue();
        assertThat(authResult.orders()).hasSize(1);
        assertThat(authResult.orders().getFirst().orderCode()).isEqualTo("ORD-100");
        assertThat(authResult.orders().getFirst().statusLabel()).isEqualTo("Đang giao hàng");
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(orderService).getOwnOrders(eq(42L), eq(List.of(OrderStatus.SHIPPING)), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getPageSize()).isEqualTo(10);
    }

    @Test
    void getMyOrderDetailSupportsIdOrCodeAndHandlesMissingOrUnauthorizedCleanly() {
        Map<Long, ProductCard> collected = new LinkedHashMap<>();
        assertThat(tools.getMyOrderDetail(100L, null, contextWith(null, collected)).authenticated()).isFalse();
        verifyNoInteractions(orderService);

        OrderResponse orderResp = new OrderResponse(
                100L, 42L, "ORD-100", OrderStatus.CONFIRMED,
                BigDecimal.valueOf(25_000_000), BigDecimal.ZERO, BigDecimal.valueOf(30_000), BigDecimal.valueOf(25_030_000),
                "Nguyễn Văn A", "0901234567", "TP.HCM", null, null,
                List.of(new OrderItemResponse(1L, 10L, 101L, "ASUS ROG", "16GB/512GB", "ROG-1",
                        BigDecimal.valueOf(25_000_000), 1, BigDecimal.valueOf(25_000_000))),
                List.of(), Instant.parse("2026-11-30T10:00:00Z"), Instant.parse("2026-11-30T10:05:00Z"),
                CheckoutPaymentMethod.COD, null
        );
        when(orderService.getOwnOrderByCode(42L, "ORD-100")).thenReturn(orderResp);

        var byCode = tools.getMyOrderDetail(null, "ORD-100", contextWith(42L, collected));
        assertThat(byCode.authenticated()).isTrue();
        assertThat(byCode.found()).isTrue();
        assertThat(byCode.order().orderCode()).isEqualTo("ORD-100");
        assertThat(byCode.order().items()).hasSize(1);

        when(orderService.getOwnOrder(42L, 999L)).thenThrow(new ResourceNotFoundException("Not found"));
        var notOwned = tools.getMyOrderDetail(999L, null, contextWith(42L, collected));
        assertThat(notOwned.authenticated()).isTrue();
        assertThat(notOwned.found()).isFalse();
    }

    @Test
    void getAvailablePromotionsScopesToPublicForAnonymousAndUserForAuthenticated() {
        AvailableCouponResponse pub = AvailableCouponResponse.builder()
                .id(1L).code("PUBLIC10").discountType(DiscountType.PERCENT)
                .discountValue(BigDecimal.TEN).personal(false).build();
        AvailableCouponResponse vip = AvailableCouponResponse.builder()
                .id(2L).code("VIP100K").discountType(DiscountType.FIXED)
                .discountValue(BigDecimal.valueOf(100_000)).personal(true).build();

        when(couponService.getPublicActiveCoupons()).thenReturn(List.of(pub));
        when(couponService.getAvailableCouponsForUser(42L)).thenReturn(List.of(vip, pub));

        var anonResult = tools.getAvailablePromotions(contextWith(null, new LinkedHashMap<>()));
        assertThat(anonResult.authenticated()).isFalse();
        assertThat(anonResult.coupons()).extracting(ChatbotTools.CouponToolView::code).containsExactly("PUBLIC10");

        var authResult = tools.getAvailablePromotions(contextWith(42L, new LinkedHashMap<>()));
        assertThat(authResult.authenticated()).isTrue();
        assertThat(authResult.coupons()).extracting(ChatbotTools.CouponToolView::code).containsExactly("VIP100K", "PUBLIC10");
    }
}
