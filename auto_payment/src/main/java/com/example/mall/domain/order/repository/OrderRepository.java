package com.example.mall.domain.order.repository;

import com.example.mall.domain.order.entity.Order;
import com.example.mall.port.order.OrderStatus;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<Order, Long> {

    @EntityGraph(attributePaths = "items")
    Optional<Order> findByOrderNumber(String orderNumber);

    /** 상태 머신 전이를 원자적으로 수행한다. 영향 행 수 0이면 미존재 또는 전이 불가 상태. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Order o set o.status = :to where o.orderNumber = :orderNumber and o.status = :from")
    int transition(@Param("orderNumber") String orderNumber,
                   @Param("from") OrderStatus from,
                   @Param("to") OrderStatus to);
}
