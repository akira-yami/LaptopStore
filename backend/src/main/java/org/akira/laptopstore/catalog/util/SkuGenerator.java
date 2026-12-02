package org.akira.laptopstore.catalog.util;

import org.akira.laptopstore.catalog.entity.Product;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Bộ sinh mã SKU tự động chuẩn hóa theo hãng, tên máy, cấu hình và hậu tố chống trùng.
 */
public final class SkuGenerator {

    private static final String ALPHANUM = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private SkuGenerator() {
    }

    public static String generateUnique(
            Product product,
            String ram,
            String storage,
            Predicate<String> isTaken
    ) {
        String prefix = buildPrefix(product, ram, storage);
        for (int attempt = 0; attempt < 24; attempt++) {
            String candidate = prefix + "-" + randomCode(4);
            if (!isTaken.test(candidate)) {
                return candidate;
            }
        }
        String fallback = prefix + "-" + UUID.randomUUID().toString()
                .replace("-", "")
                .substring(0, 8)
                .toUpperCase(Locale.ROOT);
        return fallback;
    }

    static String buildPrefix(Product product, String ram, String storage) {
        List<String> parts = new ArrayList<>();

        String brandName = product != null && product.getBrand() != null ? product.getBrand().getName() : null;
        String brandToken = clampToken(brandName, 4);
        parts.add(brandToken.isEmpty() ? "LAP" : brandToken);

        String productName = product != null ? product.getName() : null;
        String modelToken = clampToken(productName, 6);
        parts.add(modelToken.isEmpty() ? "SPEC" : modelToken);

        String ramToken = normalizeMemoryToken(ram, 5);
        if (!ramToken.isEmpty()) {
            parts.add(ramToken);
        }

        String storageToken = normalizeMemoryToken(storage, 6);
        if (!storageToken.isEmpty()) {
            parts.add(storageToken);
        }

        return String.join("-", parts);
    }

    private static String normalizeMemoryToken(String raw, int maxLen) {
        if (!StringUtils.hasText(raw)) {
            return "";
        }
        String compact = toAsciiUpperAlnum(raw)
                .replace("NVME", "")
                .replace("PCIE", "")
                .replace("SSD", "")
                .replace("HDD", "")
                .replace("DDR5", "")
                .replace("DDR4", "")
                .replace("GB", "G")
                .replace("TB", "T");
        if (compact.length() > maxLen) {
            return compact.substring(0, maxLen);
        }
        return compact;
    }

    private static String clampToken(String raw, int maxLen) {
        String clean = toAsciiUpperAlnum(raw);
        return clean.length() > maxLen ? clean.substring(0, maxLen) : clean;
    }

    private static String toAsciiUpperAlnum(String raw) {
        if (!StringUtils.hasText(raw)) {
            return "";
        }
        String replaced = raw.replace('Đ', 'D').replace('đ', 'd');
        String normalized = Normalizer.normalize(replaced, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return normalized.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
    }

    private static String randomCode(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(ALPHANUM.charAt(RANDOM.nextInt(ALPHANUM.length())));
        }
        return sb.toString();
    }
}
