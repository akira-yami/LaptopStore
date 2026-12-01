package org.akira.laptopstore.catalog.service;

import org.akira.laptopstore.catalog.dto.response.DiscoverySuggestionResponse;
import org.akira.laptopstore.catalog.dto.response.DiscoverySuggestionResponse.Mode;
import org.akira.laptopstore.catalog.dto.response.SuggestionProductResponse;
import org.akira.laptopstore.catalog.entity.Brand;
import org.akira.laptopstore.catalog.entity.Category;
import org.akira.laptopstore.catalog.entity.Product;
import org.akira.laptopstore.catalog.entity.ProductImage;
import org.akira.laptopstore.catalog.entity.ProductVariant;
import org.akira.laptopstore.catalog.repository.ProductDiscoveryRepository;
import org.akira.laptopstore.catalog.repository.ProductRepository;
import org.akira.laptopstore.catalog.service.impl.DiscoveryServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DiscoveryServiceImplTest {

    @Mock
    private ProductDiscoveryRepository discoveryRepository;

    @Mock
    private ProductRepository productRepository;

    private DiscoveryServiceImpl service() {
        return new DiscoveryServiceImpl(discoveryRepository, productRepository);
    }

    @Test
    @DisplayName("Từ khóa rỗng trả về BEST_SELLER giữ nguyên thứ tự xếp hạng từ DB khi có doanh số")
    void blankQueryReturnsBestSellersWhenSalesExist() {
        when(discoveryRepository.findBestSellerProductIds(30, 5)).thenReturn(List.of(2L, 1L));
        List<Product> products = List.of(product(1L, "Alpha"), product(2L, "Beta"));
        when(productRepository.findSummariesByIdIn(List.of(2L, 1L))).thenReturn(products);
        when(productRepository.findImagesByIdIn(List.of(2L, 1L))).thenReturn(products);

        DiscoverySuggestionResponse result = service().suggest("   ");

        assertThat(result.mode()).isEqualTo(Mode.BEST_SELLER);
        assertThat(result.products()).extracting(SuggestionProductResponse::productId).containsExactly(2L, 1L);
        assertThat(result.suggestedQueries()).isNotEmpty();
        verify(discoveryRepository).findBestSellerProductIds(30, 5);
    }

    @Test
    @DisplayName("Từ khóa rỗng fallback về FEATURED khi chưa có đơn hàng DELIVERED")
    void blankQueryFallsBackToFeaturedWhenNoSales() {
        when(discoveryRepository.findBestSellerProductIds(30, 5)).thenReturn(List.of());
        when(discoveryRepository.findFeaturedProductIds(5)).thenReturn(List.of(7L));
        List<Product> products = List.of(product(7L, "Gamma"));
        when(productRepository.findSummariesByIdIn(List.of(7L))).thenReturn(products);
        when(productRepository.findImagesByIdIn(List.of(7L))).thenReturn(products);

        DiscoverySuggestionResponse result = service().suggest(null);

        assertThat(result.mode()).isEqualTo(Mode.FEATURED);
        assertThat(result.products()).hasSize(1);
        assertThat(result.products().getFirst().productId()).isEqualTo(7L);
    }

    @Test
    @DisplayName("Chế độ tìm kiếm thoát wildcard LIKE (%, _, \\) và trả về Mode.SEARCH")
    void queryModeUsesSuggestionLookupWithEscapedWildcards() {
        when(discoveryRepository.findSuggestionProductIds(eq("50%_off"), anyString(), anyString(), anyInt()))
                .thenReturn(List.of(3L));
        List<Product> products = List.of(product(3L, "Delta"));
        when(productRepository.findSummariesByIdIn(List.of(3L))).thenReturn(products);
        when(productRepository.findImagesByIdIn(List.of(3L))).thenReturn(products);

        DiscoverySuggestionResponse result = service().suggest("50%_off");

        assertThat(result.mode()).isEqualTo(Mode.SEARCH);
        assertThat(result.suggestedQueries()).containsExactly("Delta");
        verify(discoveryRepository).findSuggestionProductIds("50%_off", "50\\%\\_off%", "%50\\%\\_off%", 5);
    }

    @Test
    @DisplayName("Chọn biến thể còn hàng có giá thấp nhất để hiển thị")
    void picksCheapestInStockActiveVariantForDisplay() {
        Product p = Product.builder()
                .id(10L).brand(brand()).category(category()).name("Multi").status("ACTIVE").active(true)
                .variants(new ArrayList<>()).images(new ArrayList<>()).build();
        p.getVariants().add(variant(101L, new BigDecimal("1000000"), 0, true));
        p.getVariants().add(variant(102L, new BigDecimal("3000000"), 5, true));
        p.getVariants().add(variant(103L, new BigDecimal("2000000"), 2, true));
        when(discoveryRepository.findBestSellerProductIds(30, 5)).thenReturn(List.of());
        when(discoveryRepository.findFeaturedProductIds(5)).thenReturn(List.of(10L));
        when(productRepository.findSummariesByIdIn(List.of(10L))).thenReturn(List.of(p));
        when(productRepository.findImagesByIdIn(List.of(10L))).thenReturn(List.of(p));

        SuggestionProductResponse suggestion = service().suggest("").products().getFirst();

        assertThat(suggestion.variantId()).isEqualTo(103L);
        assertThat(suggestion.price()).isEqualByComparingTo("2000000");
        assertThat(suggestion.available()).isTrue();
    }

    @Test
    @DisplayName("Bỏ qua gọi fetch chi tiết khi danh sách ID rỗng")
    void emptyResultSkipsDetailFetch() {
        when(discoveryRepository.findSuggestionProductIds(anyString(), anyString(), anyString(), anyInt()))
                .thenReturn(List.of());

        DiscoverySuggestionResponse result = service().suggest("zzz");

        assertThat(result.products()).isEmpty();
        verifyNoInteractions(productRepository);
    }

    private Product product(Long id, String name) {
        Product p = Product.builder()
                .id(id).brand(brand()).category(category()).name(name).status("ACTIVE").active(true)
                .variants(new ArrayList<>()).images(new ArrayList<>()).build();
        p.getVariants().add(variant(id + 100L, new BigDecimal("25000000"), 4, true));
        p.getImages().add(ProductImage.builder()
                .id(id).product(p).imageUrl("/uploads/products/" + id + ".jpg").isPrimary(true).build());
        return p;
    }

    private ProductVariant variant(Long id, BigDecimal price, int qty, boolean active) {
        return ProductVariant.builder()
                .id(id).sku("SKU-" + id).ram("16GB").storage("512GB SSD").color("Đen")
                .price(price).quantity(qty).status("ACTIVE").active(active).build();
    }

    private Brand brand() {
        return Brand.builder().id(1L).name("Lenovo").active(true).build();
    }

    private Category category() {
        return Category.builder().id(1L).name("Laptop").active(true).build();
    }
}
