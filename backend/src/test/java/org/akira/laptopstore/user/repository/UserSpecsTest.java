package org.akira.laptopstore.user.repository;

import jakarta.persistence.criteria.*;
import org.akira.laptopstore.user.entity.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.domain.Specification;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class UserSpecsTest {

    @Test
    @DisplayName("filterBy với mọi tham số null không sinh hàm LOWER/LIKE để tránh lỗi kiểu bytea trên PostgreSQL")
    @SuppressWarnings("unchecked")
    void filterBy_allNull_doesNotInvokeLowerOrLike() {
        Specification<User> spec = UserSpecs.filterBy(null, null, null);

        Root<User> root = mock(Root.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        when(cb.and(any(Predicate[].class))).thenReturn(mock(Predicate.class));

        Predicate predicate = spec.toPredicate(root, query, cb);

        assertNotNull(predicate);
        verify(cb, never()).lower(any());
        verify(cb, never()).like(any(), anyString());
        verify(root, never()).join(anyString(), any(JoinType.class));
    }

    @Test
    @DisplayName("filterBy với keyword/status/role tìm theo email, username, fullName, phone và lọc DISTINCT theo role")
    @SuppressWarnings({"unchecked", "rawtypes"})
    void filterBy_withKeywordStatusRole_buildsAllPredicates() {
        Specification<User> spec = UserSpecs.filterBy("0909", "ACTIVE", "ROLE_STAFF");

        Root<User> root = mock(Root.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);

        when(root.get(anyString())).thenReturn(mock(Path.class));
        Join roleJoin = mock(Join.class);
        when(root.join("roles", JoinType.LEFT)).thenReturn(roleJoin);
        when(roleJoin.get("name")).thenReturn(mock(Path.class));
        when(cb.coalesce(any(Expression.class), eq(""))).thenReturn(mock(Expression.class));
        when(cb.lower(any())).thenReturn(mock(Expression.class));
        when(cb.like(any(), anyString())).thenReturn(mock(Predicate.class));
        when(cb.equal(any(), any())).thenReturn(mock(Predicate.class));
        when(cb.or(any(Predicate[].class))).thenReturn(mock(Predicate.class));
        when(cb.and(any(Predicate[].class))).thenReturn(mock(Predicate.class));

        Predicate predicate = spec.toPredicate(root, query, cb);

        assertNotNull(predicate);
        verify(query).distinct(true);
        verify(root).get("email");
        verify(root).get("username");
        verify(root).get("fullName");
        verify(root).get("phone");
        verify(cb, times(4)).like(any(), eq("%0909%"));
        verify(cb).equal(any(), eq("ACTIVE"));
        verify(cb).equal(any(), eq("ROLE_STAFF"));
    }
}
