package org.akira.laptopstore.inventory.service.impl;

import org.akira.laptopstore.inventory.entity.StockMovement;
import org.akira.laptopstore.inventory.repository.StockMovementRepository;
import org.akira.laptopstore.inventory.service.InventoryService;

import org.akira.laptopstore.inventory.dto.request.OrderStockDeduction;
import org.akira.laptopstore.inventory.dto.request.PurchaseStockReceipt;
import org.akira.laptopstore.inventory.dto.response.StockMovementResponse;

import org.akira.laptopstore.catalog.dto.response.StockChangeResult;
import org.akira.laptopstore.catalog.dto.response.VariantStockSnapshot;

import org.akira.laptopstore.catalog.service.CatalogCheckoutService;
import org.akira.laptopstore.catalog.service.CatalogVariantQueryService;

import org.akira.laptopstore.exception.ValidationException;
import org.akira.laptopstore.user.dto.PublicUserProfile;
import org.akira.laptopstore.user.service.UserService;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import org.springframework.stereotype.Service;

import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class InventoryServiceImpl implements InventoryService {

    private final StockMovementRepository stockMovementRepository;
    private final CatalogCheckoutService catalogCheckoutService;

    // Inject thêm Query Service của Catalog để lấy tên sản phẩm & SKU
    private final CatalogVariantQueryService catalogVariantQueryService;
    private final UserService userService;

    public InventoryServiceImpl(
            StockMovementRepository stockMovementRepository,
            CatalogCheckoutService catalogCheckoutService,
            CatalogVariantQueryService catalogVariantQueryService) {
        this(stockMovementRepository, catalogCheckoutService, catalogVariantQueryService, null);
    }

    @Autowired
    public InventoryServiceImpl(
            StockMovementRepository stockMovementRepository,
            CatalogCheckoutService catalogCheckoutService,
            CatalogVariantQueryService catalogVariantQueryService,
            UserService userService) {
        this.stockMovementRepository = stockMovementRepository;
        this.catalogCheckoutService = catalogCheckoutService;
        this.catalogVariantQueryService = catalogVariantQueryService;
        this.userService = userService;
    }

    @Override
    @Transactional(readOnly = true)
    public List<StockMovementResponse> getHistoryByVariantId(Long variantId) {
        List<StockMovement> movements = stockMovementRepository.findByVariantIdOrderByCreatedAtDesc(variantId);
        return mapMovementsToResponses(movements);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<StockMovementResponse> getHistoryByVariantId(Long variantId, Pageable pageable) {
        Page<StockMovement> movements = stockMovementRepository.findByVariantIdOrderByCreatedAtDesc(variantId, pageable);
        return mapMovementsToResponsesPage(movements);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<StockMovementResponse> getAllMovements(Pageable pageable) {
        return getAllMovements(null, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<StockMovementResponse> getAllMovements(String type, Pageable pageable) {
        String normalizedType = type == null || type.trim().isEmpty()
                ? null
                : type.trim().toUpperCase(Locale.ROOT);
        Page<StockMovement> movements = normalizedType == null
                ? stockMovementRepository.findAllByOrderByCreatedAtDesc(pageable)
                : stockMovementRepository.findByTypeOrderByCreatedAtDesc(normalizedType, pageable);
        return mapMovementsToResponsesPage(movements);
    }

    // --- CÁC HÀM MAPPER NỘI BỘ (Chống lỗi N+1 Query khi gọi chéo Module) ---

    private Page<StockMovementResponse> mapMovementsToResponsesPage(Page<StockMovement> movements) {
        // Gom tất cả variantId và createdByUserId lại để batch fetch 1 lần duy nhất
        List<StockMovement> content = movements.getContent();
        Set<Long> variantIds = content.stream().map(StockMovement::getVariantId).collect(Collectors.toSet());
        Map<Long, VariantStockSnapshot> variantMap = variantIds.isEmpty()
                ? Map.of()
                : catalogVariantQueryService.getVariantStocks(variantIds).stream()
                        .collect(Collectors.toMap(VariantStockSnapshot::getVariantId, v -> v));
        Map<Long, PublicUserProfile> actorMap = resolveActors(content);

        return movements.map(movement -> buildResponse(
                movement,
                variantMap.get(movement.getVariantId()),
                actorMap));
    }

    private List<StockMovementResponse> mapMovementsToResponses(List<StockMovement> movements) {
        Set<Long> variantIds = movements.stream().map(StockMovement::getVariantId).collect(Collectors.toSet());
        Map<Long, VariantStockSnapshot> variantMap = variantIds.isEmpty()
                ? Map.of()
                : catalogVariantQueryService.getVariantStocks(variantIds).stream()
                        .collect(Collectors.toMap(VariantStockSnapshot::getVariantId, v -> v));
        Map<Long, PublicUserProfile> actorMap = resolveActors(movements);

        return movements.stream()
                .map(movement -> buildResponse(movement, variantMap.get(movement.getVariantId()), actorMap))
                .toList();
    }

    private Map<Long, PublicUserProfile> resolveActors(Collection<StockMovement> movements) {
        if (userService == null || movements == null || movements.isEmpty()) {
            return Map.of();
        }
        Set<Long> actorIds = movements.stream()
                .map(StockMovement::getCreatedByUserId)
                .filter(id -> id != null && id > 0)
                .collect(Collectors.toSet());
        if (actorIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, PublicUserProfile> profiles = userService.getPublicProfiles(actorIds);
        return profiles != null ? profiles : Map.of();
    }

    private String resolveActorDisplayName(Long userId, Map<Long, PublicUserProfile> actorMap) {
        if (userId == null) {
            return "Hệ thống";
        }
        PublicUserProfile profile = actorMap.get(userId);
        if (profile != null && profile.displayName() != null && !profile.displayName().isBlank()) {
            return profile.displayName();
        }
        return "Người dùng #" + userId;
    }

    private StockMovementResponse buildResponse(
            StockMovement movement,
            VariantStockSnapshot variant,
            Map<Long, PublicUserProfile> actorMap) {
        return StockMovementResponse.builder()
                .id(movement.getId())
                .variantId(movement.getVariantId())
                .sku(variant != null ? variant.getSku() : "N/A")
                .productName(variant != null ? variant.getProductName() : "Unknown Product")
                .variantName(variant != null ? variant.getVariantName() : "")
                .type(movement.getType())
                .delta(movement.getDelta())
                .quantityBefore(movement.getQuantityBefore())
                .quantityAfter(movement.getQuantityAfter())
                .referenceType(movement.getReferenceType())
                .referenceId(movement.getReferenceId())
                .operationKey(movement.getOperationKey())
                .note(movement.getNote())
                .createdByUserId(movement.getCreatedByUserId())
                .createdByName(resolveActorDisplayName(movement.getCreatedByUserId(), actorMap))
                .createdAt(movement.getCreatedAt())
                .build();
    }

    // ========================================================================
    // CÁC HÀM NGHIỆP VỤ GHI (ĐÃ ĐƯỢC CHUẨN HÓA)
    // ========================================================================

    @Override
    public StockMovement recordMovement(StockMovement movement) {
        if (stockMovementRepository.findByOperationKey(movement.getOperationKey()).isPresent()) {
            throw new ValidationException("Biến động kho đã được ghi nhận trước đó!");
        }
        return stockMovementRepository.save(movement);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void deductForOrder(Long orderId, Long actorId, List<OrderStockDeduction> lines) {
        validateDeductionRequest(orderId, lines);
        for (OrderStockDeduction line : sortedByVariant(lines)) {
            validateLine(line);
            String operationKey = operationKey(orderId, line.getVariantId());
            if (alreadyProcessed(operationKey)) {
                continue;
            }
            StockChangeResult stockChange = catalogCheckoutService.deductStock(
                    line.getVariantId(), line.getQuantity());
            stockMovementRepository.save(createOrderMovement(
                    orderId, actorId, line.getVariantId(), operationKey, stockChange, "SALE", -line.getQuantity()));
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void restoreForOrder(Long orderId, Long actorId, List<OrderStockDeduction> lines) {
        validateDeductionRequest(orderId, lines);
        for (OrderStockDeduction line : sortedByVariant(lines)) {
            validateLine(line);
            // Khóa chống lặp riêng cho luồng hoàn kho
            String operationKey = "restore-" + orderId + "-variant-" + line.getVariantId();
            if (alreadyProcessed(operationKey)) {
                continue;
            }
            // Hoàn tồn kho là CỘNG lại số lượng đã trừ (delta > 0)
            StockChangeResult stockChange = catalogCheckoutService.adjustStock(
                    line.getVariantId(), line.getQuantity());
            stockMovementRepository.save(createOrderMovement(
                    orderId, actorId, line.getVariantId(), operationKey, stockChange, "CANCEL_RESTORE", line.getQuantity()));
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void restoreForReturnedOrder(Long orderId, Long actorId, List<OrderStockDeduction> lines) {
        validateDeductionRequest(orderId, lines);
        for (OrderStockDeduction line : sortedByVariant(lines)) {
            validateLine(line);
            // Khóa chống lặp riêng cho luồng trả hàng sau giao (tách biệt hoàn toàn với CANCEL_RESTORE)
            String operationKey = "return-" + orderId + "-variant-" + line.getVariantId();
            if (alreadyProcessed(operationKey)) {
                continue;
            }
            StockChangeResult stockChange = catalogCheckoutService.adjustStock(
                    line.getVariantId(), line.getQuantity());
            StockMovement movement = createOrderMovement(
                    orderId, actorId, line.getVariantId(), operationKey, stockChange, "RETURN", line.getQuantity());
            movement.setNote("Nhập hoàn kho từ đơn trả hàng #" + orderId);
            stockMovementRepository.save(movement);
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<PurchaseStockReceipt> receivePurchase(Long purchaseOrderId, Long actorId, String idempotencyKey, List<PurchaseStockReceipt> lines) {
        if (purchaseOrderId == null || purchaseOrderId <= 0 || lines == null || lines.isEmpty()) {
            throw new ValidationException("Bắt buộc phải có thông tin phiếu nhập và danh sách sản phẩm");
        }
        if (idempotencyKey == null || idempotencyKey.trim().isEmpty()) {
            throw new ValidationException("Idempotency key không được để trống");
        }

        String trimmedKey = idempotencyKey.trim();

        // Sắp xếp ID tăng dần để chống Deadlock
        List<PurchaseStockReceipt> sortedLines = lines.stream()
                .sorted(Comparator.comparing(PurchaseStockReceipt::getVariantId,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();

        List<PurchaseStockReceipt> appliedLines = new ArrayList<>();

        for (PurchaseStockReceipt line : sortedLines) {
            if (line == null || line.getVariantId() == null || line.getQuantity() == null || line.getQuantity() <= 0) {
                throw new ValidationException("Danh sách biến thể nhận hàng phải hợp lệ và số lượng > 0");
            }

            String operationKey = "receipt-" + purchaseOrderId + "-" + trimmedKey + "-variant-" + line.getVariantId();
            if (alreadyProcessed(operationKey)) {
                continue;
            }

            // Gọi catalog để TĂNG tồn kho
            StockChangeResult stockChange = catalogCheckoutService.adjustStock(
                    line.getVariantId(), line.getQuantity());

            // Ghi nhật ký StockMovement
            StockMovement movement = StockMovement.builder()
                    .variantId(line.getVariantId())
                    .type("PURCHASE_RECEIPT")
                    .delta(line.getQuantity())
                    .quantityBefore(stockChange.getQuantityBefore())
                    .quantityAfter(stockChange.getQuantityAfter())
                    .referenceType("PURCHASE_ORDER")
                    .referenceId(purchaseOrderId.toString())
                    .operationKey(operationKey)
                    .note("Nhận hàng từ phiếu nhập #" + purchaseOrderId)
                    .createdByUserId(actorId)
                    .build();

            stockMovementRepository.save(movement);
            appliedLines.add(line);
        }

        return appliedLines;
    }

    @Override
    @Transactional
    public void adjustStock(Long variantId, Integer delta, String reason, Long actorId, String idempotencyKey) {
        if (delta == null || delta == 0) {
            throw new ValidationException("Delta điều chỉnh kho phải khác 0");
        }
        if (reason == null || reason.trim().isEmpty()) {
            throw new ValidationException("Bắt buộc phải nhập lý do khi điều chỉnh kho thủ công");
        }
        if (idempotencyKey == null || idempotencyKey.trim().isEmpty()) {
            throw new ValidationException("idempotencyKey không được để trống");
        }

        String operationKey = "adj-" + variantId + "-" + idempotencyKey.trim();
        if (alreadyProcessed(operationKey)) {
            return;
        }

        StockChangeResult stockChange = catalogCheckoutService.adjustStock(variantId, delta);

        StockMovement movement = StockMovement.builder()
                .variantId(variantId)
                .type(delta > 0 ? "IN" : "OUT")
                .delta(delta)
                .quantityBefore(stockChange.getQuantityBefore())
                .quantityAfter(stockChange.getQuantityAfter())
                .referenceType("MANUAL_ADJUSTMENT")
                .referenceId("N/A")
                .operationKey(operationKey)
                .note(reason)
                .createdByUserId(actorId)
                .build();

        stockMovementRepository.save(movement);
    }

    // --- CÁC HÀM VALIDATE VÀ TẠO MOVEMENT HỖ TRỢ ---

    private void validateDeductionRequest(Long orderId, List<OrderStockDeduction> lines) {
        if (orderId == null || orderId <= 0 || lines == null || lines.isEmpty()) {
            throw new ValidationException("Bắt buộc phải có thông tin đơn hàng và danh sách sản phẩm");
        }
    }

    private List<OrderStockDeduction> sortedByVariant(List<OrderStockDeduction> lines) {
        return lines.stream()
                .sorted(Comparator.comparing(OrderStockDeduction::getVariantId,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    private void validateLine(OrderStockDeduction line) {
        if (line == null || line.getVariantId() == null || line.getQuantity() == null || line.getQuantity() <= 0) {
            throw new ValidationException("Danh sách biến thể phải chứa ID và số lượng hợp lệ (> 0)");
        }
    }

    private boolean alreadyProcessed(String operationKey) {
        return stockMovementRepository.findByOperationKey(operationKey).isPresent();
    }

    private String operationKey(Long orderId, Long variantId) {
        return "order-" + orderId + "-variant-" + variantId;
    }

    // Đã refactor lại để tái sử dụng cho cả Sale và Cancel_Restore
    private StockMovement createOrderMovement(Long orderId, Long actorId, Long variantId,
                                            String operationKey, StockChangeResult stockChange, 
                                            String type, int delta) {
        return StockMovement.builder()
                .variantId(variantId)
                .type(type)
                .delta(delta)
                .quantityBefore(stockChange.getQuantityBefore())
                .quantityAfter(stockChange.getQuantityAfter())
                .referenceType("ORDER")
                .referenceId(orderId.toString())
                .operationKey(operationKey)
                .createdByUserId(actorId)
                .build();
    }
}