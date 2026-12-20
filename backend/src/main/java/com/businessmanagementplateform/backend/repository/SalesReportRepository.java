package com.businessmanagementplateform.backend.repository;

import com.businessmanagementplateform.backend.dto.CustomerSalesResponse;
import com.businessmanagementplateform.backend.dto.DailySalesRow;
import com.businessmanagementplateform.backend.dto.ProductSalesResponse;
import com.businessmanagementplateform.backend.entity.Invoice;
import com.businessmanagementplateform.backend.entity.Product;
import com.businessmanagementplateform.backend.enums.InvoiceStatus;
import com.businessmanagementplateform.backend.enums.ProductStatus;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

/**
 * Read-only aggregation queries for the reports. The "Invoice" repository is only the anchor of the
 * interface: no CRUD method is exposed, every method below is an explicit query.
 */
public interface SalesReportRepository extends Repository<Invoice, Long> {

    /** Issued invoices grouped by issue date. */
    @Query("""
            select new com.businessmanagementplateform.backend.dto.DailySalesRow(i.issueDate, count(i), sum(i.totalAmount - i.creditedAmount))
            from Invoice i
            where i.status in :statuses and i.issueDate between :from and :to
            group by i.issueDate
            """)
    List<DailySalesRow> dailySales(@Param("statuses") Collection<InvoiceStatus> statuses,
                                   @Param("from") LocalDate from,
                                   @Param("to") LocalDate to);

    /**
     * Quantity and amount before tax per product, for the order lines of the orders that have an
     * issued invoice in the period. The exists() avoids counting an order twice when it has several invoices.
     */
    @Query("""
            select new com.businessmanagementplateform.backend.dto.ProductSalesResponse(
                p.id, p.reference, p.name, sum(oi.quantity - oi.returnedQuantity),
                sum(oi.subtotal - oi.unitPrice * oi.returnedQuantity))
            from OrderItem oi
            join oi.product p
            join oi.order o
            where exists (
                select i.id from Invoice i
                where i.order = o and i.status in :statuses and i.issueDate between :from and :to)
            group by p.id, p.reference, p.name
            """)
    List<ProductSalesResponse> productSales(@Param("statuses") Collection<InvoiceStatus> statuses,
                                            @Param("from") LocalDate from,
                                            @Param("to") LocalDate to);

    /** Totals of the issued invoices per customer. */
    @Query("""
            select new com.businessmanagementplateform.backend.dto.CustomerSalesResponse(
                c.id, concat(c.firstName, ' ', c.lastName), c.company, count(i), sum(i.totalAmount - i.creditedAmount))
            from Invoice i
            join i.order o
            join o.customer c
            where i.status in :statuses and i.issueDate between :from and :to
            group by c.id, c.firstName, c.lastName, c.company
            """)
    List<CustomerSalesResponse> customerSales(@Param("statuses") Collection<InvoiceStatus> statuses,
                                              @Param("from") LocalDate from,
                                              @Param("to") LocalDate to);

    @Query("select p from Product p where p.status = :status order by p.name")
    List<Product> findAllByStatus(@Param("status") ProductStatus status);
}
