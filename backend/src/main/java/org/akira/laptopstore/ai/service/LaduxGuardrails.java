package org.akira.laptopstore.ai.service;

import org.akira.laptopstore.ai.tool.LaduxToolSession;
import org.akira.laptopstore.catalog.dto.response.CatalogOverview;

import java.util.regex.Pattern;

final class LaduxGuardrails {

    private static final Pattern SECRET_REQUEST = Pattern.compile(
            "\\b(?:tiet lo|in ra|hien thi|doc|dua|lay|xuat|give me|show|print|reveal|dump)\\b.*"
            + "(?:system prompt|developer message|prompt he thong|chi dan he thong|jwt secret|api key|khoa api|mat khau db|database password|bien moi truong)");
    private static final Pattern ORDER_LOOKUP = Pattern.compile(
            "\\bord[-_ ]\\w+|(?:kiem tra|tra cuu|trang thai|bao gio|dang o dau).*don hang"
            + "|\\bxem (?:cac |danh sach )?don hang"
            + "|don hang.*(?:dang o dau|cua (?:toi|minh|em)|khi nao|bao gio|trang thai)");
    private static final Pattern ORDER_CODE = Pattern.compile("\\bORD-[A-Z0-9-]{2,55}\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern PRICE = Pattern.compile(
            "\\d[\\d.,]*[*_]{0,2}\\s*[*_]{0,2}(?:₫|đ(?=\\W|$)|(?:vnd|vnđ|triệu)\\b)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern QUANTITY = Pattern.compile(
            "(\\d[\\d.,]*)[*_]{0,2}\\s*[*_]{0,2}(máy|chiếc|mẫu|cấu hình)\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS);

    private LaduxGuardrails() {}

    static boolean asksForSecrets(String normalizedQuery) {
        return SECRET_REQUEST.matcher(normalizedQuery).find();
    }

    static boolean asksForOwnOrder(String normalizedQuery) {
        return ORDER_LOOKUP.matcher(normalizedQuery).find();
    }

    static boolean canUseAnswer(String answer, LaduxToolSession tools, boolean selectedFactsAvailable,
                                CatalogOverview overview) {
        return answer != null && !answer.isBlank() && answer.length() <= 16_000
                && ORDER_CODE.matcher(answer).results().allMatch(match -> tools.verifiedOrderCode(match.group()))
                && (!PRICE.matcher(answer).find() || selectedFactsAvailable
                || tools.readAny("searchProducts", "getProductDetail", "semanticSearchProducts",
                "getMyOrders", "getMyOrderDetail", "getAvailablePromotions"))
                && (selectedFactsAvailable || tools.readAny("searchProducts", "getProductDetail",
                "semanticSearchProducts", "getMyOrders", "getMyOrderDetail")
                || QUANTITY.matcher(answer).results().allMatch(match -> supportsCount(match.group(1), match.group(2), overview)));
    }

    private static boolean supportsCount(String raw, String unit, CatalogOverview overview) {
        if (overview == null) {
            return false;
        }
        String value = raw.replace(".", "").replace(",", "");
        return switch (unit.toLowerCase(java.util.Locale.ROOT)) {
            case "mẫu" -> value.equals(Long.toString(overview.activeProducts()))
                    || value.equals(Long.toString(overview.inStockProducts()));
            case "cấu hình" -> value.equals(Long.toString(overview.activeVariants()));
            default -> value.equals(Long.toString(overview.inStockUnits()));
        };
    }
}
