package org.akira.laptopstore.inventory.service;

import org.akira.laptopstore.inventory.dto.request.OrderStockDeduction;
import org.akira.laptopstore.inventory.dto.request.PurchaseStockReceipt;
import org.akira.laptopstore.inventory.dto.response.StockMovementResponse;

import org.akira.laptopstore.inventory.entity.StockMovement;


import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;


import java.util.List;

public interface InventoryService {
    List<StockMovementResponse> getHistoryByVariantId(Long variantId);

    // Bổ sung hàm phân trang cho 1 biến thể
    Page<StockMovementResponse> getHistoryByVariantId(Long variantId, Pageable pageable);

    // Bổ sung hàm xem toàn bộ lịch sử biến động kho toàn hệ thống (có phân trang)
    Page<StockMovementResponse> getAllMovements(Pageable pageable);

    // Lọc lịch sử biến động kho toàn hệ thống theo loại biến động (tùy chọn)
    default Page<StockMovementResponse> getAllMovements(String type, Pageable pageable) {
        return getAllMovements(pageable);
    }

    StockMovement recordMovement(StockMovement movement);

    void deductForOrder(Long orderId, Long actorId, List<OrderStockDeduction> lines);

    // BỔ SUNG HÀM HOÀN KHO CHO ĐƠN HÀNG BỊ HỦY
    void restoreForOrder(Long orderId, Long actorId, List<OrderStockDeduction> lines);

    // Hoàn kho riêng cho đơn hàng trả lại sau khi đã giao (ghi nhận loại RETURN, tách biệt với CANCEL_RESTORE)
    void restoreForReturnedOrder(Long orderId, Long actorId, List<OrderStockDeduction> lines);

    void adjustStock(Long variantId, Integer delta, String reason, Long actorId, String idempotencyKey);

    // Hợp đồng cho module procurement gọi sang khi xác nhận nhận hàng
    // Thêm tham số String idempotencyKey và trả về các dòng thực sự được áp dụng
    List<PurchaseStockReceipt> receivePurchase(Long purchaseOrderId, Long actorId, String idempotencyKey, List<PurchaseStockReceipt> lines);
}
