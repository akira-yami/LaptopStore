package org.akira.laptopstore.ai.tool;

import com.google.genai.errors.ApiException;
import org.akira.laptopstore.ai.dto.ContextualChatResponse.ProductCard;
import org.akira.laptopstore.ai.service.ChatbotCatalogService;
import org.akira.laptopstore.ai.service.result.ChatbotContext;
import org.akira.laptopstore.catalog.dto.request.ProductSearchCriteria;
import org.akira.laptopstore.catalog.dto.response.BrandResponse;
import org.akira.laptopstore.catalog.dto.response.CatalogOverview;
import org.akira.laptopstore.catalog.dto.response.CatalogProductAiSnapshot;
import org.akira.laptopstore.catalog.dto.response.CatalogVariantAiSnapshot;
import org.akira.laptopstore.catalog.dto.response.CategoryResponse;
import org.akira.laptopstore.catalog.dto.response.ProductSummaryResponse;
import org.akira.laptopstore.catalog.service.BrandService;
import org.akira.laptopstore.catalog.service.CatalogAiQueryService;
import org.akira.laptopstore.catalog.service.CategoryService;
import org.akira.laptopstore.catalog.service.ProductService;
import org.akira.laptopstore.exception.ResourceNotFoundException;
import org.akira.laptopstore.exception.ValidationException;
import org.akira.laptopstore.order.dto.response.OrderItemResponse;
import org.akira.laptopstore.order.dto.response.OrderResponse;
import org.akira.laptopstore.order.dto.response.OrderSummaryResponse;
import org.akira.laptopstore.order.entity.enums.OrderStatus;
import org.akira.laptopstore.order.service.OrderService;
import org.akira.laptopstore.promotion.dto.response.AvailableCouponResponse;
import org.akira.laptopstore.promotion.service.CouponService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

@Component
public class ChatbotTools {

    public static final String USER_ID_CONTEXT_KEY = "currentUserId";
    public static final String COLLECTED_CARDS_CONTEXT_KEY = "collectedProductCards";

    private static final Logger log = LoggerFactory.getLogger(ChatbotTools.class);
    private static final int MAX_CARDS = 5;

    private final BrandService brandService;
    private final CategoryService categoryService;
    private final ProductService productService;
    private final CatalogAiQueryService catalogAiQueryService;
    private final ChatbotCatalogService chatbotCatalogService;
    private final OrderService orderService;
    private final CouponService couponService;

    public ChatbotTools(
            BrandService brandService,
            CategoryService categoryService,
            ProductService productService,
            CatalogAiQueryService catalogAiQueryService,
            ChatbotCatalogService chatbotCatalogService,
            OrderService orderService,
            CouponService couponService
    ) {
        this.brandService = brandService;
        this.categoryService = categoryService;
        this.productService = productService;
        this.catalogAiQueryService = catalogAiQueryService;
        this.chatbotCatalogService = chatbotCatalogService;
        this.orderService = orderService;
        this.couponService = couponService;
    }

    @Tool(description = "Liệt kê tất cả nhãn hiệu (thương hiệu laptop) đang được phép bán tại LaptopStore.")
    public List<BrandToolView> listBrands() {
        return brandService.findAllBrands().stream()
                .filter(Objects::nonNull)
                .filter(BrandResponse::isActive)
                .map(b -> new BrandToolView(b.getId(), b.getName(), b.getDescription()))
                .toList();
    }

    @Tool(description = "Liệt kê tất cả loại sản phẩm / danh mục laptop (như Gaming, Văn phòng, Sinh viên, Ultrabook, Đồ họa...) đang hoạt động tại LaptopStore.")
    public List<CategoryToolView> listCategories() {
        return categoryService.findAllCategories().stream()
                .filter(Objects::nonNull)
                .filter(CategoryResponse::isActive)
                .map(c -> new CategoryToolView(c.getId(), c.getName(), c.getDescription()))
                .toList();
    }

    @Tool(description = "Đọc tổng số mẫu laptop đang hiển thị, số mẫu còn hàng, số cấu hình đang bán và tổng số máy còn hàng của toàn LaptopStore từ cơ sở dữ liệu. Dùng cho câu hỏi tổng quan hoặc đếm toàn shop.")
    public CatalogOverview getCatalogOverview() {
        return catalogAiQueryService.getCatalogOverview();
    }

    @Tool(description = "Tìm và đếm các mẫu laptop theo bộ lọc. totalMatchedProducts là số mẫu khớp bộ lọc trong cơ sở dữ liệu. products chỉ là trang hiện tại, tối đa 5 mẫu; số cấu hình trong từng mẫu không phải số mẫu.")
    public ProductSearchToolResult searchProducts(
            @ToolParam(required = false, description = "Từ khóa tìm theo tên máy hoặc SKU") String keyword,
            @ToolParam(required = false, description = "Tên nhãn hiệu/thương hiệu, ví dụ: ASUS, Dell, Lenovo, Apple, HP, Acer, MSI") String brandName,
            @ToolParam(required = false, description = "Tên loại sản phẩm/danh mục, ví dụ: Laptop Gaming, Văn phòng, Ultrabook") String categoryName,
            @ToolParam(required = false, description = "Dung lượng RAM cần lọc, ví dụ: 16GB, 32GB") String ram,
            @ToolParam(required = false, description = "Dung lượng lưu trữ/ổ cứng, ví dụ: 512GB, 1TB") String storage,
            @ToolParam(required = false, description = "Giá tối thiểu tính bằng VND") BigDecimal minPrice,
            @ToolParam(required = false, description = "Giá tối đa tính bằng VND") BigDecimal maxPrice,
            @ToolParam(required = false, description = "Sắp xếp giá: 'asc' (tăng dần) hoặc 'desc' (giảm dần)") String sortPriceDirection,
            @ToolParam(required = false, description = "Chỉ tính mẫu có ít nhất một cấu hình phù hợp còn hàng và mua được") Boolean inStockOnly,
            @ToolParam(required = false, description = "Số trang bắt đầu từ 0, mặc định 0. Chỉ gọi trang tiếp theo khi cần thêm mẫu và hasMore là true") Integer pageNumber,
            ToolContext toolContext
    ) {
        ProductSearchCriteria criteria = new ProductSearchCriteria();
        criteria.setKeyword(blankToNull(keyword));
        criteria.setBrandName(blankToNull(brandName));
        criteria.setCategoryName(blankToNull(categoryName));
        criteria.setRam(blankToNull(ram));
        criteria.setStorage(blankToNull(storage));
        criteria.setMinPrice(minPrice);
        criteria.setMaxPrice(maxPrice);
        if ("asc".equalsIgnoreCase(sortPriceDirection) || "desc".equalsIgnoreCase(sortPriceDirection)) {
            criteria.setSortPriceDirection(sortPriceDirection);
        }
        criteria.setInStockOnly(Boolean.TRUE.equals(inStockOnly));
        criteria.setStatus("ACTIVE");

        int requestedPage = pageNumber == null ? 0 : pageNumber;
        if (requestedPage < 0 || requestedPage > Integer.MAX_VALUE / MAX_CARDS) {
            throw new ValidationException("Số trang tìm sản phẩm không hợp lệ");
        }
        var page = productService.searchAndFilterProducts(criteria, PageRequest.of(requestedPage, MAX_CARDS, Sort.by("id")));
        List<Long> productIds = page.getContent().stream()
                .map(ProductSummaryResponse::getId)
                .filter(Objects::nonNull)
                .distinct()
                .limit(MAX_CARDS)
                .toList();

        if (productIds.isEmpty()) {
            if (page.getTotalElements() == 0 && requestedPage == 0 && isFreeTextSearch(criteria)) {
                SemanticSearchToolResult semantic = semanticSearchProducts(criteria.getKeyword(), toolContext);
                if (semantic.available() && !semantic.products().isEmpty()) {
                    return new ProductSearchToolResult(
                            "SEMANTIC_FALLBACK",
                            0, requestedPage, false,
                            List.of(),
                            semantic.summary(),
                            "Không khớp trực tiếp bộ lọc SQL; đã tìm theo ngữ nghĩa."
                    );
                }
            }
            String message = page.getTotalElements() == 0
                    ? "Không tìm thấy laptop phù hợp với tiêu chí đã chọn."
                    : "Trang hiện tại không có thêm mẫu laptop.";
            return new ProductSearchToolResult("STRUCTURED", page.getTotalElements(), requestedPage,
                    page.hasNext(), List.of(), null, message);
        }

        Map<Long, CatalogProductAiSnapshot> snapshots = catalogAiQueryService.getProductsForAiByIds(productIds).stream()
                .collect(Collectors.toMap(CatalogProductAiSnapshot::productId, p -> p, (a, b) -> a));

        List<ProductDetailToolView> views = productIds.stream()
                .map(snapshots::get)
                .filter(Objects::nonNull)
                .filter(CatalogProductAiSnapshot::active)
                .map(snapshot -> {
                    pickBestSellableVariant(snapshot).ifPresent(best ->
                            recordProductCards(toolContext, List.of(toCard(best))));
                    return toProductDetailView(snapshot);
                })
                .toList();

        return new ProductSearchToolResult("STRUCTURED", page.getTotalElements(), requestedPage,
                page.hasNext(), views, null, null);
    }

    @Tool(description = "Gợi ý một số laptop theo nhu cầu sử dụng. Danh sách này chỉ là gợi ý, không dùng để đếm tổng số sản phẩm hay số sản phẩm khớp bộ lọc.")
    public SemanticSearchToolResult semanticSearchProducts(
            @ToolParam(description = "Mô tả nhu cầu hoặc câu truy vấn ngữ nghĩa về laptop") String query,
            ToolContext toolContext
    ) {
        String clean = blankToNull(query);
        if (clean == null) {
            return new SemanticSearchToolResult(false, List.of(), null, "Câu truy vấn tìm kiếm trống.");
        }
        try {
            ChatbotContext context = chatbotCatalogService.resolve(clean, List.of());
            recordProductCards(toolContext, context.products());
            return new SemanticSearchToolResult(true, context.products(), context.description(), null);
        } catch (TransientAiException | NonTransientAiException | RestClientException | ApiException ex) {
            log.warn("Semantic search tool unavailable ({})", ex.getClass().getSimpleName());
            return new SemanticSearchToolResult(false, List.of(), null,
                    "Tra cứu ngữ nghĩa tạm thời không khả dụng; hãy thử searchProducts theo từ khóa/nhãn hiệu/danh mục.");
        }
    }

    @Tool(description = "Xem thông số kỹ thuật chi tiết và danh sách cấu hình còn bán của một sản phẩm laptop theo productId.")
    public ProductDetailLookupResult getProductDetail(
            @ToolParam(description = "ID sản phẩm laptop cần xem chi tiết") Long productId,
            ToolContext toolContext
    ) {
        if (productId == null || productId <= 0) {
            return new ProductDetailLookupResult(false, null, "Mã sản phẩm không hợp lệ.");
        }
        Optional<CatalogProductAiSnapshot> opt = catalogAiQueryService.getProductForAi(productId)
                .filter(CatalogProductAiSnapshot::active);
        if (opt.isEmpty()) {
            return new ProductDetailLookupResult(false, null, "Không tìm thấy sản phẩm đang kinh doanh với ID = " + productId);
        }
        CatalogProductAiSnapshot snapshot = opt.get();
        pickBestSellableVariant(snapshot).ifPresent(best -> recordProductCards(toolContext, List.of(toCard(best))));
        return new ProductDetailLookupResult(true, toProductDetailView(snapshot), null);
    }

    @Tool(description = "Tra cứu danh sách đơn hàng của CHÍNH khách hàng đang đăng nhập (có thể lọc theo trạng thái đơn và số lượng giới hạn tối đa 10).")
    public MyOrdersToolResult getMyOrders(
            @ToolParam(required = false, description = "Trạng thái đơn hàng: CREATED, PENDING_PAYMENT, WAITING_CONFIRMATION, CONFIRMED, PACKING, SHIPPING, DELIVERED, DELIVERY_FAILED, CANCELLED, RETURNED") String status,
            @ToolParam(required = false, description = "Số lượng đơn tối đa cần lấy (1-10, mặc định 5)") Integer limit,
            ToolContext toolContext
    ) {
        Long currentUserId = extractUserId(toolContext);
        if (currentUserId == null) {
            return new MyOrdersToolResult(false, List.of(),
                    "Khách hàng chưa đăng nhập. Hãy hướng dẫn khách đăng nhập để kiểm tra đơn hàng cá nhân.");
        }

        List<OrderStatus> statuses = null;
        String cleanStatus = blankToNull(status);
        if (cleanStatus != null) {
            try {
                statuses = List.of(OrderStatus.valueOf(cleanStatus.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ex) {
                return new MyOrdersToolResult(true, List.of(),
                        "Trạng thái '" + cleanStatus + "' không hợp lệ. Các trạng thái hỗ trợ: "
                                + java.util.Arrays.toString(OrderStatus.values()));
            }
        }

        int safeLimit = limit == null ? 5 : Math.max(1, Math.min(10, limit));
        var pageable = PageRequest.of(0, safeLimit, Sort.by(Sort.Direction.DESC, "createdAt"));
        var page = orderService.getOwnOrders(currentUserId, statuses, pageable);

        List<OrderSummaryToolView> summaries = page.getContent().stream()
                .map(o -> new OrderSummaryToolView(
                        o.getId(),
                        o.getOrderCode(),
                        o.getStatus() != null ? o.getStatus().name() : null,
                        statusLabel(o.getStatus()),
                        o.getTotalItems(),
                        o.getTotalAmount(),
                        o.getCreatedAt()
                ))
                .toList();

        String msg = summaries.isEmpty() ? "Bạn chưa có đơn hàng nào phù hợp." : null;
        return new MyOrdersToolResult(true, summaries, msg);
    }

    @Tool(description = "Xem chi tiết một đơn hàng cụ thể của CHÍNH khách hàng đang đăng nhập theo orderId hoặc mã đơn orderCode.")
    public MyOrderDetailToolResult getMyOrderDetail(
            @ToolParam(required = false, description = "ID số của đơn hàng") Long orderId,
            @ToolParam(required = false, description = "Mã đơn hàng, ví dụ: ORD-...") String orderCode,
            ToolContext toolContext
    ) {
        Long currentUserId = extractUserId(toolContext);
        if (currentUserId == null) {
            return new MyOrderDetailToolResult(false, false, null,
                    "Khách hàng chưa đăng nhập. Hãy hướng dẫn khách đăng nhập để xem chi tiết đơn hàng.");
        }

        String cleanCode = blankToNull(orderCode);
        if ((orderId == null || orderId <= 0) && cleanCode == null) {
            return new MyOrderDetailToolResult(true, false, null,
                    "Cần cung cấp orderId hoặc orderCode để tra cứu chi tiết đơn hàng.");
        }

        try {
            OrderResponse order = (orderId != null && orderId > 0)
                    ? orderService.getOwnOrder(currentUserId, orderId)
                    : orderService.getOwnOrderByCode(currentUserId, cleanCode);
            return new MyOrderDetailToolResult(true, true, toOrderDetailView(order), null);
        } catch (ResourceNotFoundException | ValidationException ex) {
            return new MyOrderDetailToolResult(true, false, null,
                    "Không tìm thấy đơn hàng thuộc tài khoản của bạn.");
        }
    }

    @Tool(description = "Xem danh sách mã giảm giá / khuyến mãi đang có hiệu lực. Nếu khách đã đăng nhập sẽ kèm cả mã đổi điểm cá nhân; nếu chưa đăng nhập chỉ trả về mã công khai.")
    public PromotionsToolResult getAvailablePromotions(ToolContext toolContext) {
        Long currentUserId = extractUserId(toolContext);
        List<AvailableCouponResponse> coupons = currentUserId != null
                ? couponService.getAvailableCouponsForUser(currentUserId)
                : couponService.getPublicActiveCoupons();

        List<CouponToolView> views = coupons.stream().limit(30)
                .map(c -> new CouponToolView(
                        c.getCode(),
                        c.getDiscountType() != null ? c.getDiscountType().name() : null,
                        c.getDiscountValue(),
                        c.getMaxDiscount(),
                        c.getMinOrderAmount(),
                        c.getRemainingTotalUses(),
                        c.getRemainingUserUses(),
                        c.getStartsAt(),
                        c.getEndsAt(),
                        c.isPersonal()
                ))
                .toList();

        return new PromotionsToolResult(currentUserId != null, views);
    }

    private Long extractUserId(ToolContext toolContext) {
        if (toolContext == null || toolContext.getContext() == null) {
            return null;
        }
        Object raw = toolContext.getContext().get(USER_ID_CONTEXT_KEY);
        if (raw instanceof Long id && id > 0) {
            return id;
        }
        if (raw instanceof Number num && num.longValue() > 0) {
            return num.longValue();
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private void recordProductCards(ToolContext toolContext, Collection<ProductCard> cards) {
        if (toolContext == null || toolContext.getContext() == null || cards == null || cards.isEmpty()) {
            return;
        }
        Object raw = toolContext.getContext().get(COLLECTED_CARDS_CONTEXT_KEY);
        if (!(raw instanceof Map<?, ?> rawMap)) {
            return;
        }
        Map<Long, ProductCard> target = (Map<Long, ProductCard>) rawMap;
        synchronized (target) {
            for (ProductCard card : cards) {
                if (target.size() >= MAX_CARDS) {
                    break;
                }
                if (card != null && card.variantId() != null) {
                    target.putIfAbsent(card.variantId(), card);
                }
            }
        }
    }

    private Optional<CatalogVariantAiSnapshot> pickBestSellableVariant(CatalogProductAiSnapshot product) {
        if (product == null || !product.active() || product.variants() == null) {
            return Optional.empty();
        }
        return product.variants().stream()
                .filter(v -> v != null
                        && v.variantId() != null
                        && v.active()
                        && v.quantity() > 0
                        && v.price() != null
                        && v.price().signum() > 0)
                .min(Comparator.comparing(CatalogVariantAiSnapshot::price)
                        .thenComparing(CatalogVariantAiSnapshot::variantId));
    }

    private ProductCard toCard(CatalogVariantAiSnapshot v) {
        return new ProductCard(v.productId(), v.variantId(), v.productName(), v.price(), v.imageUrl());
    }

    private ProductDetailToolView toProductDetailView(CatalogProductAiSnapshot p) {
        List<VariantToolView> variants = p.variants() == null ? List.of() : p.variants().stream()
                .filter(v -> v != null && v.active())
                .map(v -> new VariantToolView(
                        v.variantId(), v.sku(), v.ram(), v.storage(), v.color(),
                        v.price(), v.listPrice(), v.discountPrice(), v.quantity(), v.quantity() > 0
                ))
                .toList();
        return new ProductDetailToolView(
                p.productId(), p.name(), p.brandName(), p.categoryName(), descriptionExcerpt(p.description()),
                p.cpu(), p.gpu(), p.display(), p.battery(), p.weight(), p.os(), variants
        );
    }

    private String descriptionExcerpt(String description) {
        return description == null || description.length() <= 2000 ? description : description.substring(0, 2000);
    }

    private OrderDetailToolView toOrderDetailView(OrderResponse order) {
        List<OrderItemToolView> items = order.getItems() == null ? List.of() : order.getItems().stream()
                .map((OrderItemResponse item) -> new OrderItemToolView(
                        item.getProductId(),
                        item.getVariantId(),
                        item.getProductName(),
                        item.getVariantName(),
                        item.getSku(),
                        item.getUnitPrice(),
                        item.getQuantity(),
                        item.getLineTotal()
                ))
                .toList();
        return new OrderDetailToolView(
                order.getId(),
                order.getOrderCode(),
                order.getStatus() != null ? order.getStatus().name() : null,
                statusLabel(order.getStatus()),
                order.getPaymentMethod() != null ? order.getPaymentMethod().name() : null,
                order.getSubtotal(),
                order.getDiscountAmount(),
                order.getShippingFee(),
                order.getTotalAmount(),
                order.getCouponCodeSnapshot(),
                order.getCreatedAt(),
                items
        );
    }

    private String statusLabel(OrderStatus status) {
        if (status == null) {
            return "Không xác định";
        }
        return switch (status) {
            case CREATED -> "Mới khởi tạo";
            case PENDING_PAYMENT -> "Chờ thanh toán online";
            case WAITING_CONFIRMATION -> "Chờ xác nhận";
            case CONFIRMED -> "Đã xác nhận";
            case PACKING -> "Đang đóng gói";
            case SHIPPING -> "Đang giao hàng";
            case DELIVERED -> "Đã giao thành công";
            case DELIVERY_FAILED -> "Giao hàng thất bại";
            case CANCELLED -> "Đã hủy";
            case RETURNED -> "Đã trả hàng / hoàn tiền";
        };
    }

    private boolean isFreeTextSearch(ProductSearchCriteria criteria) {
        return criteria.getKeyword() != null && criteria.getBrandName() == null && criteria.getCategoryName() == null
                && criteria.getRam() == null && criteria.getStorage() == null
                && criteria.getMinPrice() == null && criteria.getMaxPrice() == null && !criteria.isInStockOnly();
    }

    private String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public record BrandToolView(Long id, String name, String description) {}

    public record CategoryToolView(Long id, String name, String description) {}

    public record VariantToolView(Long variantId, String sku, String ram, String storage, String color,
                                  BigDecimal price, BigDecimal listPrice, BigDecimal discountPrice,
                                  int stockQuantity, boolean inStock) {}

    public record ProductDetailToolView(Long productId, String name, String brandName, String categoryName,
                                        String description, String cpu, String gpu, String display,
                                        String battery, String weight, String os, List<VariantToolView> variants) {}

    public record ProductSearchToolResult(String source, long totalMatchedProducts, int pageNumber,
                                          boolean hasMore, List<ProductDetailToolView> products,
                                          String semanticSummary, String message) {}

    public record SemanticSearchToolResult(boolean available, List<ProductCard> products,
                                           String summary, String message) {}

    public record ProductDetailLookupResult(boolean found, ProductDetailToolView product, String message) {}

    public record OrderSummaryToolView(Long orderId, String orderCode, String status, String statusLabel,
                                       Integer totalItems, BigDecimal totalAmount, Instant createdAt) {}

    public record MyOrdersToolResult(boolean authenticated, List<OrderSummaryToolView> orders, String message) {}

    public record OrderItemToolView(Long productId, Long variantId, String productName, String variantName,
                                    String sku, BigDecimal unitPrice, Integer quantity, BigDecimal lineTotal) {}

    public record OrderDetailToolView(Long orderId, String orderCode, String status, String statusLabel,
                                      String paymentMethod, BigDecimal subtotal, BigDecimal discountAmount,
                                      BigDecimal shippingFee, BigDecimal totalAmount, String couponCode,
                                      Instant createdAt, List<OrderItemToolView> items) {}

    public record MyOrderDetailToolResult(boolean authenticated, boolean found, OrderDetailToolView order, String message) {}

    public record CouponToolView(String code, String discountType, BigDecimal discountValue, BigDecimal maxDiscount,
                                 BigDecimal minOrderAmount, Integer remainingTotalUses, Integer remainingUserUses,
                                 Instant startsAt, Instant endsAt, boolean personal) {}

    public record PromotionsToolResult(boolean authenticated, List<CouponToolView> coupons) {}
}
