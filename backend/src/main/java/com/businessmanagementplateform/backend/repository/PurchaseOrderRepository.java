package com.businessmanagementplateform.backend.repository;

import com.businessmanagementplateform.backend.entity.PurchaseOrder;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.time.LocalDate;
import com.businessmanagementplateform.backend.enums.PurchaseOrderStatus;
import java.util.Optional;

public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, Long>, JpaSpecificationExecutor<PurchaseOrder> {

    @Query(value = "SELECT nextval('purchase_order_number_seq')", nativeQuery = true)
    Long nextPurchaseOrderSequence();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PurchaseOrder p where p.id = :id")
    Optional<PurchaseOrder> findByIdForUpdate(@Param("id") Long id);

    /** Units ordered from the suppliers and not received yet, by product: sent or partly received orders (D55). */
    @Query("select i.product.id as productId, sum(i.quantity - i.receivedQuantity) as quantity from PurchaseOrderItem i "
            + "where i.purchaseOrder.status in :statuses group by i.product.id")
    List<ProductQuantityRow> incomingQuantities(@Param("statuses") Collection<PurchaseOrderStatus> statuses);

    /** Orders still expected whose delivery date is past (D55). */
    long countByStatusInAndExpectedDateBefore(Collection<PurchaseOrderStatus> statuses, LocalDate date);
}
