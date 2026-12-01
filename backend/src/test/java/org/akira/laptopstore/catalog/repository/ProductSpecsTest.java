package org.akira.laptopstore.catalog.repository;

import jakarta.persistence.criteria.*;
import org.akira.laptopstore.catalog.dto.request.ProductSearchCriteria;
import org.akira.laptopstore.catalog.entity.Product;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProductSpecsTest {

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void filterBy_supportsCommaSeparatedBrandsCategoriesAndRams() {
        ProductSearchCriteria criteria = new ProductSearchCriteria();
        criteria.setBrandName("Apple,ASUS");
        criteria.setCategoryName("Gaming,Đồ họa");
        criteria.setRam("16GB,32GB");
        criteria.setInStockOnly(true);
        criteria.setDiscountedOnly(true);

        Specification<Product> spec = ProductSpecs.filterBy(criteria);

        Root<Product> root = mock(Root.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);

        Join brandJoin = mock(Join.class);
        Join categoryJoin = mock(Join.class);
        Path brandNamePath = mock(Path.class);
        Path categoryNamePath = mock(Path.class);
        when(root.join("brand", JoinType.INNER)).thenReturn(brandJoin);
        when(root.join("category", JoinType.INNER)).thenReturn(categoryJoin);
        when(brandJoin.get("name")).thenReturn(brandNamePath);
        when(categoryJoin.get("name")).thenReturn(categoryNamePath);

        Expression lowerExpr = mock(Expression.class);
        when(cb.lower(any())).thenReturn(lowerExpr);
        CriteriaBuilder.In inExpr = mock(CriteriaBuilder.In.class);
        when(cb.in(any())).thenReturn(inExpr);

        Subquery variantSubquery = mock(Subquery.class);
        Root variantRoot = mock(Root.class);
        when(query.subquery(Integer.class)).thenReturn(variantSubquery);
        when(variantSubquery.from(any(Class.class))).thenReturn(variantRoot);
        when(variantRoot.get(anyString())).thenReturn(mock(Path.class));
        when(cb.function(anyString(), eq(String.class), any(), any(), any())).thenReturn(mock(Expression.class));
        when(cb.literal(any())).thenReturn(mock(Expression.class));
        when(cb.equal(any(), any())).thenReturn(mock(Predicate.class));
        when(cb.greaterThan(any(), any(Integer.class))).thenReturn(mock(Predicate.class));
        when(cb.isNotNull(any())).thenReturn(mock(Predicate.class));
        when(cb.lessThan(any(), any(Expression.class))).thenReturn(mock(Predicate.class));
        when(cb.like(any(), anyString())).thenReturn(mock(Predicate.class));
        when(cb.or(any(Predicate[].class))).thenReturn(mock(Predicate.class));
        when(cb.exists(variantSubquery)).thenReturn(mock(Predicate.class));
        when(cb.and(any(Predicate[].class))).thenReturn(mock(Predicate.class));

        Predicate result = spec.toPredicate(root, query, cb);

        assertNotNull(result);
        verify(inExpr).value("apple");
        verify(inExpr).value("asus");
        verify(inExpr).value("gaming");
        verify(inExpr).value("đồ họa");
        verify(cb).like(any(), eq("%16gb%"));
        verify(cb).like(any(), eq("%32gb%"));
    }
}
