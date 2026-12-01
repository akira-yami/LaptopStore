package org.akira.laptopstore.ai.service;

import org.akira.laptopstore.ai.dto.SmartFitRequest;
import org.akira.laptopstore.ai.dto.SmartFitRequest.Priority;
import org.akira.laptopstore.ai.dto.SmartFitRequest.Purpose;
import org.akira.laptopstore.ai.dto.SmartFitResponse;
import org.akira.laptopstore.ai.dto.SmartFitResponse.Recommendation;
import org.akira.laptopstore.catalog.dto.response.CatalogVariantAiSnapshot;
import org.akira.laptopstore.catalog.service.CatalogAiQueryService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SmartFitServiceTest {

    @Mock
    private CatalogAiQueryService catalogAiQueryService;

    private SmartFitService service() {
        return new SmartFitService(catalogAiQueryService);
    }

    @Test
    @DisplayName("Loại bỏ biến thể hết hàng, ngừng bán, vượt ngân sách hoặc không đủ RAM/SSD tối thiểu")
    void rejectsIneligibleCandidatesStrictly() {
        CatalogVariantAiSnapshot valid = snapshot(1L, 101L, 20_000_000, "16GB DDR5", "512GB SSD NVMe", 5, true, true, "Intel Core i5-1340P", "Intel Iris Xe", "1.5 kg", "55 Wh");
        CatalogVariantAiSnapshot soldOut = snapshot(2L, 102L, 18_000_000, "16GB", "512GB SSD", 0, true, true, "Intel Core i5", "Intel Iris Xe", "1.4 kg", "50 Wh");
        CatalogVariantAiSnapshot overBudget = snapshot(3L, 103L, 35_000_000, "16GB", "512GB SSD", 3, true, true, "Intel Core i7", "RTX 4060", "2.0 kg", "70 Wh");
        CatalogVariantAiSnapshot lowRam = snapshot(4L, 104L, 15_000_000, "8GB", "512GB SSD", 4, true, true, "Intel Core i5", "Intel Iris Xe", "1.4 kg", "50 Wh");
        when(catalogAiQueryService.getEligibleCandidatesForSmartFit(any(), anyInt()))
                .thenReturn(List.of(valid, soldOut, overBudget, lowRam));

        SmartFitResponse result = service().recommend(new SmartFitRequest(
                BigDecimal.valueOf(30_000_000), Purpose.PROGRAMMING, Priority.PERFORMANCE, 16, 512, 5
        ));

        assertThat(result.recommendations()).extracting(Recommendation::variantId).containsExactly(101L);
        assertThat(result.weights()).isEqualTo(new SmartFitResponse.Weights(50, 15, 25, 10));
    }

    @Test
    @DisplayName("Ưu tiên khác nhau thay đổi trọng số và thứ hạng gợi ý giữa máy hiệu năng và máy di động")
    void prioritiesChangeWeightsAndRanking() {
        CatalogVariantAiSnapshot powerful = snapshot(1L, 101L, 29_000_000, "16GB", "512GB SSD", 3, true, true, "Intel Core i7-13700H", "NVIDIA RTX 4060", "2.6 kg", "90 Wh");
        CatalogVariantAiSnapshot mobile = snapshot(2L, 102L, 16_000_000, "16GB", "512GB SSD", 3, true, true, "Intel Core i5-1340P", "Intel Iris Xe", "1.2 kg", "60 Wh");
        when(catalogAiQueryService.getEligibleCandidatesForSmartFit(any(), anyInt()))
                .thenReturn(List.of(mobile, powerful));

        SmartFitResponse perf = service().recommend(new SmartFitRequest(
                BigDecimal.valueOf(30_000_000), Purpose.GAMING, Priority.PERFORMANCE, null, null, 3
        ));
        SmartFitResponse mob = service().recommend(new SmartFitRequest(
                BigDecimal.valueOf(30_000_000), Purpose.GAMING, Priority.MOBILITY, null, null, 3
        ));

        assertThat(perf.recommendations().getFirst().productId()).isEqualTo(1L);
        assertThat(mob.recommendations().getFirst().productId()).isEqualTo(2L);
    }

    @Test
    @DisplayName("Mỗi sản phẩm chỉ xuất hiện một lần với biến thể đạt điểm cao nhất")
    void deduplicatesProductKeepingBestScoringVariant() {
        CatalogVariantAiSnapshot v1 = snapshot(1L, 101L, 15_000_000, "8GB", "512GB SSD", 3, true, true, "Intel Core i5", "Intel Iris Xe", "1.5 kg", "55 Wh");
        CatalogVariantAiSnapshot v2 = snapshot(1L, 102L, 16_000_000, "16GB", "512GB SSD", 3, true, true, "Intel Core i5", "Intel Iris Xe", "1.5 kg", "55 Wh");
        CatalogVariantAiSnapshot v3 = snapshot(2L, 201L, 18_000_000, "16GB", "512GB SSD", 3, true, true, "Intel Core i5", "Intel Iris Xe", "1.5 kg", "55 Wh");
        when(catalogAiQueryService.getEligibleCandidatesForSmartFit(any(), anyInt()))
                .thenReturn(List.of(v1, v2, v3));

        List<Recommendation> recs = service().recommend(new SmartFitRequest(
                BigDecimal.valueOf(30_000_000), Purpose.PROGRAMMING, Priority.PERFORMANCE, null, null, 5
        )).recommendations();

        assertThat(recs).hasSize(2);
        assertThat(recs).filteredOn(r -> r.productId().equals(1L)).first().extracting(Recommendation::variantId).isEqualTo(102L);
    }

    private CatalogVariantAiSnapshot snapshot(
            Long productId, Long variantId, long price, String ram, String storage, int qty,
            boolean active, boolean productActive, String cpu, String gpu, String weight, String battery
    ) {
        return new CatalogVariantAiSnapshot(
                variantId, productId, "Laptop " + productId, "SKU-" + variantId,
                ram, storage, "Đen", BigDecimal.valueOf(price), qty, active, productActive,
                cpu, gpu, "14 inch FHD", battery, weight, "Windows 11", "/uploads/products/" + productId + ".jpg",
                BigDecimal.valueOf(price), null
        );
    }
}
