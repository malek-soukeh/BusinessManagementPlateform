package com.businessmanagementplateform.backend.repository;

import com.businessmanagementplateform.backend.entity.PaymentReminder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface PaymentReminderRepository extends JpaRepository<PaymentReminder, Long> {

    /** History of an invoice, latest first. */
    List<PaymentReminder> findByInvoiceIdOrderBySentAtDescIdDesc(Long invoiceId);

    /** Highest level actually received by the customer for this invoice, or null when none was. */
    @Query("select max(r.level) from PaymentReminder r "
            + "where r.invoice.id = :invoiceId and r.status = com.businessmanagementplateform.backend.enums.ReminderStatus.SENT")
    Integer maxSentLevel(@Param("invoiceId") Long invoiceId);
}
