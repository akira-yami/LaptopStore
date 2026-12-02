package org.akira.laptopstore.inventory.service;

import org.akira.laptopstore.catalog.dto.response.StockChangeResult;

import org.akira.laptopstore.catalog.service.CatalogCheckoutService;
import org.akira.laptopstore.catalog.service.CatalogVariantQueryService;


import org.akira.laptopstore.exception.ValidationException;
import org.akira.laptopstore.inventory.dto.request.OrderStockDeduction;
import org.akira.laptopstore.inventory.dto.request.PurchaseStockReceipt;
import org.akira.laptopstore.inventory.entity.StockMovement;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Optional;
import org.akira.laptopstore.inventory.repository.StockMovementRepository;
import org.akira.laptopstore.inventory.service.impl.InventoryServiceImpl;


import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class InventoryServiceImplTest {
@Mock
    private StockMovementRepository stockMovementRepository;

    @Mock
    private CatalogCheckoutService catalogCheckoutService;

    @Mock
    private CatalogVariantQueryService catalogVariantQueryService;

    @InjectMocks
    private InventoryServiceImpl inventoryService;

    @Test
    void adjustStock_ValidRequest_ShouldSaveMovement() {
        // Arrange (Chuẩn bị dữ liệu)
        Long variantId = 1L;
        int delta = 10;
        String reason = "Nhập bù hàng thất lạc";
        Long actorId = 99L;
        String idempotencyKey = "adj-key-1";

        StockChangeResult mockResult = new StockChangeResult(variantId, 50, 60);
        when(stockMovementRepository.findByOperationKey("adj-1-adj-key-1")).thenReturn(Optional.empty());
        when(catalogCheckoutService.adjustStock(variantId, delta)).thenReturn(mockResult);
        when(stockMovementRepository.save(any(StockMovement.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // Act (Thực thi)
        inventoryService.adjustStock(variantId, delta, reason, actorId, idempotencyKey);

        // Assert (Kiểm chứng)
        verify(catalogCheckoutService, times(1)).adjustStock(variantId, delta);
        ArgumentCaptor<StockMovement> captor = ArgumentCaptor.forClass(StockMovement.class);
        verify(stockMovementRepository, times(1)).save(captor.capture());
        assertEquals("adj-1-adj-key-1", captor.getValue().getOperationKey());
    }

    @Test
    void adjustStock_DuplicateIdempotencyKey_ShouldBeIdempotent() {
        Long variantId = 1L;
        int delta = 10;
        String reason = "Nhập bù hàng thất lạc";
        Long actorId = 99L;
        String idempotencyKey = "  adj-key-dup  ";
        String expectedOpKey = "adj-1-adj-key-dup";

        when(stockMovementRepository.findByOperationKey(expectedOpKey))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(StockMovement.builder().operationKey(expectedOpKey).build()));
        when(catalogCheckoutService.adjustStock(variantId, delta)).thenReturn(new StockChangeResult(variantId, 50, 60));
        when(stockMovementRepository.save(any(StockMovement.class))).thenAnswer(invocation -> invocation.getArgument(0));

        inventoryService.adjustStock(variantId, delta, reason, actorId, idempotencyKey);
        inventoryService.adjustStock(variantId, delta, reason, actorId, idempotencyKey);

        verify(catalogCheckoutService, times(1)).adjustStock(variantId, delta);
        verify(stockMovementRepository, times(1)).save(any(StockMovement.class));
    }

    @Test
    void adjustStock_BlankIdempotencyKey_ShouldThrowException() {
        assertThrows(ValidationException.class, () ->
                inventoryService.adjustStock(1L, 5, "Lý do hợp lệ", 99L, "   "));
        verifyNoInteractions(catalogCheckoutService);
    }

    @Test
    void adjustStock_DeltaZero_ShouldThrowException() {
        // Act & Assert
        ValidationException exception = assertThrows(ValidationException.class, () -> {
            inventoryService.adjustStock(1L, 0, "Lý do hợp lệ", 99L, "adj-key-2");
        });
        assertEquals("Delta điều chỉnh kho phải khác 0", exception.getMessage());
    }

    @Test
    void adjustStock_EmptyReason_ShouldThrowException() {
        // Act & Assert
        ValidationException exception = assertThrows(ValidationException.class, () -> {
            inventoryService.adjustStock(1L, 5, "   ", 99L, "adj-key-3");
        });
        assertEquals("Bắt buộc phải nhập lý do khi điều chỉnh kho thủ công", exception.getMessage());
    }

    @Test
    void receivePurchase_ShouldReturnOnlyAppliedLinesAndSkipAlreadyProcessed() {
        Long poId = 15L;
        Long actorId = 99L;
        String idempotencyKey = "  po-key-1  ";
        PurchaseStockReceipt line1 = new PurchaseStockReceipt(10L, 3);
        PurchaseStockReceipt line2 = new PurchaseStockReceipt(20L, 5);

        when(stockMovementRepository.findByOperationKey("receipt-15-po-key-1-variant-10"))
                .thenReturn(Optional.empty());
        when(stockMovementRepository.findByOperationKey("receipt-15-po-key-1-variant-20"))
                .thenReturn(Optional.of(StockMovement.builder().operationKey("receipt-15-po-key-1-variant-20").build()));
        when(catalogCheckoutService.adjustStock(10L, 3)).thenReturn(new StockChangeResult(10L, 0, 3));
        when(stockMovementRepository.save(any(StockMovement.class))).thenAnswer(invocation -> invocation.getArgument(0));

        List<PurchaseStockReceipt> applied = inventoryService.receivePurchase(poId, actorId, idempotencyKey, List.of(line1, line2));

        assertEquals(1, applied.size());
        assertEquals(10L, applied.get(0).getVariantId());
        assertEquals(3, applied.get(0).getQuantity());
        verify(catalogCheckoutService, times(1)).adjustStock(10L, 3);
        verify(catalogCheckoutService, never()).adjustStock(eq(20L), anyInt());
        ArgumentCaptor<StockMovement> captor = ArgumentCaptor.forClass(StockMovement.class);
        verify(stockMovementRepository, times(1)).save(captor.capture());
        assertEquals("receipt-15-po-key-1-variant-10", captor.getValue().getOperationKey());
    }

    @Test
    void receivePurchase_BlankIdempotencyKey_ShouldThrowException() {
        assertThrows(ValidationException.class, () ->
                inventoryService.receivePurchase(1L, 99L, "  ", List.of(new PurchaseStockReceipt(10L, 2))));
        verifyNoInteractions(catalogCheckoutService);
    }

    @Test
    void restoreForReturnedOrder_ShouldRecordReturnMovementIdempotently() {
        Long orderId = 88L;
        Long actorId = 99L;
        List<OrderStockDeduction> lines = List.of(new OrderStockDeduction(7L, 2));
        String opKey = "return-88-variant-7";

        when(stockMovementRepository.findByOperationKey(opKey))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(StockMovement.builder().operationKey(opKey).build()));
        when(catalogCheckoutService.adjustStock(7L, 2)).thenReturn(new StockChangeResult(7L, 5, 7));

        inventoryService.restoreForReturnedOrder(orderId, actorId, lines);
        // Gọi lặp lần 2 không được cộng kho thêm
        inventoryService.restoreForReturnedOrder(orderId, actorId, lines);

        verify(catalogCheckoutService, times(1)).adjustStock(7L, 2);
        ArgumentCaptor<StockMovement> captor = ArgumentCaptor.forClass(StockMovement.class);
        verify(stockMovementRepository, times(1)).save(captor.capture());
        assertEquals("RETURN", captor.getValue().getType());
        assertEquals(opKey, captor.getValue().getOperationKey());
        assertEquals(2, captor.getValue().getDelta());
    }

    @Test
    void getAllMovements_enrichesCreatedByNameAndSupportsTypeFilter() {
        var userService = mock(org.akira.laptopstore.user.service.UserService.class);
        var serviceWithUsers = new InventoryServiceImpl(
                stockMovementRepository,
                catalogCheckoutService,
                catalogVariantQueryService,
                userService
        );

        var pageable = org.springframework.data.domain.PageRequest.of(0, 20);
        StockMovement m1 = StockMovement.builder()
                .id(1L).variantId(10L).type("IN").delta(5)
                .quantityBefore(0).quantityAfter(5)
                .referenceType("MANUAL_ADJUSTMENT").referenceId("N/A")
                .operationKey("adj-1").note("Kiểm kê").createdByUserId(99L)
                .build();
        StockMovement m2 = StockMovement.builder()
                .id(2L).variantId(10L).type("IN").delta(10)
                .quantityBefore(5).quantityAfter(15)
                .referenceType("DEMO_SEED").referenceId("SKU-1")
                .operationKey("seed-1").note("Khởi tạo").createdByUserId(null)
                .build();

        when(stockMovementRepository.findByTypeOrderByCreatedAtDesc("IN", pageable))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(m1, m2), pageable, 2));
        when(catalogVariantQueryService.getVariantStocks(java.util.Set.of(10L)))
                .thenReturn(List.of(org.akira.laptopstore.catalog.dto.response.VariantStockSnapshot.builder()
                        .variantId(10L).sku("SKU-1").productName("ThinkPad X1").variantName("16GB - 512GB").build()));
        when(userService.getPublicProfiles(java.util.Set.of(99L)))
                .thenReturn(java.util.Map.of(99L, new org.akira.laptopstore.user.dto.PublicUserProfile(99L, "Admin Kiệt", null)));

        var page = serviceWithUsers.getAllMovements("in", pageable);

        assertEquals(2, page.getContent().size());
        assertEquals("Admin Kiệt", page.getContent().get(0).getCreatedByName());
        assertEquals("Hệ thống", page.getContent().get(1).getCreatedByName());
        verify(userService).getPublicProfiles(java.util.Set.of(99L));
    }
}