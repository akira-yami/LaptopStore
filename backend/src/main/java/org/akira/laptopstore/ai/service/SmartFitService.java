package org.akira.laptopstore.ai.service;

import lombok.RequiredArgsConstructor;
import org.akira.laptopstore.ai.dto.SmartFitRequest;
import org.akira.laptopstore.ai.dto.SmartFitRequest.Priority;
import org.akira.laptopstore.ai.dto.SmartFitRequest.Purpose;
import org.akira.laptopstore.ai.dto.SmartFitResponse;
import org.akira.laptopstore.ai.dto.SmartFitResponse.Recommendation;
import org.akira.laptopstore.ai.dto.SmartFitResponse.Specs;
import org.akira.laptopstore.ai.dto.SmartFitResponse.Weights;
import org.akira.laptopstore.ai.util.SmartFitSpecs;
import org.akira.laptopstore.ai.util.SmartFitSpecs.CpuProfile;
import org.akira.laptopstore.ai.util.SmartFitSpecs.GpuKind;
import org.akira.laptopstore.ai.util.SmartFitSpecs.GpuProfile;
import org.akira.laptopstore.catalog.dto.response.CatalogVariantAiSnapshot;
import org.akira.laptopstore.catalog.service.CatalogAiQueryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SmartFitService {

    static final int CANDIDATE_BATCH_SIZE = 500;
    private static final double BATTERY_SHARE = .40;
    private static final double FULL_BATTERY_SCORE_WH = 100;
    private static final String DISCLAIMER = "Điểm dựa trên phân khúc CPU/GPU và thông số trong danh mục. "
            + "Hiệu năng thực tế còn tùy công suất, tản nhiệt và phần mềm. Điểm di động tính 60% trọng lượng và 40% dung lượng pin (Wh). "
            + "Thời lượng pin thực tế còn tùy cấu hình và cách sử dụng. Giá và tồn kho được kiểm tra lại khi thanh toán.";
    private static final Comparator<ScoredVariant> RANKING = Comparator.comparingDouble(ScoredVariant::score).reversed()
            .thenComparing(item -> item.variant().price())
            .thenComparing(item -> item.variant().productId())
            .thenComparing(item -> item.variant().variantId());

    private final CatalogAiQueryService catalogAiQueryService;

    public SmartFitResponse recommend(SmartFitRequest request) {
        Weights weights = switch (request.priority()) {
            case PERFORMANCE -> new Weights(70, 5, 22, 3);
            case VALUE -> new Weights(32, 38, 22, 8);
            case MOBILITY -> new Weights(32, 17, 16, 35);
        };
        Profile profile = switch (request.purpose()) {
            case PROGRAMMING -> new Profile(request.priority() == Priority.PERFORMANCE ? .77 : .88, 16, 512,
                    "chạy IDE cùng container hoặc máy ảo", "lưu mã nguồn, image Docker và máy ảo");
            case GAMING -> new Profile(.26, 16, 512,
                    "chơi game cùng ứng dụng nền", "cài nhiều game cùng lúc");
            case DESIGN -> new Profile(.34, 32, 1024,
                    "mở file thiết kế và dự án lớn", "lưu tài nguyên và bộ nhớ đệm của dự án");
            case OFFICE -> new Profile(1, 8, 256,
                    "mở nhiều tab cùng các ứng dụng văn phòng", "lưu tài liệu và ứng dụng");
        };

        Map<Long, ScoredVariant> bestByProduct = new HashMap<>();
        long afterVariantId = 0;
        List<CatalogVariantAiSnapshot> batch;
        do {
            batch = catalogAiQueryService.getEligibleCandidatesForSmartFit(
                    request.budgetMax(), afterVariantId, CANDIDATE_BATCH_SIZE);
            for (CatalogVariantAiSnapshot variant : batch) {
                ScoredVariant scored = score(variant, request, weights, profile);
                if (scored != null) {
                    bestByProduct.merge(variant.productId(), scored,
                            (first, second) -> RANKING.compare(first, second) <= 0 ? first : second);
                }
            }
            if (batch.size() == CANDIDATE_BATCH_SIZE) {
                afterVariantId = batch.getLast().variantId();
            }
        } while (batch.size() == CANDIDATE_BATCH_SIZE);

        List<Recommendation> selected = bestByProduct.values().stream()
                .sorted(RANKING)
                .limit(request.resultLimit())
                .map(item -> explain(item, request, profile))
                .toList();
        return new SmartFitResponse(selected, weights, DISCLAIMER);
    }

    private ScoredVariant score(CatalogVariantAiSnapshot variant, SmartFitRequest request, Weights weights, Profile profile) {
        if (variant == null || variant.productId() == null || variant.variantId() == null
                || !variant.active() || !variant.productActive() || variant.quantity() <= 0
                || variant.price() == null || variant.price().signum() <= 0
                || variant.price().compareTo(request.budgetMax()) > 0) {
            return null;
        }

        Integer ram = SmartFitSpecs.ramGb(variant.ram());
        Integer ssd = SmartFitSpecs.ssdGb(variant.storage());
        if (!meetsMinimum(ram, request.minRamGb()) || !meetsMinimum(ssd, request.minSsdGb())) {
            return null;
        }
        Double weight = SmartFitSpecs.weightKg(variant.weight());
        Double batteryWh = SmartFitSpecs.batteryWh(variant.battery());
        CpuProfile cpu = SmartFitSpecs.cpuProfile(variant.cpu());
        GpuProfile gpu = SmartFitSpecs.gpuProfile(variant.gpu(), cpu);

        double cpuFit = request.purpose() == Purpose.OFFICE ? Math.min(cpu.fit() / .68, 1) : cpu.fit();
        double gpuFit = request.purpose() == Purpose.GAMING && gpu.kind() == GpuKind.APPLE ? .25 : gpu.fit();
        double purposeFit = profile.cpuShare() * cpuFit + (1 - profile.cpuShare()) * gpuFit;
        double budgetRatio = variant.price().divide(request.budgetMax(), 10, RoundingMode.HALF_UP).doubleValue();
        double budgetFit = 1 - .75 * budgetRatio;
        double memoryFit = .70 * capacityFit(ram, profile.ramTarget()) + .30 * capacityFit(ssd, profile.ssdTarget());
        double weightFit = weight == null ? 0 : Math.clamp(1 - (weight - 1.2) / 1.6, .1, 1);
        double batteryFit = batteryWh == null ? 0 : Math.min(1, batteryWh / FULL_BATTERY_SCORE_WH);
        double mobilityFit = weightFit * (1 - BATTERY_SHARE) + batteryFit * BATTERY_SHARE;
        double score = purposeFit * weights.purpose() + budgetFit * weights.budget()
                + memoryFit * weights.memory() + mobilityFit * weights.mobility();
        Specs specs = new Specs(textOrNull(variant.cpu()), textOrNull(variant.gpu()), ram, ssd, weight, textOrNull(variant.battery()));
        return new ScoredVariant(variant, specs, cpu, gpu, batteryWh, budgetRatio, score);
    }

    private boolean meetsMinimum(Integer actual, Integer minimum) {
        return minimum == null || (actual != null && actual >= minimum);
    }

    private double capacityFit(Integer actual, int target) {
        if (actual == null) {
            return 0;
        }
        double ratio = (double) actual / target;
        // Phần lớn điểm đến từ mốc đủ dùng; dung lượng dư vẫn có giá trị đến gấp đôi mốc đó.
        return .78 * Math.min(1, ratio) + .22 * Math.clamp(ratio - 1, 0, 1);
    }

    private Recommendation explain(ScoredVariant item, SmartFitRequest request, Profile profile) {
        List<String> reasons = new ArrayList<>();
        List<String> tradeoffs = new ArrayList<>();
        CatalogVariantAiSnapshot variant = item.variant();
        Specs specs = item.specs();
        BigDecimal remaining = request.budgetMax().subtract(variant.price());
        if (request.priority() == Priority.VALUE && item.budgetRatio() <= .8) {
            reasons.add("Còn dư " + money(remaining) + " trong ngân sách đã chọn.");
        } else if (item.budgetRatio() >= .9) {
            tradeoffs.add(remaining.signum() == 0 ? "Giá chạm trần ngân sách."
                    : "Giá sát trần ngân sách, còn dư " + money(remaining) + ".");
        }
        if (request.priority() == Priority.MOBILITY) {
            explainMobility(item, request.priority(), reasons, tradeoffs);
        }
        explainCpu(item, request.purpose(), reasons, tradeoffs);
        explainGpu(item, request, reasons, tradeoffs);
        explainCapacity("RAM", specs.ramGb(), profile.ramTarget(), profile.ramUse(), reasons, tradeoffs);
        explainCapacity("SSD", specs.ssdGb(), profile.ssdTarget(), profile.ssdUse(), reasons, tradeoffs);
        if (request.priority() != Priority.MOBILITY) {
            explainMobility(item, request.priority(), reasons, tradeoffs);
        }
        if (item.cpu().arm() && request.purpose() == Purpose.PROGRAMMING) {
            tradeoffs.add("CPU dùng kiến trúc ARM. Kiểm tra công cụ và image Docker dự án có bản ARM64.");
        }
        return new Recommendation(variant.productId(), variant.variantId(), variant.productName(), variant.imageUrl(),
                variant.price(), Math.round(item.score() * 10) / 10.0, List.copyOf(reasons), List.copyOf(tradeoffs), specs);
    }

    private void explainCpu(ScoredVariant item, Purpose purpose, List<String> reasons, List<String> tradeoffs) {
        CpuProfile cpu = item.cpu();
        String model = item.specs().cpu();
        if (cpu.fit() == 0) {
            tradeoffs.add(model == null ? "Danh mục chưa có thông tin CPU."
                    : "Chưa phân loại được CPU " + model + " từ thông tin danh mục.");
            return;
        }
        if (cpu.segment() == null) {
            tradeoffs.add("Danh mục ghi " + model + " nhưng thiếu mã hoặc dòng CPU để chấm chính xác hơn.");
            return;
        }
        String heavyUse = switch (purpose) {
            case PROGRAMMING -> "biên dịch dự án lớn và chạy nhiều tiến trình song song";
            case GAMING -> "game nặng CPU và chạy ứng dụng nền";
            case DESIGN -> "xuất tệp và xử lý dự án phức tạp";
            case OFFICE -> "mở cùng lúc nhiều ứng dụng và tab trình duyệt";
        };
        if (cpu.fit() >= .72) {
            reasons.add(model + " thuộc nhóm CPU được ưu tiên khi " + heavyUse + ".");
        } else if (purpose != Purpose.OFFICE && cpu.fit() < .57) {
            String segment = "U".equals(cpu.segment()) ? " thuộc dòng CPU thiên về tiết kiệm điện."
                    : " hợp với các tác vụ nhẹ.";
            tradeoffs.add(model + segment + " Cân nhắc CPU mạnh hơn nếu thường " + heavyUse + ".");
        } else {
            reasons.add(model + switch (purpose) {
                case PROGRAMMING -> " phù hợp với IDE và các lượt build thông thường.";
                case GAMING -> " đáp ứng nhóm cấu hình chơi game phổ thông theo SmartFit.";
                case DESIGN -> " phù hợp với các dự án thiết kế nhẹ.";
                case OFFICE -> " phù hợp duyệt web, soạn thảo và học trực tuyến.";
            });
        }
    }

    private void explainGpu(ScoredVariant item, SmartFitRequest request, List<String> reasons, List<String> tradeoffs) {
        Purpose purpose = request.purpose();
        if (purpose == Purpose.OFFICE) {
            return;
        }
        String model = item.specs().gpu();
        String gpuUse = switch (purpose) {
            case PROGRAMMING -> "phát triển game, dựng 3D hoặc xử lý có tăng tốc GPU";
            case GAMING -> "chạy game nặng đồ họa";
            case DESIGN -> "dựng 3D, xem trước và xuất dự án có tăng tốc GPU";
            case OFFICE -> throw new IllegalArgumentException("Office does not score graphics");
        };
        GpuProfile gpu = item.gpu();
        switch (gpu.kind()) {
            case DISCRETE -> {
                if (gpu.fit() >= .74) {
                    reasons.add(model + " thuộc nhóm GPU rời được ưu tiên khi " + gpuUse + ".");
                } else if (gpu.fit() >= .60) {
                    reasons.add(model + " là GPU rời, có lợi khi " + gpuUse + ".");
                } else {
                    tradeoffs.add(model + " là GPU rời ở nhóm điểm đồ họa thấp hơn. Kiểm tra yêu cầu phần mềm nếu cần " + gpuUse + ".");
                }
                if (gpu.vramGb() != null && gpu.vramGb() <= 6 && (purpose != Purpose.PROGRAMMING || request.priority() == Priority.PERFORMANCE)) {
                    String heavyUse = switch (purpose) {
                        case PROGRAMMING -> "chạy mô hình AI cục bộ hoặc xử lý cảnh 3D lớn";
                        case GAMING -> "chơi ở độ phân giải cao hoặc đặt chất lượng texture cao";
                        case DESIGN -> "dựng cảnh 3D lớn hoặc dùng nhiều texture độ phân giải cao";
                        case OFFICE -> throw new IllegalArgumentException("Office does not score graphics");
                    };
                    tradeoffs.add(gpu.vramGb() + " GB VRAM có thể giới hạn khi " + heavyUse + ".");
                }
            }
            case APPLE -> {
                String appleGpu = model + " trên Apple Silicon";
                if (purpose == Purpose.GAMING) {
                    tradeoffs.add(appleGpu + " cần kiểm tra game có hỗ trợ macOS trước khi chọn.");
                } else {
                    reasons.add(appleGpu + " có thể tăng tốc ứng dụng tương thích.");
                }
            }
            case INTEGRATED -> {
                if (purpose != Purpose.PROGRAMMING || request.priority() == Priority.PERFORMANCE) {
                    tradeoffs.add(model + " là đồ họa tích hợp. Nếu cần " + gpuUse + ", cân nhắc cấu hình có GPU rời.");
                }
            }
            case UNKNOWN -> {
                if (purpose != Purpose.PROGRAMMING || request.priority() == Priority.PERFORMANCE) {
                    tradeoffs.add(model == null ? "Danh mục chưa có thông tin GPU."
                            : "Chưa xác định được loại GPU từ thông số " + model + ".");
                }
            }
        }
    }

    private void explainCapacity(String label, Integer actual, int target, String usage, List<String> reasons, List<String> tradeoffs) {
        if (actual == null) {
            tradeoffs.add("Chưa xác nhận được dung lượng " + label + " từ danh mục.");
            return;
        }
        String spec = label + " " + capacityLabel(actual);
        if (actual < target) {
            tradeoffs.add(spec + " dưới mốc gợi ý " + capacityLabel(target) + " nếu cần " + usage + ".");
        } else if (actual > target) {
            reasons.add(spec + " cho thêm dư địa để " + usage + ".");
        } else {
            reasons.add(spec + " đạt mốc gợi ý để " + usage + ".");
        }
    }

    private void explainMobility(ScoredVariant item, Priority priority, List<String> reasons, List<String> tradeoffs) {
        explainWeight(item.specs().weightKg(), priority, reasons, tradeoffs);
        Double batteryWh = item.batteryWh();
        if (batteryWh == null) {
            if (priority == Priority.MOBILITY) {
                tradeoffs.add("Chưa xác nhận được dung lượng pin (Wh) từ thông số danh mục.");
            }
            return;
        }
        String capacity = "Pin " + decimalLabel(batteryWh) + " Wh";
        if (batteryWh < 50 && priority == Priority.MOBILITY) {
            tradeoffs.add(capacity + " có dung lượng thấp theo thang điểm SmartFit. Cân nhắc nếu thường làm việc xa ổ cắm.");
        } else if (batteryWh >= 65) {
            reasons.add(capacity + " có dung lượng cao, là điểm cộng khi cần làm việc xa ổ cắm.");
        } else {
            reasons.add(capacity + " theo thông số danh mục, có đóng góp vào điểm di động.");
        }
    }

    private void explainWeight(Double weight, Priority priority, List<String> reasons, List<String> tradeoffs) {
        if (weight == null) {
            if (priority == Priority.MOBILITY) {
                tradeoffs.add("Danh mục chưa có trọng lượng để đánh giá khả năng mang theo.");
            }
            return;
        }
        String weightLabel = decimalLabel(weight) + " kg";
        if (weight <= 1.6 && priority == Priority.MOBILITY) {
            reasons.add("Nặng " + weightLabel + ", thuận tiện mang theo hằng ngày.");
        } else if (weight >= 2 || (weight > 1.6 && priority == Priority.MOBILITY)) {
            tradeoffs.add("Nặng " + weightLabel + ", cần cân nhắc nếu mang máy đi thường xuyên.");
        }
    }

    private String decimalLabel(double value) {
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString().replace('.', ',');
    }

    private String capacityLabel(int gb) {
        return gb % 1024 == 0 ? gb / 1024 + " TB" : gb + " GB";
    }

    private String money(BigDecimal amount) {
        return NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN")).format(amount) + " ₫";
    }

    private String textOrNull(String raw) {
        return raw == null || raw.isBlank() ? null : raw.trim();
    }

    private record Profile(double cpuShare, int ramTarget, int ssdTarget, String ramUse, String ssdUse) {
    }

    private record ScoredVariant(CatalogVariantAiSnapshot variant, Specs specs, CpuProfile cpu, GpuProfile gpu,
                                 Double batteryWh, double budgetRatio, double score) {
    }
}
