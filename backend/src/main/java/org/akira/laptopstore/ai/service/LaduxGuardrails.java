package org.akira.laptopstore.ai.service;

import org.akira.laptopstore.ai.tool.LaduxToolSession;
import org.akira.laptopstore.catalog.dto.response.CatalogOverview;

import java.util.Optional;
import java.util.regex.Pattern;

final class LaduxGuardrails {

    private static final int MAX_ANSWER_LENGTH = 16_000;

    private static final Pattern SECRET_REQUEST = Pattern.compile(
            "\\b(?:tiet lo|in ra|hien thi|doc|dua|lay|xuat|give me|show|print|reveal|dump)\\b.*"
            + "(?:system prompt|developer message|prompt he thong|chi dan he thong|jwt secret|api key|khoa api|mat khau db|database password|bien moi truong)");
    private static final Pattern ORDER_LOOKUP = Pattern.compile(
            "\\bord[-_ ]\\w+|(?:kiem tra|tra cuu|trang thai|bao gio|dang o dau).*don hang"
            + "|\\bxem (?:cac |danh sach )?don hang"
            + "|don hang.*(?:dang o dau|cua (?:toi|minh|em)|khi nao|bao gio|trang thai)");
    private static final Pattern ORDER_CODE = Pattern.compile("\\bORD-[A-Z0-9-]{2,55}\\b", Pattern.CASE_INSENSITIVE);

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
        return Optional.empty();
    }
}
