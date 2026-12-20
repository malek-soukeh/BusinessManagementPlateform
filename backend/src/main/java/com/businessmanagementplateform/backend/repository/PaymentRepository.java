package com.businessmanagementplateform.backend.repository;

import com.businessmanagementplateform.backend.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    /** Sum of the payments of an invoice, or null when there is none. */
    @Query("select sum(p.amount) from Payment p where p.invoice.id = :invoiceId and p.refundedAt is null")
    BigDecimal sumAmountByInvoiceId(@Param("invoiceId") Long invoiceId);

    /** Sum of the payments received since the given instant, or null when there is none. */
    @Query("select sum(p.amount) from Payment p where p.paymentDate >= :from and p.refundedAt is null")
    BigDecimal sumAmountSince(@Param("from") java.time.Instant from);

    /** Sum of every payment, or null when there is none. */
    @Query("select sum(p.amount) from Payment p where p.refundedAt is null")
    BigDecimal sumAllAmounts();

    /** Money given back with credit notes, or null when there is none. */
    @Query("select sum(c.refundAmount) from CreditNote c")
    BigDecimal sumRefunds();

    @Query("select sum(c.refundAmount) from CreditNote c where c.createdAt >= :from")
    BigDecimal sumRefundsSince(@Param("from") java.time.Instant from);

    List<Payment> findByInvoiceIdIn(Collection<Long> invoiceIds);

    List<Payment> findByInvoiceIdOrderByPaymentDateDescIdDesc(Long invoiceId);

    /** The paid invoices of several customers, each with the date of its last payment (when it was settled). */
    @Query("select i.order.customer.id as customerId, i.dueDate as dueDate, max(p.paymentDate) as paidAt "
            + "from Payment p join p.invoice i "
            + "where i.status = com.businessmanagementplateform.backend.enums.InvoiceStatus.PAID "
            + "and p.refundedAt is null and i.order.customer.id in :customerIds "
            + "group by i.order.customer.id, i.id, i.dueDate")
    List<PaidInvoiceRow> findPaidInvoicesByCustomers(@Param("customerIds") Collection<Long> customerIds);

    /**
     * Sum of the payments of each of the given invoices, in one query (no query per invoice).
     * An invoice without payment is absent from the result.
     */
    @Query("select p.invoice.id as invoiceId, sum(p.amount) as paidAmount from Payment p "
            + "where p.invoice.id in :invoiceIds and p.refundedAt is null group by p.invoice.id")
    List<InvoicePaidAmount> sumAmountByInvoiceIds(@Param("invoiceIds") Collection<Long> invoiceIds);
}