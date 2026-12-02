package org.akira.laptopstore.order.repository;

import org.akira.laptopstore.order.entity.OrderItem;
import org.akira.laptopstore.order.entity.enums.OrderStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {

    List<OrderItem> findByOrderId(Long orderId);

    @Query("select oi.id from OrderItem oi where oi.productId = :productId")
    List<Long> findIdsByProductId(@Param("productId") Long productId);

    @Query("select oi.id from OrderItem oi where oi.order.userId = :userId")
    List<Long> findIdsByUserId(@Param("userId") Long userId);

    @Query("select oi from OrderItem oi join fetch oi.order where oi.id in :ids")
    List<OrderItem> findAllWithOrderByIdIn(@Param("ids") Collection<Long> ids);

    @Query("select oi.order.id, coalesce(sum(oi.quantity), 0) from OrderItem oi where oi.order.id in :orderIds group by oi.order.id")
    List<Object[]> sumQuantitiesByOrderIds(@Param("orderIds") Collection<Long> orderIds);

    @Query("""
            select oi.productId, max(oi.productName), coalesce(sum(oi.quantity), 0), coalesce(sum(oi.unitPrice * oi.quantity), 0)
            from OrderItem oi
            where oi.order.status = :status
            group by oi.productId
            order by sum(oi.quantity) desc, oi.productId asc
            """)
    List<Object[]> findTopSellingProductsByOrderStatus(@Param("status") OrderStatus status, Pageable pageable);
}
