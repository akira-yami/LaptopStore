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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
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
        when(catalogAiQueryService.getEligibleCandidatesForSmartFit(any(), anyLong(), anyInt()))
                .thenReturn(List.of(valid, soldOut, overBudget, lowRam));

        SmartFitResponse result = service().recommend(new SmartFitRequest(
                BigDecimal.valueOf(30_000_000), Purpose.PROGRAMMING, Priority.PERFORMANCE, 16, 512, 5
        ));

        assertThat(result.recommendations()).extracting(Recommendation::variantId).containsExactly(101L);
        assertThat(result.weights()).isEqualTo(new SmartFitResponse.Weights(70, 5, 22, 3));
    }

    @Test
    @DisplayName("Ưu tiên khác nhau thay đổi trọng số và thứ hạng gợi ý giữa máy hiệu năng và máy di động")
    void prioritiesChangeWeightsAndRanking() {
        CatalogVariantAiSnapshot powerful = snapshot(1L, 101L, 29_000_000, "16GB", "512GB SSD", 3, true, true, "Intel Core i7-13700H", "NVIDIA RTX 4060", "2.6 kg", "90 Wh");
        CatalogVariantAiSnapshot mobile = snapshot(2L, 102L, 16_000_000, "16GB", "512GB SSD", 3, true, true, "Intel Core i5-1340P", "Intel Iris Xe", "1.2 kg", "60 Wh");
        when(catalogAiQueryService.getEligibleCandidatesForSmartFit(any(), anyLong(), anyInt()))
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
    @DisplayName("Pin lớn cải thiện thứ hạng di động và xuất hiện trong lý do phù hợp")
    void mobilityRankingAccountsForBatteryCapacity() {
        CatalogVariantAiSnapshot smallerBattery = snapshot(1L, 101L, 18_000_000, "16GB", "512GB SSD", 3, true, true,
                "Intel Core Ultra 7 155H", "Intel Arc Graphics", "1.2kg", "43Wh");
        CatalogVariantAiSnapshot largerBattery = snapshot(2L, 201L, 23_000_000, "16GB", "512GB SSD", 3, true, true,
                "Intel Core Ultra 7 155H", "Intel Arc Graphics", "1.2kg", "4-cell, 75,5 W·h");
        when(catalogAiQueryService.getEligibleCandidatesForSmartFit(any(), anyLong(), anyInt()))
                .thenReturn(List.of(smallerBattery, largerBattery));

        SmartFitRequest mobility = new SmartFitRequest(
                BigDecimal.valueOf(30_000_000), Purpose.PROGRAMMING, Priority.MOBILITY, null, null, 3);
        List<Recommendation> recs = service().recommend(mobility).recommendations();

        assertThat(recs).extracting(Recommendation::variantId).containsExactly(201L, 101L);
        assertThat(recs.getFirst().reasons()).anyMatch(reason -> reason.contains("Pin 75,5 Wh"))
                .anyMatch(reason -> reason.contains("1,2 kg"));
        assertThat(recs.getLast().tradeoffs()).anyMatch(tradeoff -> tradeoff.contains("Pin 43 Wh"));

        SmartFitRequest performance = new SmartFitRequest(
                mobility.budgetMax(), mobility.purpose(), Priority.PERFORMANCE, null, null, 3);
        assertThat(service().recommend(performance).recommendations())
                .extracting(Recommendation::variantId).containsExactly(101L, 201L);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"65 W", "6000 mAh", "Tối đa 12 giờ", "50–75 Wh"})
    @DisplayName("Dữ liệu pin mơ hồ không thay thế dung lượng theo Wh")
    void reportsUnknownBatteryCapacity(String battery) {
        CatalogVariantAiSnapshot unknownBattery = snapshot(1L, 101L, 20_000_000, "16GB", "512GB SSD", 3, true, true,
                "Intel Core Ultra 7 155H", "Intel Arc Graphics", "1.2kg", battery);
        when(catalogAiQueryService.getEligibleCandidatesForSmartFit(any(), anyLong(), anyInt()))
                .thenReturn(List.of(unknownBattery));

        Recommendation rec = service().recommend(new SmartFitRequest(
                BigDecimal.valueOf(30_000_000), Purpose.PROGRAMMING, Priority.MOBILITY, null, null, 3
        )).recommendations().getFirst();

        assertThat(rec.reasons()).noneMatch(reason -> reason.startsWith("Pin "));
        assertThat(rec.tradeoffs()).anyMatch(tradeoff -> tradeoff.contains("Chưa xác nhận được dung lượng pin (Wh)"));
    }

    @Test
    @DisplayName("Mỗi sản phẩm chỉ xuất hiện một lần với biến thể đạt điểm cao nhất")
    void deduplicatesProductKeepingBestScoringVariant() {
        CatalogVariantAiSnapshot v1 = snapshot(1L, 101L, 15_000_000, "8GB", "512GB SSD", 3, true, true, "Intel Core i5", "Intel Iris Xe", "1.5 kg", "55 Wh");
        CatalogVariantAiSnapshot v2 = snapshot(1L, 102L, 16_000_000, "16GB", "512GB SSD", 3, true, true, "Intel Core i5", "Intel Iris Xe", "1.5 kg", "55 Wh");
        CatalogVariantAiSnapshot v3 = snapshot(2L, 201L, 18_000_000, "16GB", "512GB SSD", 3, true, true, "Intel Core i5", "Intel Iris Xe", "1.5 kg", "55 Wh");
        when(catalogAiQueryService.getEligibleCandidatesForSmartFit(any(), anyLong(), anyInt()))
                .thenReturn(List.of(v1, v2, v3));

        List<Recommendation> recs = service().recommend(new SmartFitRequest(
                BigDecimal.valueOf(30_000_000), Purpose.PROGRAMMING, Priority.PERFORMANCE, null, null, 5
        )).recommendations();

        assertThat(recs).hasSize(2);
        assertThat(recs).filteredOn(r -> r.productId().equals(1L)).first().extracting(Recommendation::variantId).isEqualTo(102L);
    }

    @Test
    @DisplayName("Lập trình ưu tiên hiệu năng phân biệt CPU dòng U/H và hai phân khúc GPU rời")
    void programmingPerformanceRanksCpuAndGpuAheadOfCheapIntegratedMachine() {
        CatalogVariantAiSnapshot pavilion = snapshot(1L, 101L, 15_290_000, "16GB", "512GB SSD", 5, true, true,
                "Intel Core i5-1335U", "Intel Iris Xe", "1.41kg", "43Wh");
        CatalogVariantAiSnapshot fastCpuOnly = snapshot(2L, 201L, 23_000_000, "16GB", "512GB SSD", 5, true, true,
                "Intel Core i7-13700H", "Intel Iris Xe", "1.41kg", "55Wh");
        CatalogVariantAiSnapshot rtx4050 = snapshot(3L, 301L, 28_490_000, "16GB", "512GB SSD", 5, true, true,
                "Intel Core i7-13700H", "NVIDIA GeForce RTX 4050 6GB", "2.2kg", "90Wh");
        CatalogVariantAiSnapshot rtx4060 = snapshot(4L, 401L, 29_490_000, "16GB", "512GB SSD", 5, true, true,
                "Intel Core i7-13700H", "NVIDIA GeForce RTX 4060 8GB", "2.2kg", "90Wh");
        when(catalogAiQueryService.getEligibleCandidatesForSmartFit(any(), anyLong(), anyInt()))
                .thenReturn(List.of(pavilion, rtx4050, fastCpuOnly, rtx4060));

        List<Recommendation> recs = service().recommend(new SmartFitRequest(
                BigDecimal.valueOf(30_000_000), Purpose.PROGRAMMING, Priority.PERFORMANCE, null, null, 4
        )).recommendations();

        assertThat(recs).extracting(Recommendation::variantId).containsExactly(401L, 301L, 201L, 101L);
        assertThat(recs.getFirst().reasons()).anyMatch(reason -> reason.contains("RTX 4060") && reason.contains("tăng tốc GPU"));
        assertThat(recs.getFirst().tradeoffs()).anyMatch(tradeoff -> tradeoff.contains("2,2 kg"));
        assertThat(recs.get(1).tradeoffs()).anyMatch(tradeoff -> tradeoff.contains("6 GB VRAM"));
        assertThat(recs.getLast().tradeoffs()).anyMatch(tradeoff -> tradeoff.contains("i5-1335U"))
                .anyMatch(tradeoff -> tradeoff.contains("Intel Iris Xe") && tradeoff.contains("tích hợp"));
        assertThat(recs).allSatisfy(rec -> assertThat(rec.tradeoffs()).noneMatch(tradeoff -> tradeoff.contains("thời lượng pin")));
    }

    @Test
    @DisplayName("Hiệu năng phân biệt SKU có RAM và SSD vượt mốc, kể cả khi có ghi tốc độ và chuẩn PCIe")
    void programmingPerformanceRewardsCapacityHeadroom() {
        CatalogVariantAiSnapshot standard = snapshot(1L, 101L, 20_000_000, "16GB", "512GB SSD", 4, true, true,
                "AMD Ryzen 7 7735HS", "NVIDIA RTX 4050", "2.2kg", null);
        CatalogVariantAiSnapshot upgraded = snapshot(1L, 102L, 26_000_000, "24 GB DDR5-4800", "1 TB PCIe-4 NVMe SSD", 4, true, true,
                "AMD Ryzen 7 7735HS", "NVIDIA RTX 4050", "2.2kg", null);
        when(catalogAiQueryService.getEligibleCandidatesForSmartFit(any(), anyLong(), anyInt()))
                .thenReturn(List.of(standard, upgraded));

        Recommendation rec = service().recommend(new SmartFitRequest(
                BigDecimal.valueOf(30_000_000), Purpose.PROGRAMMING, Priority.PERFORMANCE, 16, 512, 3
        )).recommendations().getFirst();

        assertThat(rec.variantId()).isEqualTo(102L);
        assertThat(rec.reasons()).anyMatch(reason -> reason.contains("RAM 24 GB") && reason.contains("container"))
                .anyMatch(reason -> reason.contains("SSD 1 TB") && reason.contains("Docker"));
    }

    @Test
    @DisplayName("Mô tả GPU Apple từ catalog được nhận diện cùng với model CPU")
    void recognizesAppleGraphicsFromCpuAndGpuDescriptions() {
        CatalogVariantAiSnapshot apple = snapshot(1L, 101L, 25_000_000, "32GB", "1TB SSD", 4, true, true,
                "Apple M3 Pro 11 nhân CPU", "GPU 14 nhân", "1.61kg", "72.4Wh");
        CatalogVariantAiSnapshot neo = snapshot(2L, 201L, 17_000_000, "8GB", "512GB SSD", 4, true, true,
                "Apple A18 Pro 6 lõi", "GPU Apple 5 lõi", "1.23kg", "36.5Wh");
        when(catalogAiQueryService.getEligibleCandidatesForSmartFit(any(), anyLong(), anyInt()))
                .thenReturn(List.of(apple, neo));

        List<Recommendation> recs = service().recommend(new SmartFitRequest(
                BigDecimal.valueOf(30_000_000), Purpose.DESIGN, Priority.PERFORMANCE, null, null, 3
        )).recommendations();

        assertThat(recs).extracting(Recommendation::variantId).containsExactly(101L, 201L);
        assertThat(recs.getFirst().reasons()).anyMatch(reason -> reason.contains("GPU 14 nhân trên Apple Silicon"));
        assertThat(recs.getLast().reasons()).anyMatch(reason -> reason.contains("GPU Apple 5 lõi trên Apple Silicon"));
    }

    @Test
    @DisplayName("SKU ở lô sau vẫn cạnh tranh với các SKU ở lô đầu")
    void considersCandidatesPastTheFirstBatch() {
        int batchSize = SmartFitService.CANDIDATE_BATCH_SIZE;
        List<CatalogVariantAiSnapshot> firstBatch = LongStream.rangeClosed(1, batchSize)
                .mapToObj(id -> snapshot(id, id, 10_000_000, "16GB", "512GB SSD", 4, true, true,
                        "Intel Core i5-1335U", "Intel Iris Xe", "1.41kg", "43Wh"))
                .toList();
        CatalogVariantAiSnapshot powerful = snapshot(batchSize + 1L, batchSize + 1L, 28_490_000,
                "32GB", "1TB SSD", 4, true, true, "Intel Core i7-13650HX", "NVIDIA GeForce RTX 4060", "2.65kg", "86Wh");
        when(catalogAiQueryService.getEligibleCandidatesForSmartFit(any(), eq(0L), eq(batchSize))).thenReturn(firstBatch);
        when(catalogAiQueryService.getEligibleCandidatesForSmartFit(any(), eq((long) batchSize), eq(batchSize)))
                .thenReturn(List.of(powerful));

        List<Recommendation> recs = service().recommend(new SmartFitRequest(
                BigDecimal.valueOf(30_000_000), Purpose.PROGRAMMING, Priority.PERFORMANCE, null, null, 3
        )).recommendations();

        assertThat(recs).extracting(Recommendation::variantId).containsExactly(powerful.variantId(), 1L, 2L);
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
