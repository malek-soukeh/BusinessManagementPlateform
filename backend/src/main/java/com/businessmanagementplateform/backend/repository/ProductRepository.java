package com.businessmanagementplateform.backend.repository;

import com.businessmanagementplateform.backend.entity.Product;
import com.businessmanagementplateform.backend.enums.ProductStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductRepository
        extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {

    boolean existsByReference(String reference);

    boolean existsByReferenceAndIdNot(String reference, Long id);

    /** The categories that have active products, by name: the tabs of the cash register. */
    @Query("select distinct c.id as id, c.name as name from Product p join p.category c "
            + "where p.status = com.businessmanagementplateform.backend.enums.ProductStatus.ACTIVE order by c.name")
    List<Object[]> findSellableCategories();

    boolean existsByBarcode(String barcode);

    boolean existsByBarcodeAndIdNot(String barcode, Long id);

    Optional<Product> findByReference(String reference);

    boolean existsByCategoryId(Long categoryId);

    long countByStatus(ProductStatus status);

    /** Same rule as the lowStock filter of the product list: quantity at or under the minimum. */
    @Query("select count(p) from Product p where p.status = :status and p.quantity <= p.minimumStock")
    long countLowStock(@Param("status") ProductStatus status);

    /** The products of a status with their category (restock suggestions). */
    @Query("select p from Product p left join fetch p.category where p.status = :status")
    List<Product> findWithCategoryByStatus(@Param("status") ProductStatus status);

    /** Units promised to the pending orders, per product: they leave the stock at confirmation. */
    @Query("select i.product.id as productId, sum(i.quantity) as quantity from OrderItem i "
            + "where i.order.status = com.businessmanagementplateform.backend.enums.OrderStatus.PENDING "
            + "group by i.product.id")
    List<ProductQuantityRow> pendingOrderQuantities();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Product p where p.id in :ids order by p.id")
    List<Product> findAllByIdForUpdate(@Param("ids") Collection<Long> ids);
}