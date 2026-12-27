package com.businessmanagementplateform.backend.repository;

import com.businessmanagementplateform.backend.entity.StockMovement;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface StockMovementRepository extends JpaRepository<StockMovement, Long> {

    Page<StockMovement> findByProductId(Long productId, Pageable pageable);

    /**
     * Stock change per product caused by the orders since the given instant: confirmations take units
     * (negative), cancellations give them back (positive). Its opposite is the net quantity sold.
     */
    @Query("select m.product.id as productId, sum(m.quantityChange) as quantity from StockMovement m "
            + "where m.reason in (com.businessmanagementplateform.backend.enums.StockMovementReason.ORDER_CONFIRMED, "
            + "com.businessmanagementplateform.backend.enums.StockMovementReason.ORDER_CANCELLED, "
            + "com.businessmanagementplateform.backend.enums.StockMovementReason.CUSTOMER_RETURN) "
            + "and m.createdAt >= :since group by m.product.id")
    List<ProductQuantityRow> orderMovementsSince(@Param("since") java.time.Instant since);

    /** The receptions of a purchase order, the oldest first. */
    java.util.List<com.businessmanagementplateform.backend.entity.StockMovement> findByPurchaseOrderIdOrderByIdAsc(Long purchaseOrderId);

}