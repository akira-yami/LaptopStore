package org.akira.laptopstore.procurement.service.impl;

import org.akira.laptopstore.catalog.dto.response.VariantStockSnapshot;
import org.akira.laptopstore.catalog.service.CatalogVariantQueryService;

import org.akira.laptopstore.exception.BusinessException;
import org.akira.laptopstore.exception.ResourceNotFoundException;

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

import org.akira.laptopstore.procurement.service.PurchaseOrderService;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PurchaseOrderServiceImpl implements PurchaseOrderService{
private final PurchaseOrderRepository purchaseOrderRepository;
    private final PurchaseOrderItemRepository purchaseOrderItemRepository;
    private final SupplierRepository supplierRepository;
    private final PurchaseOrderMapper purchaseOrderMapper;

    // Gọi chéo qua Catalog để kiểm tra mã hàng (variantId) có tồn tại không
    private final CatalogVariantQueryService catalogVariantQueryService;

    // Gọi chéo qua Inventory để cộng tồn kho khi nhận hàng (Phần này sẽ làm ở Mục 3)
    private final InventoryService inventoryService;

    @Override
    @Transactional
    public PurchaseOrderResponse createPurchaseOrder(Long actorId, CreatePurchaseOrderRequest request) {
        // 1. Kiểm tra nhà cung cấp có tồn tại và đang hoạt động không
        Supplier supplier = supplierRepository.findById(request.getSupplierId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy nhà cung cấp với ID: " + request.getSupplierId()));

        if (!"ACTIVE".equalsIgnoreCase(supplier.getStatus())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "SUPPLIER_INACTIVE", 
                    "Nhà cung cấp đang bị khóa hoặc ngưng hoạt động. Không thể lập phiếu nhập!");
        }

        // 2. Gom nhóm các mặt hàng trùng lặp (nếu nhân viên lỡ tay gõ 2 dòng cùng 1 sản phẩm)
        Map<Long, CreatePurchaseOrderItemRequest> itemMap = request.getItems().stream()
                .collect(Collectors.toMap(
                        CreatePurchaseOrderItemRequest::getVariantId,
                        item -> item,
                        (existing, replacement) -> {
                            existing.setQuantity(existing.getQuantity() + replacement.getQuantity());
                            return existing;
                        }
                ));

        // 3. Gọi chéo sang Catalog để kiểm tra biến thể có thực sự tồn tại không
        List<Long> variantIds = new ArrayList<>(itemMap.keySet());
        List<VariantStockSnapshot> variants = catalogVariantQueryService.getVariantStocks(variantIds);
        if (variants.size() != variantIds.size()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_VARIANT", 
                    "Một hoặc nhiều biến thể sản phẩm không tồn tại trong hệ thống Catalog!");
        }

        // 4. Tạo phiếu nhập nháp (DRAFT)
        PurchaseOrder purchaseOrder = PurchaseOrder.builder()
                .supplier(supplier)
                .createdByUserId(actorId)
                .status("DRAFT")
                .note(request.getNote())
                .build();

        PurchaseOrder savedOrder = purchaseOrderRepository.save(purchaseOrder);

        // 5. Lưu chi tiết các dòng của phiếu nhập
        List<PurchaseOrderItem> orderItems = itemMap.values().stream().map(req -> PurchaseOrderItem.builder()
                .purchaseOrder(savedOrder)
                .variantId(req.getVariantId())
                .quantity(req.getQuantity())
                .receivedQuantity(0) // Mới tạo nháp, chưa có hàng nào được nhận
                .unitCost(req.getUnitCost())
                .build()).toList();

        purchaseOrderItemRepository.saveAll(orderItems);
        savedOrder.setItems(orderItems);

        return purchaseOrderMapper.toResponse(savedOrder);
    }

    @Override
    @Transactional
    public PurchaseOrderResponse cancelPurchaseOrder(Long id, Long actorId) {
        // 1. Khóa phiếu nhập bằng PESSIMISTIC_WRITE để tránh nhân viên khác đang bấm nhận hàng
        PurchaseOrder purchaseOrder = purchaseOrderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy phiếu nhập với ID: " + id));

        // 2. Chốt chặn: Chỉ được hủy khi phiếu đang ở trạng thái DRAFT
        if (!"DRAFT".equalsIgnoreCase(purchaseOrder.getStatus())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PO_STATE", 
                    "Không thể hủy phiếu nhập đã nhận hàng hoặc đã bị hủy trước đó!");
        }

        // 3. Cập nhật trạng thái
        purchaseOrder.setStatus("CANCELLED");
        PurchaseOrder savedOrder = purchaseOrderRepository.save(purchaseOrder);

        return purchaseOrderMapper.toResponse(savedOrder);
    }

    @Override
    @Transactional(readOnly = true)
    public PurchaseOrderResponse getPurchaseOrderById(Long id) {
        PurchaseOrder purchaseOrder = purchaseOrderRepository.findDetailById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy phiếu nhập với ID: " + id));
        return purchaseOrderMapper.toResponse(purchaseOrder);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PurchaseOrderResponse> getAllPurchaseOrders() {
        return purchaseOrderRepository.findAllByOrderByCreatedAtDescIdDesc().stream()
                .map(purchaseOrderMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public PurchaseOrderResponse receivePurchaseOrder(Long id, Long actorId, ReceivePurchaseOrderRequest request) {
        // 1. Khóa phiếu nhập bằng PESSIMISTIC_WRITE
        PurchaseOrder purchaseOrder = purchaseOrderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy phiếu nhập với ID: " + id));

        // 2. Kiểm tra trạng thái hợp lệ (chặn RECEIVED, CANCELLED, CLOSED)
        String status = purchaseOrder.getStatus();
        if ("RECEIVED".equalsIgnoreCase(status)
                || "CANCELLED".equalsIgnoreCase(status)
                || "CLOSED".equalsIgnoreCase(status)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PO_STATE",
                    "Phiếu nhập đã hoàn tất, đã đóng hoặc đã hủy, không thể nhận thêm hàng.");
        }

        // 3. Kiểm tra payload (lines, idempotencyKey, variantIds hợp lệ, số lượng > 0, không trùng variantId)
        if (request == null || request.getLines() == null || request.getLines().isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PAYLOAD",
                    "Danh sách nhận hàng không được để trống!");
        }
        if (request.getIdempotencyKey() == null || request.getIdempotencyKey().trim().isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PAYLOAD",
                    "Idempotency Key không được để trống!");
        }

        Map<Long, PurchaseOrderItem> itemsByVariantId = purchaseOrder.getItems().stream()
                .collect(Collectors.toMap(PurchaseOrderItem::getVariantId, item -> item));

        Set<Long> seenVariantIds = new HashSet<>();
        List<PurchaseStockReceipt> stockReceipts = new ArrayList<>(request.getLines().size());
        for (PurchaseStockReceipt line : request.getLines()) {
            if (line == null || line.getVariantId() == null) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PAYLOAD",
                        "Thông tin dòng nhận hàng không hợp lệ!");
            }
            if (line.getQuantity() == null || line.getQuantity() <= 0) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_QUANTITY",
                        "Số lượng nhận phải lớn hơn 0");
            }
            if (!seenVariantIds.add(line.getVariantId())) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PAYLOAD",
                        "Không được trùng lặp mã hàng trong cùng một lần nhận: " + line.getVariantId());
            }
            if (!itemsByVariantId.containsKey(line.getVariantId())) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_VARIANT",
                        "Mã hàng " + line.getVariantId() + " không thuộc phiếu nhập này.");
            }
            stockReceipts.add(new PurchaseStockReceipt(line.getVariantId(), line.getQuantity()));
        }

        // 4. Gọi InventoryService TRƯỚC để áp dụng tồn kho theo idempotencyKey
        List<PurchaseStockReceipt> appliedLines = inventoryService.receivePurchase(
                purchaseOrder.getId(), actorId, request.getIdempotencyKey(), stockReceipts);

        // 5. Idempotent replay: không thay đổi PO items hay status
        if (appliedLines == null || appliedLines.isEmpty()) {
            return purchaseOrderMapper.toResponse(purchaseOrder);
        }

        // 6. Kiểm tra over-receive và cộng dồn receivedQuantity chỉ cho các dòng thực sự được áp dụng
        for (PurchaseStockReceipt applied : appliedLines) {
            PurchaseOrderItem item = itemsByVariantId.get(applied.getVariantId());
            if (item == null) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_VARIANT",
                        "Mã hàng " + applied.getVariantId() + " không thuộc phiếu nhập này.");
            }
            int currentReceived = item.getReceivedQuantity() == null ? 0 : item.getReceivedQuantity();
            int remaining = item.getQuantity() - currentReceived;
            if (applied.getQuantity() > remaining) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "OVER_RECEIVE",
                        "Số lượng nhận (" + applied.getQuantity() + ") vượt quá số lượng đặt hàng còn lại (" + remaining + ") cho mã hàng: " + item.getVariantId());
            }
            item.setReceivedQuantity(currentReceived + applied.getQuantity());
        }

        // 7. Tính lại trạng thái phiếu nhập, lưu và trả về
        boolean allFullyReceived = purchaseOrder.getItems().stream()
                .allMatch(item -> item.getReceivedQuantity() >= item.getQuantity());
        if (allFullyReceived) {
            purchaseOrder.setStatus("RECEIVED");
            purchaseOrder.setReceivedAt(java.time.LocalDateTime.now());
        } else {
            purchaseOrder.setStatus("PARTIALLY_RECEIVED");
        }

        PurchaseOrder savedOrder = purchaseOrderRepository.save(purchaseOrder);
        return purchaseOrderMapper.toResponse(savedOrder);
    }

    @Override
    @Transactional
    public PurchaseOrderResponse closePurchaseOrder(Long id, Long actorId) {
        PurchaseOrder purchaseOrder = purchaseOrderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy phiếu nhập với ID: " + id));

        if (!"PARTIALLY_RECEIVED".equalsIgnoreCase(purchaseOrder.getStatus())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PO_STATE",
                    "Chỉ có thể đóng phiếu nhập đang ở trạng thái PARTIALLY_RECEIVED!");
        }

        purchaseOrder.setStatus("CLOSED");
        PurchaseOrder savedOrder = purchaseOrderRepository.save(purchaseOrder);
        return purchaseOrderMapper.toResponse(savedOrder);
    }
}
