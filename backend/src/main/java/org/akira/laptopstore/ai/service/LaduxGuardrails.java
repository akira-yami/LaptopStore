package org.akira.laptopstore.ai.service;

import org.akira.laptopstore.ai.tool.LaduxToolSession;
import org.akira.laptopstore.catalog.dto.response.CatalogOverview;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

final class LaduxGuardrails {

    private static final int MAX_ANSWER_LENGTH = 16_000;
    private static final int MAX_BUDGET_OPTION_LOOKBACK_LINES = 6;
    private static final int UNICODE_FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;

    private static final Pattern SECRET_REQUEST = Pattern.compile(
            "\\b(?:tiet lo|in ra|hien thi|doc|dua|lay|xuat|give me|show|print|reveal|dump)\\b.*"
            + "(?:system prompt|developer message|prompt he thong|chi dan he thong|jwt secret|api key|khoa api|mat khau db|database password|bien moi truong)");
    private static final Pattern ORDER_LOOKUP = Pattern.compile(
            "\\bord[-_ ]\\w+|(?:kiem tra|tra cuu|trang thai|bao gio|dang o dau).*don hang"
            + "|\\bxem (?:cac |danh sach )?don hang"
            + "|don hang.*(?:dang o dau|cua (?:toi|minh|em)|khi nao|bao gio|trang thai)");
    private static final Pattern ORDER_CODE = Pattern.compile("\\bORD-[A-Z0-9-]{2,55}\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern PRICE = Pattern.compile(
            "(\\d[\\d.,]*)[*_]{0,2}\\s*[*_]{0,2}(₫|đ(?=\\W|$)|(?:vnd|vnđ|triệu)\\b)",
            UNICODE_FLAGS);
    private static final Pattern QUANTITY = Pattern.compile(
            "(\\d[\\d.,]*)[*_]{0,2}\\s*[*_]{0,2}(máy|chiếc|mẫu|cấu hình)\\b",
            UNICODE_FLAGS);

    private static final Pattern ROUND_MILLIONS = Pattern.compile("\\d{1,3}");
    private static final Pattern PRICE_ASSERTION_CUE = Pattern.compile(
            "(?:\\bcó\\s+giá\\b|\\bgiá\\s+(?:bán|niêm\\s+yết|gốc|khuyến\\s+mãi|ưu\\s+đãi|hiện\\s+tại|chỉ|là)\\b"
            + "|(?<!\\btầm\\s)(?<!\\bmức\\s)(?<!\\bkhoảng\\s)\\bgiá\\s+(?:khoảng|tầm|từ)\\b"
            + "|\\bchỉ\\s+(?:còn|từ)\\b|\\bgiảm\\s+(?:còn|ngay|tới|đến)\\b|\\bđang\\s+(?:giảm|bán)\\b"
            + "|\\bbán\\s+với\\s+giá\\b|\\bmã\\s+giảm\\b|\\bvoucher\\b|\\bcoupon\\b"
            + "|\\btổng\\s+(?:tiền|cộng)\\b|\\bthành\\s+tiền\\b|\\bthanh\\s+toán\\b)",
            UNICODE_FLAGS);
    private static final Pattern BUDGET_INQUIRY_CUE = Pattern.compile(
            "(?:\\bngân\\s+sách\\b|\\btầm\\s+giá\\b|\\bmức\\s+giá\\b|\\bkhoảng\\s+giá\\b|\\btài\\s+chính\\b"
            + "|\\bdự\\s+kiến\\b|\\bđầu\\s+tư\\b|\\bphân\\s+khúc\\b|\\bchi\\s+phí\\b|\\bbao\\s+nhiêu\\b)",
            UNICODE_FLAGS);
    private static final Pattern BUDGET_EXAMPLE_OR_QUESTION_CUE = Pattern.compile(
            "\\b(?:ví\\s+dụ|vd|chẳng\\s+hạn|bao\\s+nhiêu|tầm\\s+nào|khoảng\\s+nào|mức\\s+nào)\\b",
            UNICODE_FLAGS);
    private static final Pattern BUDGET_ALTERNATIVES_QUESTION = Pattern.compile(
            "\\d{1,3}[*_\\s]*triệu[^.?\\n]{0,20}\\b(?:hay|hoặc)\\b[^.?\\n]{0,20}\\d{1,3}[*_\\s]*triệu[^\\n]*\\?",
            UNICODE_FLAGS);
    private static final Pattern BUDGET_BRACKET_BEFORE = Pattern.compile(
            "(?:\\b(?:dưới|trên|từ|đến|tới)\\b|[-–—~])[*_:\\s]*$",
            UNICODE_FLAGS);
    private static final Pattern BUDGET_BRACKET_AFTER = Pattern.compile(
            "^[*_\\s]*(?:trở\\s+(?:lên|xuống)\\b|đổ\\s+(?:lại|xuống)\\b|(?:[-–—~]|\\b(?:đến|tới)\\b)[*_\\s]*\\d)",
            UNICODE_FLAGS);
    private static final Pattern BUDGET_OPTION_LINE = Pattern.compile(
            "^\\s*(?:[-*•]|\\d+[.)])\\s*[*_]*(?:(?:dưới|trên|từ|khoảng|tầm)\\b|\\d)",
            UNICODE_FLAGS);

    private static final Pattern COUNT_ASSERTION_BEFORE = Pattern.compile(
            "\\b(?:có|còn|tổng(?:\\s+cộng)?|tất\\s+cả|trong\\s+đó|tồn(?:\\s+kho)?|sẵn|số\\s+lượng|"
            + "đang\\s+(?:bán|hiển\\s+thị|kinh\\s+doanh)|tìm\\s+thấy|khớp|lọc\\s+được|gồm|bao\\s+gồm)"
            + "(?:\\s+(?:tất\\s+cả|tổng\\s+cộng|khoảng|tầm|hơn|gần|đúng|lại|thêm|đến|tới|được|ít\\s+nhất|tối\\s+đa|chỉ)){0,2}"
            + "[:*_\\s]*$",
            UNICODE_FLAGS);
    private static final Pattern COUNT_ASSERTION_AFTER = Pattern.compile(
            "^[^.!?\n;]{0,45}\\b(?:trong\\s+kho|tồn\\s+kho|còn\\s+hàng|sẵn\\s+hàng|đang\\s+(?:bán|hiển\\s+thị|kinh\\s+doanh)|"
            + "khớp|cuối\\s+cùng|duy\\s+nhất|(?:tại|của|ở)\\s+(?:shop|cửa\\s+hàng|laptopstore))\\b",
            UNICODE_FLAGS);

    private LaduxGuardrails() {}

    static boolean asksForSecrets(String normalizedQuery) {
        return SECRET_REQUEST.matcher(normalizedQuery).find();
    }

    static boolean asksForOwnOrder(String normalizedQuery) {
        return ORDER_LOOKUP.matcher(normalizedQuery).find();
    }

    static boolean canUseAnswer(String answer, LaduxToolSession tools, boolean selectedFactsAvailable,
                                CatalogOverview overview) {
        return rejectionReason(answer, tools, selectedFactsAvailable, overview).isEmpty();
    }

    static Optional<String> rejectionReason(String answer, LaduxToolSession tools, boolean selectedFactsAvailable,
                                            CatalogOverview overview) {
        if (answer == null || answer.isBlank() || answer.length() > MAX_ANSWER_LENGTH) {
            return Optional.of("BLANK_OR_TOO_LONG");
        }
        if (!ORDER_CODE.matcher(answer).results().allMatch(match -> tools.verifiedOrderCode(match.group()))) {
            return Optional.of("UNVERIFIED_ORDER_CODE");
        }
        boolean hasPriceEvidence = selectedFactsAvailable
                || tools.readAny("searchProducts", "getProductDetail", "semanticSearchProducts",
                "getMyOrders", "getMyOrderDetail", "getAvailablePromotions");
        if (!hasPriceEvidence && PRICE.matcher(answer).results().anyMatch(match -> !isClarifyingBudgetMention(answer, match))) {
            return Optional.of("UNVERIFIED_PRICE");
        }
        boolean hasCountEvidence = selectedFactsAvailable
                || tools.readAny("searchProducts", "getProductDetail", "semanticSearchProducts",
                "getMyOrders", "getMyOrderDetail");
        if (!hasCountEvidence && QUANTITY.matcher(answer).results()
                .filter(match -> isCatalogCountAssertion(answer, match))
                .anyMatch(match -> !supportsCount(match.group(1), match.group(2), overview))) {
            return Optional.of("UNVERIFIED_QUANTITY");
        }
        return Optional.empty();
    }

    private static boolean isClarifyingBudgetMention(String answer, MatchResult match) {
        if (!"triệu".equals(match.group(2).toLowerCase(Locale.ROOT))
                || !ROUND_MILLIONS.matcher(match.group(1)).matches()) {
            return false;
        }
        int lineStart = lineStart(answer, match.start());
        int lineEnd = lineEnd(answer, match.end());
        String line = answer.substring(lineStart, lineEnd);
        if (PRICE_ASSERTION_CUE.matcher(line).find()) {
            return false;
        }
        String beforeOnLine = answer.substring(lineStart, match.start());
        String afterOnLine = answer.substring(match.end(), lineEnd);
        boolean isBracket = BUDGET_BRACKET_BEFORE.matcher(beforeOnLine).find()
                || BUDGET_BRACKET_AFTER.matcher(afterOnLine).find();

        if (BUDGET_INQUIRY_CUE.matcher(line).find()) {
            return isBracket
                    || BUDGET_EXAMPLE_OR_QUESTION_CUE.matcher(line).find()
                    || BUDGET_ALTERNATIVES_QUESTION.matcher(line).find();
        }
        if (isBracket && BUDGET_OPTION_LINE.matcher(line).find()) {
            String parentHeader = findParentBudgetPromptLine(answer, lineStart);
            return parentHeader != null
                    && !PRICE_ASSERTION_CUE.matcher(parentHeader).find()
                    && BUDGET_INQUIRY_CUE.matcher(parentHeader).find();
        }
        return false;
    }

    private static String findParentBudgetPromptLine(String answer, int currentLineStart) {
        int cursor = currentLineStart;
        boolean skippedBlank = false;
        for (int step = 0; step < MAX_BUDGET_OPTION_LOOKBACK_LINES && cursor > 0; step++) {
            int prevEnd = cursor - 1;
            if (prevEnd > 0 && answer.charAt(prevEnd - 1) == '\r') {
                prevEnd--;
            }
            int prevStart = lineStart(answer, prevEnd);
            String prevLine = answer.substring(prevStart, prevEnd);
            if (prevLine.isBlank()) {
                if (skippedBlank) {
                    return null;
                }
                skippedBlank = true;
                cursor = prevStart;
                continue;
            }
            if (BUDGET_INQUIRY_CUE.matcher(prevLine).find() || !BUDGET_OPTION_LINE.matcher(prevLine).find()) {
                return prevLine;
            }
            cursor = prevStart;
        }
        return null;
    }

    private static boolean isCatalogCountAssertion(String answer, MatchResult match) {
        int lineStart = lineStart(answer, match.start());
        int lineEnd = lineEnd(answer, match.end());
        String before = answer.substring(lineStart, match.start());
        String after = answer.substring(match.end(), lineEnd);
        return COUNT_ASSERTION_BEFORE.matcher(before).find()
                || COUNT_ASSERTION_AFTER.matcher(after).find();
    }

    private static int lineStart(String text, int index) {
        int newline = text.lastIndexOf('\n', Math.max(0, index - 1));
        return newline < 0 ? 0 : newline + 1;
    }

    private static int lineEnd(String text, int index) {
        int newline = text.indexOf('\n', index);
        if (newline < 0) {
            return text.length();
        }
        return newline > 0 && text.charAt(newline - 1) == '\r' ? newline - 1 : newline;
    }

    private static boolean supportsCount(String raw, String unit, CatalogOverview overview) {
        if (overview == null) {
            return false;
        }
        String value = raw.replace(".", "").replace(",", "");
        return switch (unit.toLowerCase(Locale.ROOT)) {
            case "mẫu" -> value.equals(Long.toString(overview.activeProducts()))
                    || value.equals(Long.toString(overview.inStockProducts()));
            case "cấu hình" -> value.equals(Long.toString(overview.activeVariants()));
            default -> value.equals(Long.toString(overview.inStockUnits()));
        };
    }
}
