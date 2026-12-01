package org.akira.laptopstore.integration;

import org.akira.laptopstore.catalog.entity.Brand;
import org.akira.laptopstore.catalog.entity.Category;
import org.akira.laptopstore.catalog.entity.Product;
import org.akira.laptopstore.catalog.entity.ProductVariant;

import org.akira.laptopstore.catalog.repository.BrandRepository;
import org.akira.laptopstore.catalog.repository.CategoryRepository;
import org.akira.laptopstore.catalog.repository.ProductRepository;
import org.akira.laptopstore.catalog.repository.ProductVariantRepository;

import org.akira.laptopstore.exception.BusinessException;
import org.akira.laptopstore.inventory.entity.StockMovement;
import org.akira.laptopstore.inventory.dto.request.PurchaseStockReceipt;
import org.akira.laptopstore.inventory.repository.StockMovementRepository;

import org.akira.laptopstore.procurement.dto.request.CreatePurchaseOrderItemRequest;
import org.akira.laptopstore.procurement.dto.request.CreatePurchaseOrderRequest;
import org.akira.laptopstore.procurement.dto.request.ReceivePurchaseOrderRequest;
import org.akira.laptopstore.procurement.dto.response.PurchaseOrderResponse;

import org.akira.laptopstore.procurement.entity.Supplier;
import org.akira.laptopstore.procurement.repository.SupplierRepository;
import org.akira.laptopstore.procurement.service.PurchaseOrderService;


import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@EnabledIfSystemProperty(named = "cart.test.jdbc-url", matches = ".+")
@SpringBootTest(properties = "app.ai.enabled=false")
@ActiveProfiles("test") // Chạy với profile test khi có cấu hình DB tích hợp (cart.test.jdbc-url)
@Transactional // Đảm bảo test xong tự động rollback data, không làm rác DB
public class ProcurementIntegrationTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", () -> System.getProperty("cart.test.jdbc-url"));
        properties.add("spring.datasource.username", () -> System.getProperty("cart.test.username", "postgres"));
        properties.add("spring.datasource.password", () -> System.getProperty("cart.test.password", "postgres"));
    }

    @Autowired
    private PurchaseOrderService purchaseOrderService;
    @Autowired
    private SupplierRepository supplierRepository;
    @Autowired
    private ProductVariantRepository productVariantRepository;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private CategoryRepository categoryRepository;
    @Autowired
    private BrandRepository brandRepository;
    @Autowired
    private StockMovementRepository stockMovementRepository;

    private Supplier testSupplier;
    private ProductVariant testVariant;

    @BeforeEach
    void setUp() {
        // 1. Chuẩn bị dữ liệu mồi
        testSupplier = supplierRepository.save(Supplier.builder()
                .name("Nhà cung cấp Test").status("ACTIVE").build());

        Category cat = categoryRepository.save(Category.builder().name("Test Cat").active(true).build());
        Brand brand = brandRepository.save(Brand.builder().name("Test Brand").active(true).build());
        Product product = productRepository.save(Product.builder()
                .name("Laptop Test").category(cat).brand(brand).status("ACTIVE").build());

        testVariant = productVariantRepository.save(ProductVariant.builder()
                .product(product).sku("TEST-SKU").quantity(0) // Tồn kho ban đầu = 0
                .price(BigDecimal.valueOf(1000)).status("ACTIVE").build());
    }

    @Test
    void receivePurchaseOrder_ShouldUpdateInventoryAndCatalog() {
        Long adminId = 1L;

        // BƯỚC 1: TẠO PHIẾU NHẬP NHÁP (Nhập 10 cái Laptop)
        CreatePurchaseOrderItemRequest itemReq = new CreatePurchaseOrderItemRequest();
        itemReq.setVariantId(testVariant.getId());
        itemReq.setQuantity(10);
        itemReq.setUnitCost(BigDecimal.valueOf(800));

        CreatePurchaseOrderRequest createReq = new CreatePurchaseOrderRequest();
        createReq.setSupplierId(testSupplier.getId());
        createReq.setItems(List.of(itemReq));

        PurchaseOrderResponse createdPo = purchaseOrderService.createPurchaseOrder(adminId, createReq);
        assertEquals("DRAFT", createdPo.getStatus(), "Phiếu nhập mới phải ở trạng thái DRAFT");

        // BƯỚC 2: NHẬN HÀNG TOÀN BỘ
        ReceivePurchaseOrderRequest receiveReq = new ReceivePurchaseOrderRequest();
        receiveReq.setIdempotencyKey(java.util.UUID.randomUUID().toString()); // <--- THÊM DÒNG NÀY
        receiveReq.setLines(List.of(new PurchaseStockReceipt(testVariant.getId(), 10)));

        PurchaseOrderResponse receivedPo = purchaseOrderService.receivePurchaseOrder(createdPo.getId(), adminId, receiveReq);

        // BƯỚC 3: KIỂM CHỨNG LIÊN MODULE
        assertEquals("RECEIVED", receivedPo.getStatus(), "Phiếu nhập phải chuyển sang RECEIVED");

        // 3.1: Kiểm tra Catalog (Tồn kho vật lý phải tăng lên 10)
        ProductVariant updatedVariant = productVariantRepository.findById(testVariant.getId()).orElseThrow();
        assertEquals(10, updatedVariant.getQuantity(), "Tồn kho trong Catalog phải được cộng thêm 10");

        // 3.2: Kiểm tra Inventory (Phải sinh ra dòng StockMovement với reference là ID của phiếu nhập)
        List<org.akira.laptopstore.inventory.entity.StockMovement> movements = stockMovementRepository.findByVariantIdOrderByCreatedAtDesc(testVariant.getId());

        // Lấy dòng biến động kho MỚI NHẤT của variant này
        StockMovement latestMovement = movements.get(0);

        assertEquals("PURCHASE_RECEIPT", latestMovement.getType(), "Loại biến động kho phải là Nhập hàng");
        assertEquals(10, latestMovement.getDelta(), "Số lượng biến động phải là 10");
        assertEquals(createdPo.getId().toString(), latestMovement.getReferenceId(), "ID tham chiếu phải khớp với ID phiếu nhập");
    }

    @Test
    void partialReceive_IdempotentReplay_ThenClosePo_ShouldPreventDoubleIncrementAndBlockFurtherReceive() {
        Long adminId = 1L;

        CreatePurchaseOrderItemRequest itemReq = new CreatePurchaseOrderItemRequest();
        itemReq.setVariantId(testVariant.getId());
        itemReq.setQuantity(10);
        itemReq.setUnitCost(BigDecimal.valueOf(800));

        CreatePurchaseOrderRequest createReq = new CreatePurchaseOrderRequest();
        createReq.setSupplierId(testSupplier.getId());
        createReq.setItems(List.of(itemReq));

        PurchaseOrderResponse createdPo = purchaseOrderService.createPurchaseOrder(adminId, createReq);

        String idempotencyKey = "partial-replay-key-1";
        ReceivePurchaseOrderRequest receiveReq = new ReceivePurchaseOrderRequest();
        receiveReq.setIdempotencyKey(idempotencyKey);
        receiveReq.setLines(List.of(new PurchaseStockReceipt(testVariant.getId(), 3)));

        PurchaseOrderResponse firstReceive = purchaseOrderService.receivePurchaseOrder(createdPo.getId(), adminId, receiveReq);
        assertEquals("PARTIALLY_RECEIVED", firstReceive.getStatus());
        assertEquals(3, firstReceive.getItems().get(0).getReceivedQuantity());

        // Duplicate replay with identical idempotencyKey
        PurchaseOrderResponse replayReceive = purchaseOrderService.receivePurchaseOrder(createdPo.getId(), adminId, receiveReq);
        assertEquals("PARTIALLY_RECEIVED", replayReceive.getStatus());
        assertEquals(3, replayReceive.getItems().get(0).getReceivedQuantity(), "Idempotent replay must not double-increment receivedQuantity");

        ProductVariant updatedVariant = productVariantRepository.findById(testVariant.getId()).orElseThrow();
        assertEquals(3, updatedVariant.getQuantity(), "Idempotent replay must not double-increment catalog quantity");

        List<StockMovement> poMovements = stockMovementRepository.findByVariantIdOrderByCreatedAtDesc(testVariant.getId()).stream()
                .filter(m -> createdPo.getId().toString().equals(m.getReferenceId()))
                .toList();
        assertEquals(1, poMovements.size(), "Idempotent replay must produce only 1 StockMovement");

        // Close partially received PO
        PurchaseOrderResponse closedPo = purchaseOrderService.closePurchaseOrder(createdPo.getId(), adminId);
        assertEquals("CLOSED", closedPo.getStatus());

        // Receiving on CLOSED PO must fail with INVALID_PO_STATE
        ReceivePurchaseOrderRequest nextReq = new ReceivePurchaseOrderRequest();
        nextReq.setIdempotencyKey("partial-key-after-close");
        nextReq.setLines(List.of(new PurchaseStockReceipt(testVariant.getId(), 1)));

        BusinessException receiveAfterCloseEx = assertThrows(BusinessException.class, () ->
                purchaseOrderService.receivePurchaseOrder(createdPo.getId(), adminId, nextReq));
        assertEquals("INVALID_PO_STATE", receiveAfterCloseEx.getCode());

        // Cancelling CLOSED PO must also fail with INVALID_PO_STATE
        BusinessException cancelAfterCloseEx = assertThrows(BusinessException.class, () ->
                purchaseOrderService.cancelPurchaseOrder(createdPo.getId(), adminId));
        assertEquals("INVALID_PO_STATE", cancelAfterCloseEx.getCode());
    }
}