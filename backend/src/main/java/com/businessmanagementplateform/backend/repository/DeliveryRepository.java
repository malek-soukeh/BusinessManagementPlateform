package com.businessmanagementplateform.backend.repository;

import com.businessmanagementplateform.backend.enums.OrderStatus;
import java.time.Instant;
import java.util.List;
import com.businessmanagementplateform.backend.entity.Delivery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface DeliveryRepository extends JpaRepository<Delivery, Long>, JpaSpecificationExecutor<Delivery> {

    Optional<Delivery> findByOrderId(Long orderId);

    /** The order of a delivery, to lock the order before the delivery is read. */
    @Query("select d.order.id from Delivery d where d.id = :id")
    Optional<Long> findOrderId(@Param("id") Long id);

    /** Deliveries that failed and whose order has the status: CONFIRMED means waiting to be planned again (D55). */
    @Query("select count(d) from Delivery d where d.failedAt is not null and d.order.status = :status")
    long countFailedWithOrderStatus(@Param("status") OrderStatus status);

    /** The orders, with the given status, whose delivery failed before the given moment. */
    @Query("select d.order.id from Delivery d where d.failedAt < :limit and d.order.status = :status order by d.id")
    List<Long> findOrderIdsFailedBefore(@Param("limit") Instant limit, @Param("status") OrderStatus status);

    @Override
    @EntityGraph(attributePaths = {"order", "order.customer", "courier"})
    Page<Delivery> findAll(Specification<Delivery> spec, Pageable pageable);
}
