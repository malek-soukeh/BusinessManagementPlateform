package com.businessmanagementplateform.backend.repository;

import com.businessmanagementplateform.backend.enums.PaymentMethod;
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

    /** The valid payments a user collected with these methods and did not hand over yet, oldest first. */
    @Query("select p from Payment p join fetch p.invoice i join fetch i.order o join fetch o.customer "
            + "where p.createdBy.id = :userId and p.handover is null and p.refundedAt is null and p.method in :methods "
            + "order by p.paymentDate, p.id")
    List<Payment> findNotHandedOver(@Param("userId") Long userId, @Param("methods") Collection<PaymentMethod> methods);

    /**
     * Sum of the payments of each of the given invoices, in one query (no query per invoice).
     * An invoice without payment is absent from the result.
     */
    @Query("select p.invoice.id as invoiceId, sum(p.amount) as paidAmount from Payment p "
            + "where p.invoice.id in :invoiceIds and p.refundedAt is null group by p.invoice.id")
    List<InvoicePaidAmount> sumAmountByInvoiceIds(@Param("invoiceIds") Collection<Long> invoiceIds);
}