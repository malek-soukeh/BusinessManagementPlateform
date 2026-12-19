package com.businessmanagementplateform.backend.repository;

import com.businessmanagementplateform.backend.entity.Order;
import com.businessmanagementplateform.backend.entity.OrderItem;
import com.businessmanagementplateform.backend.enums.OrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepository extends JpaRepository<Order, Long>, JpaSpecificationExecutor<Order> {

    @Query(value = "SELECT nextval('order_number_seq')", nativeQuery = true)
    Long nextOrderSequence();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from CustomerOrder o where o.id = :id")
    Optional<Order> findByIdForUpdate(@Param("id") Long id);

    Optional<Order> findByClientRequestId(UUID clientRequestId);

    /** The lines of several orders with their products, in one query. */
    @Query("select i from OrderItem i join fetch i.product where i.order.id in :orderIds order by i.id")
    List<OrderItem> findItems(@Param("orderIds") Collection<Long> orderIds);

    long countByStatus(OrderStatus status);

    long countByStatusAndCreatedByEmailIgnoreCase(OrderStatus status, String email);

    @Override
    @EntityGraph(attributePaths = {"customer", "createdBy"})
    Page<Order> findAll(Specification<Order> spec, Pageable pageable);
}