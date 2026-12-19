package com.businessmanagementplateform.backend.repository;

import com.businessmanagementplateform.backend.entity.Delivery;
import com.businessmanagementplateform.backend.entity.OrderItem;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DeliveryRepository extends JpaRepository<Delivery, Long>, JpaSpecificationExecutor<Delivery> {

    Optional<Delivery> findByOrderId(Long orderId);

    /** The order of a delivery, to lock the order before the delivery is read. */
    @Query("select d.order.id from Delivery d where d.id = :id")
    Optional<Long> findOrderId(@Param("id") Long id);

    @Override
    @EntityGraph(attributePaths = {"order", "order.customer", "courier"})
    Page<Delivery> findAll(Specification<Delivery> spec, Pageable pageable);

    /** The lines of several orders with their products, in one query. */
    @Query("select i from OrderItem i join fetch i.product where i.order.id in :orderIds order by i.id")
    List<OrderItem> findItems(@Param("orderIds") Collection<Long> orderIds);
}
