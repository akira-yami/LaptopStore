package org.akira.laptopstore.catalog.dto.request;

import lombok.Data;
import java.math.BigDecimal;
import java.util.List;

@Data
public class ProductSearchCriteria {
    // Tìm linh hoạt theo Tên sản phẩm HOẶC mã SKU (hỗ trợ giá trị đơn hoặc phân tách bằng dấu phẩy)
    private String keyword, brandName, categoryName, status, ram, storage, sortPriceDirection;
    private List<String> brandNames, categoryNames, rams, storages;
    // sortPriceDirection → Hứng hướng sort ("asc" hoặc "desc") từ Frontend
    private BigDecimal minPrice, maxPrice;
    private boolean inStockOnly;
    private boolean discountedOnly;
}
