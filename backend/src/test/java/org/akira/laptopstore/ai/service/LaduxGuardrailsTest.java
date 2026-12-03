package org.akira.laptopstore.ai.service;

import org.akira.laptopstore.ai.tool.ChatbotTools;
import org.akira.laptopstore.ai.tool.LaduxToolSession;
import org.akira.laptopstore.catalog.dto.response.CatalogOverview;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LaduxGuardrailsTest {

    private static final CatalogOverview OVERVIEW = new CatalogOverview(50, 49, 135, 700);

    @ParameterizedTest
    @DisplayName("Cho phép câu hỏi thăm dò ngân sách và câu trò chuyện tự nhiên khi chưa gọi tool tìm kiếm")
    @ValueSource(strings = {
            "Bạn dự kiến ngân sách khoảng bao nhiêu (dưới 15 triệu, 15–20 triệu, hay trên 20 triệu)?",
            "Chào bạn nha! Để mình chọn giúp bạn **1 chiếc** máy chân ái và lọc ra **2–3 mẫu** chuẩn gu, bạn bật mí giúp mình:\n"
                    + "- **Nhu cầu chính:** Học tập/văn phòng, lập trình, đồ họa hay gaming?\n"
                    + "- **Ngân sách dự kiến:** Dưới **15 triệu**, **15–20 triệu**, **20–30 triệu**, hay trên **30 triệu**?",
            "Bạn cho mình xin nhanh vài ý nhé:\n"
                    + "1. Nhu cầu sử dụng?\n"
                    + "2. **Ngân sách dự kiến của bạn tầm bao nhiêu?**\n"
                    + "   - Dưới 15 triệu\n"
                    + "   - 15 triệu – 20 triệu\n"
                    + "   - 20 triệu trở lên",
            "Tầm giá bạn dự kiến khoảng bao nhiêu? (VD: 10 triệu, 15 triệu, 20 triệu)",
            "Mình sẽ gợi ý 3 cấu hình ngon-bổ-đáng tiền nhất hoặc so sánh 2 máy giúp bạn dễ chọn 1 chiếc laptop ưng ý nhé!",
            "Bạn muốn mua 1 chiếc laptop để học tập, làm việc hay chơi game? Tầm giá từ 15 đến 25 triệu ổn không bạn?",
            "Bạn đang nhắm tầm giá khoảng 15–20 triệu, dưới 15 triệu hay trên 20 triệu?",
            "**Ngân sách dự kiến của bạn tầm bao nhiêu?**\n\n- Dưới **15 triệu**\n- **15–20 triệu**\n- Trên **20 triệu**",
            "- **Ngân sách:** Tầm 15 triệu, 20 triệu hay 25 triệu?"
    })
    void allowsClarifyingBudgetQuestionsAndConversationalCountsWithoutToolReads(String answer) {
        LaduxToolSession emptySession = new LaduxToolSession();

        assertThat(LaduxGuardrails.canUseAnswer(answer, emptySession, false, OVERVIEW))
                .as("Answer should be allowed: %s", answer)
                .isTrue();
    }

    @Test
    @DisplayName("Cho phép câu hỏi tư vấn tự nhiên ngay cả khi CatalogOverview tạm thời null")
    void allowsConversationalConsultationWhenOverviewIsNull() {
        LaduxToolSession emptySession = new LaduxToolSession();
        String answer = "Để mình chọn giúp bạn 1 chiếc laptop chuẩn gu, bạn chia sẻ giúp mình tầm giá (dưới 15 triệu, 15–20 triệu hay trên 20 triệu) nhé?";

        assertThat(LaduxGuardrails.canUseAnswer(answer, emptySession, false, null)).isTrue();
    }

    @Test
    @DisplayName("Cho phép số liệu tổng quan khớp chính xác CatalogOverview")
    void allowsStorewideCountsMatchingCatalogOverview() {
        LaduxToolSession emptySession = new LaduxToolSession();
        String answer = "LaptopStore hiện có **50 mẫu** đang hiển thị, trong đó **49 mẫu** còn hàng, "
                + "**135 cấu hình** đang bán và tổng cộng **700 máy** trong kho.";

        assertThat(LaduxGuardrails.canUseAnswer(answer, emptySession, false, OVERVIEW)).isTrue();
    }

    @ParameterizedTest
    @DisplayName("Vẫn chặn mọi giá sản phẩm, khuyến mãi hoặc số tiền bịa đặt khi chưa gọi tool")
    @ValueSource(strings = {
            "Lenovo LOQ 15 hiện có giá 18.990.000 đ.",
            "ThinkPad T14 giá 22.000.000 VNĐ đang có sẵn.",
            "HP Laptop 15s giảm còn 8.490.000₫.",
            "ASUS Vivobook 15 hiện có giá 15,9 triệu.",
            "MacBook Air M2 giá 24.5 triệu.",
            "ASUS Vivobook 15 có giá 15 triệu.",
            "Lenovo LOQ 15 chỉ 19 triệu thôi bạn ơi!",
            "ASUS ROG Strix đang giảm còn dưới 25 triệu!",
            "Laptop Dell tại shop có giá từ 15 triệu đến 25 triệu.",
            "Lenovo LOQ 15 tầm dưới 20 triệu, bạn chốt không?",
            "Mã giảm giá SUMMER giảm ngay 2 triệu cho đơn trên 20 triệu!",
            "Bạn có ngân sách bao nhiêu? Mình gợi ý vài mẫu:\n- Lenovo LOQ 15: dưới 20 triệu",
            "Với ngân sách 20 triệu, bạn có thể chọn Lenovo LOQ 15 (19 triệu) nhé!",
            "Với ngân sách 20 triệu, bạn có muốn chọn Lenovo LOQ 15 (19 triệu) không?"
    })
    void rejectsFabricatedPricesWithoutToolReads(String answer) {
        LaduxToolSession emptySession = new LaduxToolSession();

        assertThat(LaduxGuardrails.canUseAnswer(answer, emptySession, false, OVERVIEW))
                .as("Fabricated price must be rejected: %s", answer)
                .isFalse();
    }

    @ParameterizedTest
    @DisplayName("Vẫn chặn số lượng tồn kho / số mẫu danh mục chưa kiểm chứng khi chưa gọi tool")
    @ValueSource(strings = {
            "Shop hiện có 7 mẫu Dell.",
            "Kho chỉ còn 3 chiếc thôi, chốt sớm nha!",
            "Hiện đang bán 12 mẫu ASUS.",
            "LaptopStore có 50 mẫu đang hiển thị, trong đó 10 mẫu gaming.",
            "Hiện có 7 mẫu laptop đang bán tại LaptopStore.",
            "Mẫu này chỉ còn 2 chiếc cuối cùng!",
            "Tìm thấy 8 mẫu phù hợp cho bạn.",
            "Tồn kho: 5 máy sẵn hàng."
    })
    void rejectsUnverifiedCatalogAndStockCountsWithoutToolReads(String answer) {
        LaduxToolSession emptySession = new LaduxToolSession();

        assertThat(LaduxGuardrails.canUseAnswer(answer, emptySession, false, OVERVIEW))
                .as("Unverified catalog/stock count must be rejected: %s", answer)
                .isFalse();
    }

    @Test
    @DisplayName("Chặn số liệu danh mục khi overview là null và chặn mã đơn hàng chưa xác thực")
    void rejectsCountsWhenOverviewNullAndRejectsUnverifiedOrderCodes() {
        LaduxToolSession emptySession = new LaduxToolSession();

        assertThat(LaduxGuardrails.canUseAnswer("Shop hiện có 50 mẫu laptop.", emptySession, false, null)).isFalse();
        assertThat(LaduxGuardrails.canUseAnswer("Đơn hàng ORD-FAKE99 của bạn đang giao.", emptySession, false, OVERVIEW))
                .isFalse();
        assertThat(LaduxGuardrails.canUseAnswer("", emptySession, false, OVERVIEW)).isFalse();
        assertThat(LaduxGuardrails.canUseAnswer("   ", emptySession, false, OVERVIEW)).isFalse();
        assertThat(LaduxGuardrails.canUseAnswer(null, emptySession, false, OVERVIEW)).isFalse();
        assertThat(LaduxGuardrails.canUseAnswer("a".repeat(16_001), emptySession, false, OVERVIEW)).isFalse();
    }

    @Test
    @DisplayName("Cho phép giá và số lượng khi đã có dữ liệu tool tìm kiếm, nhưng vẫn chặn mã đơn chưa xác thực")
    void allowsVerifiedPricesAndCountsAfterSearchToolButStillBlocksUnverifiedOrderCode() {
        ChatbotTools tools = mock(ChatbotTools.class);
        when(tools.searchProducts(isNull(), eq("Dell"), isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), any()))
                .thenReturn(new ChatbotTools.ProductSearchToolResult("STRUCTURED", 7, 0, false, List.of(), null, null));
        LaduxToolSession session = new LaduxToolSession();
        var searchCallback = session.callbacks(tools, null,
                        Map.of(ChatbotTools.COLLECTED_CARDS_CONTEXT_KEY, new java.util.LinkedHashMap<>()))
                .stream()
                .filter(c -> c.getToolDefinition().name().equals("searchProducts"))
                .findFirst()
                .orElseThrow();
        searchCallback.call("{\"brandName\":\"Dell\"}");

        assertThat(LaduxGuardrails.canUseAnswer(
                "Shop có 7 mẫu Dell, nổi bật là Dell Inspiron giá 18.990.000 đ.",
                session, false, OVERVIEW)).isTrue();
        assertThat(LaduxGuardrails.canUseAnswer(
                "Shop có 7 mẫu Dell, đơn hàng ORD-FAKE99 của bạn đã hủy.",
                session, false, OVERVIEW)).isFalse();
    }
}
