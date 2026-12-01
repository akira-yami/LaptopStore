package org.akira.laptopstore.catalog.seed;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

class DemoCatalogSeedValidationTest {

    private static final Pattern PRODUCT_ROW = Pattern.compile(
            "\\('([^']+)',\\s*'([^']+)',\\s*'([^']+)',\\s*'([^']*)',\\s*'([^']+)'");

    private static final Pattern VARIANT_ROW = Pattern.compile(
            "\\('([^']+)',\\s*'([A-Z0-9-]+)',\\s*'([^']+)',\\s*'([^']+)',\\s*'([^']+)',\\s*(\\d+),\\s*(NULL|\\d+),\\s*(\\d+)\\)");

    record SeedVariant(String productName, String sku, String ram, String storage, String color, long price, Long discountPrice, int quantity) {
        int ramGb() {
            Matcher m = Pattern.compile("(\\d+)").matcher(ram);
            if (!m.find()) throw new IllegalArgumentException("Invalid RAM: " + ram);
            return Integer.parseInt(m.group(1));
        }

        int storageGb() {
            Matcher m = Pattern.compile("(\\d+)\\s*(TB|GB)", Pattern.CASE_INSENSITIVE).matcher(storage);
            if (!m.find()) throw new IllegalArgumentException("Invalid storage: " + storage);
            int value = Integer.parseInt(m.group(1));
            return "TB".equalsIgnoreCase(m.group(2)) ? value * 1024 : value;
        }
    }

    private String readSeedSql() throws IOException {
        return new ClassPathResource("db/seed/R__seed_demo_catalog.sql")
                .getContentAsString(StandardCharsets.UTF_8);
    }

    private Set<String> parseProducts(String sql) {
        int start = sql.indexOf("INSERT INTO seed_product");
        int end = sql.indexOf("CREATE TEMP TABLE seed_variant");
        String block = sql.substring(start, end);
        Set<String> names = new HashSet<>();
        Matcher m = PRODUCT_ROW.matcher(block);
        while (m.find()) {
            names.add(m.group(1));
        }
        return names;
    }

    private List<SeedVariant> parseVariants(String sql) {
        int start = sql.indexOf("INSERT INTO seed_variant");
        int end = sql.indexOf("-- 1. Thương hiệu");
        String block = sql.substring(start, end);
        List<SeedVariant> variants = new ArrayList<>();
        Matcher m = VARIANT_ROW.matcher(block);
        while (m.find()) {
            String rawDiscount = m.group(7);
            Long discountPrice = "NULL".equalsIgnoreCase(rawDiscount) ? null : Long.parseLong(rawDiscount);
            variants.add(new SeedVariant(
                    m.group(1),
                    m.group(2),
                    m.group(3),
                    m.group(4),
                    m.group(5),
                    Long.parseLong(m.group(6)),
                    discountPrice,
                    Integer.parseInt(m.group(8))
            ));
        }
        return variants;
    }

    @Test
    @DisplayName("Mỗi sản phẩm demo có tối thiểu 3 biến thể cấu hình/màu sắc hợp lệ và không trùng SKU")
    void everySeedProductHasRichValidUniqueVariants() throws IOException {
        String sql = readSeedSql();
        Set<String> products = parseProducts(sql);
        List<SeedVariant> variants = parseVariants(sql);

        assertThat(products).hasSize(30);
        assertThat(variants).hasSizeGreaterThanOrEqualTo(90);

        Set<String> seenSkus = new HashSet<>();
        Map<String, List<SeedVariant>> byProduct = new LinkedHashMap<>();
        for (SeedVariant v : variants) {
            assertThat(products).contains(v.productName());
            assertThat(seenSkus.add(v.sku())).as("Duplicate SKU: " + v.sku()).isTrue();
            assertThat(v.price()).isBetween(8_000_000L, 80_000_000L);
            assertThat(v.price() % 10_000L).as("Price should end cleanly in 10k VND: " + v.sku()).isZero();
            if (v.discountPrice() != null) {
                assertThat(v.discountPrice())
                        .as("Discount price must be > 0 and < price for SKU: " + v.sku())
                        .isPositive()
                        .isLessThan(v.price());
            }
            assertThat(v.quantity()).isPositive();
            byProduct.computeIfAbsent(v.productName(), k -> new ArrayList<>()).add(v);
        }

        for (String product : products) {
            assertThat(byProduct.getOrDefault(product, List.of()))
                    .as("Product should have at least 3 variants: " + product)
                    .hasSizeGreaterThanOrEqualTo(3);
        }

        // Bảo toàn các SKU gốc quan trọng để không phá vỡ dữ liệu DB cũ
        assertThat(seenSkus).contains(
                "DEL-INS14-16-512", "DEL-LAT5440-16-512", "DEL-G15-16-512", "DEL-G15-32-1TB",
                "DEL-XPS15-16-1TB", "DEL-VOS14-8-512", "HP-PAV14-16-512", "HP-PB440-16-512",
                "HP-VIC16-16-512", "HP-ENVY16-16-1TB", "HP-15S-8-256", "LEN-E14G5-16-512",
                "LEN-SLIM5-16-512", "LEN-LOQ15-16-512", "LEN-LEG5-16-1TB", "LEN-LEG5-32-1TB",
                "LEN-YOGA7-16-1TB", "ASU-VIVO15-16-512", "ASU-ZEN14-16-1TB", "ASU-TUFA15-16-512",
                "ASU-ROGG16-16-512", "ASU-ROGG16-32-1TB", "ASU-PROART16-32-1TB", "ACE-ASP5-8-512",
                "ACE-SWGO14-16-512", "ACE-NITV15-16-512", "ACE-HELNEO16-16-1TB", "ACE-TMP2-16-512",
                "APL-MBA13M2-8-256", "APL-MBA13M2-16-512", "APL-MBA15M3-16-512",
                "APL-MBP14M3P-18-512", "APL-MBP16M3P-18-512", "APL-MBA13M3-16-256"
        );
    }

    @Test
    @DisplayName("Giá bán trong cùng sản phẩm tăng đơn điệu theo RAM/SSD và nhất quán giữa các màu")
    void intraProductPricingIsMonotonicAndConsistentAcrossColors() throws IOException {
        List<SeedVariant> variants = parseVariants(readSeedSql());
        Map<String, List<SeedVariant>> byProduct = new LinkedHashMap<>();
        for (SeedVariant v : variants) {
            byProduct.computeIfAbsent(v.productName(), k -> new ArrayList<>()).add(v);
        }

        for (var entry : byProduct.entrySet()) {
            List<SeedVariant> list = entry.getValue();
            for (SeedVariant a : list) {
                for (SeedVariant b : list) {
                    if (a.sku().equals(b.sku())) continue;
                    if (a.ramGb() == b.ramGb() && a.storageGb() == b.storageGb()) {
                        assertThat(a.price())
                                .as("Same RAM/SSD different color should have equal price: %s vs %s", a.sku(), b.sku())
                                .isEqualTo(b.price());
                    }
                    if (a.ramGb() == b.ramGb() && a.storageGb() < b.storageGb()) {
                        assertThat(a.price())
                                .as("Larger SSD must cost more: %s vs %s", a.sku(), b.sku())
                                .isLessThan(b.price());
                    }
                    if (a.storageGb() == b.storageGb() && a.ramGb() < b.ramGb()) {
                        assertThat(a.price())
                                .as("Larger RAM must cost more: %s vs %s", a.sku(), b.sku())
                                .isLessThan(b.price());
                    }
                }
            }
        }
    }

    @Test
    @DisplayName("Phân cấp giá giữa các dòng máy cùng hãng/phân khúc hợp lý theo thị trường Việt Nam")
    void crossProductTierPricingIsLogical() throws IOException {
        String sql = readSeedSql();
        List<SeedVariant> variants = parseVariants(sql);
        Map<String, Long> minPrice = new LinkedHashMap<>();
        for (SeedVariant v : variants) {
            minPrice.merge(v.productName(), v.price(), Math::min);
        }

        // Apple hierarchy: Air 13 M2 < Air 13 M3 < Air 15 M3 < Pro 14 M3 Pro < Pro 16 M3 Pro
        assertThat(minPrice.get("MacBook Air 13 M2")).isLessThan(minPrice.get("MacBook Air 13 M3"));
        assertThat(minPrice.get("MacBook Air 13 M3")).isLessThan(minPrice.get("MacBook Air 15 M3"));
        assertThat(minPrice.get("MacBook Air 15 M3")).isLessThan(minPrice.get("MacBook Pro 14 M3 Pro"));
        assertThat(minPrice.get("MacBook Pro 14 M3 Pro")).isLessThan(minPrice.get("MacBook Pro 16 M3 Pro"));

        // Office -> Business -> Creator hierarchy
        assertThat(minPrice.get("HP Laptop 15s")).isLessThan(minPrice.get("Dell Vostro 14 3430"));
        assertThat(minPrice.get("Dell Vostro 14 3430")).isLessThan(minPrice.get("Dell Inspiron 14 5430"));
        assertThat(minPrice.get("Dell Inspiron 14 5430")).isLessThan(minPrice.get("Dell Latitude 5440"));
        assertThat(minPrice.get("Dell Latitude 5440")).isLessThan(minPrice.get("Dell XPS 15 9530"));

        // Gaming hierarchy: entry RTX 4050 < RTX 4060 < Creator workstation
        assertThat(minPrice.get("Acer Nitro V 15")).isLessThan(minPrice.get("Dell G15 5530"));
        assertThat(minPrice.get("Dell G15 5530")).isLessThan(minPrice.get("ASUS ROG Strix G16"));
        assertThat(minPrice.get("ASUS ROG Strix G16")).isLessThan(minPrice.get("ASUS ProArt Studiobook 16"));

        // Script phải có bước cập nhật giá/cấu hình cho SKU đã tồn tại mà không ghi đè tồn kho
        assertThat(sql).contains("UPDATE product_variants");
    }
}
