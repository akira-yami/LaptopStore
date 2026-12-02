package org.akira.laptopstore.catalog.repository;

import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.akira.laptopstore.catalog.dto.request.ProductSearchCriteria;
import org.akira.laptopstore.catalog.entity.Product;
import org.akira.laptopstore.catalog.entity.ProductVariant;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

public class ProductSpecs {
    public static Specification<Product> filterBy(ProductSearchCriteria criteria) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            // Storefront công khai luôn chỉ thấy sản phẩm business-status ACTIVE,
            // kể cả khi client không truyền status (HomeUser/ProductListPage gọi search
            // không kèm status).
            predicates.add(cb.equal(root.get("status"), "ACTIVE"));

            // 1. Lọc theo Keyword (Dùng EXISTS Subquery cho SKU để tránh duplicate)
            if (StringUtils.hasText(criteria.getKeyword())) {
                String pattern = "%" + criteria.getKeyword().trim().toLowerCase(Locale.ROOT) + "%";
                Predicate nameMatch = cb.like(cb.lower(root.get("name")), pattern);

                Subquery<Integer> skuSubquery = query.subquery(Integer.class);
                Root<ProductVariant> skuVariant = skuSubquery.from(ProductVariant.class);
                skuSubquery.select(cb.literal(1));
                skuSubquery.where(
                        cb.equal(skuVariant.get("product"), root),
                        cb.like(cb.lower(skuVariant.get("sku")), pattern));
                Predicate skuMatch = cb.exists(skuSubquery);

                predicates.add(cb.or(nameMatch, skuMatch));
            }

            // 2. Lọc theo Brand & Category (hỗ trợ chọn nhiều giá trị cùng lúc)
            List<String> brands = mergeValues(criteria.getBrandName(), criteria.getBrandNames());
            if (!brands.isEmpty()) {
                Expression<String> brandLower = cb.lower(root.join("brand", JoinType.INNER).get("name"));
                predicates.add(inIgnoreCase(cb, brandLower, brands));
            }

            List<String> categories = mergeValues(criteria.getCategoryName(), criteria.getCategoryNames());
            if (!categories.isEmpty()) {
                Expression<String> categoryLower = cb.lower(root.join("category", JoinType.INNER).get("name"));
                predicates.add(inIgnoreCase(cb, categoryLower, categories));
            }

            // 3. Lọc theo Variant: Giá, RAM, Storage, Tồn kho, Đang giảm giá
            List<String> rams = mergeValues(criteria.getRam(), criteria.getRams());
            List<String> storages = mergeValues(criteria.getStorage(), criteria.getStorages());
            boolean hasVariantFilters = criteria.getMinPrice() != null
                    || criteria.getMaxPrice() != null
                    || !rams.isEmpty()
                    || !storages.isEmpty()
                    || criteria.isInStockOnly()
                    || criteria.isDiscountedOnly();

            if (hasVariantFilters) {
                Subquery<Integer> variantSubquery = query.subquery(Integer.class);
                Root<ProductVariant> variantRoot = variantSubquery.from(ProductVariant.class);
                variantSubquery.select(cb.literal(1));

                List<Predicate> variantPredicates = new ArrayList<>();
                variantPredicates.add(cb.equal(variantRoot.get("product"), root));
                // Luôn ràng buộc biến thể trong subquery về trạng thái ACTIVE cho tìm kiếm công
                // khai.
                variantPredicates.add(cb.equal(variantRoot.get("status"), "ACTIVE"));

                // Điều kiện Giá (ưu tiên giá khuyến mãi nếu có)
                Expression<BigDecimal> effectivePrice = cb.coalesce(variantRoot.get("discountPrice"),
                        variantRoot.get("price"));
                if (criteria.getMinPrice() != null) {
                    variantPredicates.add(cb.greaterThanOrEqualTo(effectivePrice, criteria.getMinPrice()));
                }
                if (criteria.getMaxPrice() != null) {
                    variantPredicates.add(cb.lessThanOrEqualTo(effectivePrice, criteria.getMaxPrice()));
                }

                // Điều kiện RAM (OR giữa các mức RAM được chọn)
                if (!rams.isEmpty()) {
                    Expression<String> ramDb = normalizeSpecText(cb, variantRoot.get("ram"));
                    List<Predicate> ramPredicates = rams.stream()
                            .map(r -> cb.like(ramDb, "%" + normalizeToken(r) + "%"))
                            .toList();
                    variantPredicates.add(cb.or(ramPredicates.toArray(new Predicate[0])));
                }

                // Điều kiện Storage (OR giữa các mức SSD được chọn)
                if (!storages.isEmpty()) {
                    Expression<String> storageDb = normalizeSpecText(cb, variantRoot.get("storage"));
                    List<Predicate> storagePredicates = storages.stream()
                            .map(s -> cb.like(storageDb, "%" + normalizeToken(s) + "%"))
                            .toList();
                    variantPredicates.add(cb.or(storagePredicates.toArray(new Predicate[0])));
                }

                if (criteria.isInStockOnly()) {
                    variantPredicates.add(cb.equal(variantRoot.get("active"), true));
                    variantPredicates.add(cb.equal(variantRoot.get("status"), "ACTIVE"));
                    variantPredicates.add(cb.greaterThan(variantRoot.get("quantity"), 0));
                    variantPredicates.add(cb.gt(effectivePrice, BigDecimal.ZERO));
                }

                if (criteria.isDiscountedOnly()) {
                    variantPredicates.add(cb.isNotNull(variantRoot.get("discountPrice")));
                    variantPredicates.add(cb.greaterThan(variantRoot.get("discountPrice"), BigDecimal.ZERO));
                    variantPredicates.add(cb.lessThan(variantRoot.get("discountPrice"), variantRoot.get("price")));
                }

                variantSubquery.where(variantPredicates.toArray(new Predicate[0]));
                predicates.add(cb.exists(variantSubquery));
            }

            // 5. SORT THEO PRICE BẰNG SUBQUERY (ưu tiên giá khuyến mãi nếu có)
            if (StringUtils.hasText(criteria.getSortPriceDirection()) && !Long.class.equals(query.getResultType())) {
                Subquery<BigDecimal> minPriceSubquery = query.subquery(BigDecimal.class);
                Root<ProductVariant> sortVariant = minPriceSubquery.from(ProductVariant.class);
                Expression<BigDecimal> sortEffectivePrice = cb.coalesce(sortVariant.get("discountPrice"),
                        sortVariant.get("price"));
                minPriceSubquery.select(cb.min(sortEffectivePrice));
                minPriceSubquery.where(cb.equal(sortVariant.get("product"), root));

                if ("asc".equalsIgnoreCase(criteria.getSortPriceDirection())) {
                    query.orderBy(cb.asc(minPriceSubquery), cb.asc(root.get("id")));
                } else if ("desc".equalsIgnoreCase(criteria.getSortPriceDirection())) {
                    query.orderBy(cb.desc(minPriceSubquery), cb.asc(root.get("id")));
                }
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static List<String> mergeValues(String csv, List<String> list) {
        Set<String> values = new LinkedHashSet<>();
        if (StringUtils.hasText(csv)) {
            for (String part : csv.split(",")) {
                if (StringUtils.hasText(part)) {
                    values.add(part.trim());
                }
            }
        }
        if (list != null) {
            for (String item : list) {
                if (StringUtils.hasText(item)) {
                    values.add(item.trim());
                }
            }
        }
        return List.copyOf(values);
    }

    private static Predicate inIgnoreCase(CriteriaBuilder cb, Expression<String> expr, List<String> values) {
        CriteriaBuilder.In<String> in = cb.in(expr);
        for (String val : values) {
            in.value(val.toLowerCase(Locale.ROOT));
        }
        return in;
    }

    private static Expression<String> normalizeSpecText(CriteriaBuilder cb, Expression<String> field) {
        Expression<String> noSpaces = cb.function("REPLACE", String.class, cb.lower(field), cb.literal(" "),
                cb.literal(""));
        return cb.function("REPLACE", String.class, noSpaces, cb.literal("-"), cb.literal(""));
    }

    private static String normalizeToken(String raw) {
        return raw.toLowerCase(Locale.ROOT).replace(" ", "").replace("-", "");
    }
}
