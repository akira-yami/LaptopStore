package org.akira.laptopstore.procurement.service;

import org.akira.laptopstore.catalog.service.CatalogVariantQueryService;
import org.akira.laptopstore.exception.BusinessException;

import org.akira.laptopstore.inventory.dto.request.PurchaseStockReceipt;
import org.akira.laptopstore.inventory.service.InventoryService;

import org.akira.laptopstore.procurement.dto.request.CreatePurchaseOrderItemRequest;
import org.akira.laptopstore.procurement.dto.request.CreatePurchaseOrderRequest;
import org.akira.laptopstore.procurement.dto.request.ReceivePurchaseOrderRequest;
import org.akira.laptopstore.procurement.dto.response.PurchaseOrderResponse;

import org.akira.laptopstore.procurement.entity.PurchaseOrder;
import org.akira.laptopstore.procurement.entity.PurchaseOrderItem;
import org.akira.laptopstore.procurement.entity.Supplier;

import org.akira.laptopstore.procurement.mapper.PurchaseOrderMapper;

import org.akira.laptopstore.procurement.repository.PurchaseOrderItemRepository;
import org.akira.laptopstore.procurement.repository.PurchaseOrderRepository;
import org.akira.laptopstore.procurement.repository.SupplierRepository;

import org.akira.laptopstore.procurement.service.impl.PurchaseOrderServiceImpl;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class PurchaseOrderServiceImplTest {

    @Mock private PurchaseOrderRepository purchaseOrderRepository;
    @Mock private PurchaseOrderItemRepository purchaseOrderItemRepository;
    @Mock private SupplierRepository supplierRepository;
    @Mock private PurchaseOrderMapper purchaseOrderMapper;
    @Mock private CatalogVariantQueryService catalogVariantQueryService;
    @Mock private InventoryService inventoryService;

    @InjectMocks
    private PurchaseOrderServiceImpl purchaseOrderService;

    @Test
    void createPurchaseOrder_SupplierInactive_ShouldThrowException() {
        CreatePurchaseOrderRequest request = new CreatePurchaseOrderRequest(1L, "Nhập hàng", List.of(
                new CreatePurchaseOrderItemRequest(10L, 50, new BigDecimal("15000000"))
        ));
        Supplier inactiveSupplier = Supplier.builder().id(1L).status("INACTIVE").build();
        when(supplierRepository.findById(1L)).thenReturn(Optional.of(inactiveSupplier));

        BusinessException exception = assertThrows(BusinessException.class, () -> {
            purchaseOrderService.createPurchaseOrder(99L, request);
        });
        assertEquals("SUPPLIER_INACTIVE", exception.getCode());
    }

    @Test
    void cancelPurchaseOrder_NotInDraft_ShouldThrowException() {
        PurchaseOrder receivedOrder = PurchaseOrder.builder().id(1L).status("RECEIVED").build();
        when(purchaseOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(receivedOrder));

        BusinessException exception = assertThrows(BusinessException.class, () -> {
            purchaseOrderService.cancelPurchaseOrder(1L, 99L);
        });
        assertEquals("INVALID_PO_STATE", exception.getCode());
    }

    @Test
    void cancelPurchaseOrder_ClosedPo_ShouldThrowInvalidPoState() {
        PurchaseOrder closedOrder = PurchaseOrder.builder().id(1L).status("CLOSED").build();
        when(purchaseOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(closedOrder));

        BusinessException exception = assertThrows(BusinessException.class, () ->
                purchaseOrderService.cancelPurchaseOrder(1L, 99L));
        assertEquals("INVALID_PO_STATE", exception.getCode());
    }

    @Test
    void closePurchaseOrder_PartiallyReceived_ShouldSetClosed() {
        PurchaseOrder po = PurchaseOrder.builder().id(1L).status("PARTIALLY_RECEIVED").items(List.of()).build();
        PurchaseOrderResponse expectedResponse = PurchaseOrderResponse.builder().id(1L).status("CLOSED").build();
        when(purchaseOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(po));
        when(purchaseOrderRepository.save(po)).thenReturn(po);
        when(purchaseOrderMapper.toResponse(po)).thenReturn(expectedResponse);

        PurchaseOrderResponse actual = purchaseOrderService.closePurchaseOrder(1L, 99L);

        assertEquals("CLOSED", po.getStatus());
        assertEquals("CLOSED", actual.getStatus());
        verify(purchaseOrderRepository).save(po);
    }

    @Test
    void closePurchaseOrder_NotPartiallyReceived_ShouldThrowInvalidPoState() {
        for (String invalidStatus : List.of("DRAFT", "RECEIVED", "CANCELLED", "CLOSED")) {
            PurchaseOrder po = PurchaseOrder.builder().id(1L).status(invalidStatus).build();
            when(purchaseOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(po));

            BusinessException exception = assertThrows(BusinessException.class, () ->
                    purchaseOrderService.closePurchaseOrder(1L, 99L));
            assertEquals("INVALID_PO_STATE", exception.getCode());
        }
        verify(purchaseOrderRepository, never()).save(any());
    }

    @Test
    void receivePurchaseOrder_OverReceive_ShouldThrowException() {
        PurchaseOrderItem item = PurchaseOrderItem.builder().variantId(10L).quantity(50).receivedQuantity(10).build();
        PurchaseOrder po = PurchaseOrder.builder().id(1L).status("DRAFT").items(List.of(item)).build();
        when(purchaseOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(po));

        ReceivePurchaseOrderRequest request = new ReceivePurchaseOrderRequest();
        request.setIdempotencyKey("key-over");
        List<PurchaseStockReceipt> lines = List.of(new PurchaseStockReceipt(10L, 41));
        request.setLines(lines);
        when(inventoryService.receivePurchase(eq(1L), eq(99L), eq("key-over"), anyList())).thenReturn(lines);

        BusinessException exception = assertThrows(BusinessException.class, () -> {
            purchaseOrderService.receivePurchaseOrder(1L, 99L, request);
        });
        assertEquals("OVER_RECEIVE", exception.getCode());
        verify(purchaseOrderRepository, never()).save(any());
    }

    @Test
    void receivePurchaseOrder_AlreadyReceivedOrCancelledOrClosed_ShouldThrowException() {
        for (String state : List.of("CANCELLED", "RECEIVED", "CLOSED")) {
            PurchaseOrder po = PurchaseOrder.builder().id(1L).status(state).build();
            when(purchaseOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(po));

            ReceivePurchaseOrderRequest request = new ReceivePurchaseOrderRequest();
            request.setIdempotencyKey(java.util.UUID.randomUUID().toString());
            request.setLines(List.of(new PurchaseStockReceipt(10L, 5)));

            BusinessException exception = assertThrows(BusinessException.class, () -> {
                purchaseOrderService.receivePurchaseOrder(1L, 99L, request);
            });
            assertEquals("INVALID_PO_STATE", exception.getCode());
        }
        verifyNoInteractions(inventoryService);
    }

    @Test
    void receivePurchaseOrder_BlankIdempotencyKey_ShouldThrowInvalidPayload() {
        PurchaseOrderItem item = PurchaseOrderItem.builder().variantId(10L).quantity(50).receivedQuantity(0).build();
        PurchaseOrder po = PurchaseOrder.builder().id(1L).status("DRAFT").items(List.of(item)).build();
        when(purchaseOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(po));

        ReceivePurchaseOrderRequest request = new ReceivePurchaseOrderRequest();
        request.setIdempotencyKey("   ");
        request.setLines(List.of(new PurchaseStockReceipt(10L, 5)));

        BusinessException exception = assertThrows(BusinessException.class, () ->
                purchaseOrderService.receivePurchaseOrder(1L, 99L, request));
        assertEquals("INVALID_PAYLOAD", exception.getCode());
        verifyNoInteractions(inventoryService);
    }

    @Test
    void receivePurchaseOrder_DuplicateVariantIds_ShouldThrowInvalidPayload() {
        PurchaseOrderItem item = PurchaseOrderItem.builder().variantId(10L).quantity(50).receivedQuantity(0).build();
        PurchaseOrder po = PurchaseOrder.builder().id(1L).status("DRAFT").items(List.of(item)).build();
        when(purchaseOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(po));

        ReceivePurchaseOrderRequest request = new ReceivePurchaseOrderRequest();
        request.setIdempotencyKey("key-dup");
        request.setLines(List.of(new PurchaseStockReceipt(10L, 2), new PurchaseStockReceipt(10L, 3)));

        BusinessException exception = assertThrows(BusinessException.class, () ->
                purchaseOrderService.receivePurchaseOrder(1L, 99L, request));
        assertEquals("INVALID_PAYLOAD", exception.getCode());
        verifyNoInteractions(inventoryService);
    }

    @Test
    void receivePurchaseOrder_NonPositiveQuantity_ShouldThrowInvalidQuantity() {
        PurchaseOrderItem item = PurchaseOrderItem.builder().variantId(10L).quantity(50).receivedQuantity(0).build();
        PurchaseOrder po = PurchaseOrder.builder().id(1L).status("DRAFT").items(List.of(item)).build();
        when(purchaseOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(po));

        ReceivePurchaseOrderRequest request = new ReceivePurchaseOrderRequest();
        request.setIdempotencyKey("key-zero");
        request.setLines(List.of(new PurchaseStockReceipt(10L, 0)));

        BusinessException exception = assertThrows(BusinessException.class, () ->
                purchaseOrderService.receivePurchaseOrder(1L, 99L, request));
        assertEquals("INVALID_QUANTITY", exception.getCode());
        verifyNoInteractions(inventoryService);
    }

    @Test
    void receivePurchaseOrder_InvalidVariant_ShouldThrowInvalidVariant() {
        PurchaseOrderItem item = PurchaseOrderItem.builder().variantId(10L).quantity(50).receivedQuantity(0).build();
        PurchaseOrder po = PurchaseOrder.builder().id(1L).status("DRAFT").items(List.of(item)).build();
        when(purchaseOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(po));

        ReceivePurchaseOrderRequest request = new ReceivePurchaseOrderRequest();
        request.setIdempotencyKey("key-bad-var");
        request.setLines(List.of(new PurchaseStockReceipt(999L, 5)));

        BusinessException exception = assertThrows(BusinessException.class, () ->
                purchaseOrderService.receivePurchaseOrder(1L, 99L, request));
        assertEquals("INVALID_VARIANT", exception.getCode());
        verifyNoInteractions(inventoryService);
    }

    @Test
    void receivePurchaseOrder_IdempotentReplay_ShouldNotMutatePoOrStatus() {
        PurchaseOrderItem item = PurchaseOrderItem.builder().variantId(10L).quantity(10).receivedQuantity(3).build();
        PurchaseOrder po = PurchaseOrder.builder().id(1L).status("PARTIALLY_RECEIVED").items(List.of(item)).build();
        PurchaseOrderResponse expected = PurchaseOrderResponse.builder().id(1L).status("PARTIALLY_RECEIVED").build();

        when(purchaseOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(po));
        when(inventoryService.receivePurchase(eq(1L), eq(99L), eq("replay-key"), anyList())).thenReturn(List.of());
        when(purchaseOrderMapper.toResponse(po)).thenReturn(expected);

        ReceivePurchaseOrderRequest request = new ReceivePurchaseOrderRequest();
        request.setIdempotencyKey("replay-key");
        request.setLines(List.of(new PurchaseStockReceipt(10L, 3)));

        PurchaseOrderResponse actual = purchaseOrderService.receivePurchaseOrder(1L, 99L, request);

        assertEquals("PARTIALLY_RECEIVED", po.getStatus());
        assertEquals(3, item.getReceivedQuantity());
        assertEquals("PARTIALLY_RECEIVED", actual.getStatus());
        verify(purchaseOrderRepository, never()).save(any());
    }

    @Test
    void receivePurchaseOrder_PartialReceive_ShouldChangeStatusToPartiallyReceived() {
        PurchaseOrderItem item = PurchaseOrderItem.builder().variantId(10L).quantity(50).receivedQuantity(0).build();
        PurchaseOrder po = PurchaseOrder.builder().id(1L).status("DRAFT").items(List.of(item)).build();

        when(purchaseOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(po));
        when(purchaseOrderRepository.save(any(PurchaseOrder.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ReceivePurchaseOrderRequest request = new ReceivePurchaseOrderRequest();
        request.setIdempotencyKey("partial-key");
        List<PurchaseStockReceipt> lines = List.of(new PurchaseStockReceipt(10L, 20));
        request.setLines(lines);
        when(inventoryService.receivePurchase(eq(1L), eq(99L), eq("partial-key"), anyList())).thenReturn(lines);

        purchaseOrderService.receivePurchaseOrder(1L, 99L, request);

        assertEquals("PARTIALLY_RECEIVED", po.getStatus());
        assertEquals(20, item.getReceivedQuantity());
        verify(inventoryService, times(1)).receivePurchase(eq(1L), eq(99L), eq("partial-key"), anyList());
    }

    @Test
    void receivePurchaseOrder_FullReceive_ShouldChangeStatusToReceived() {
        PurchaseOrderItem item = PurchaseOrderItem.builder().variantId(10L).quantity(50).receivedQuantity(40).build();
        PurchaseOrder po = PurchaseOrder.builder().id(1L).status("PARTIALLY_RECEIVED").items(List.of(item)).build();

        when(purchaseOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(po));
        when(purchaseOrderRepository.save(any(PurchaseOrder.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ReceivePurchaseOrderRequest request = new ReceivePurchaseOrderRequest();
        request.setIdempotencyKey("full-key");
        List<PurchaseStockReceipt> lines = List.of(new PurchaseStockReceipt(10L, 10));
        request.setLines(lines);
        when(inventoryService.receivePurchase(eq(1L), eq(99L), eq("full-key"), anyList())).thenReturn(lines);

        purchaseOrderService.receivePurchaseOrder(1L, 99L, request);

        assertEquals("RECEIVED", po.getStatus());
        assertEquals(50, item.getReceivedQuantity());
        assertNotNull(po.getReceivedAt());
        verify(inventoryService, times(1)).receivePurchase(eq(1L), eq(99L), eq("full-key"), anyList());
    }
}