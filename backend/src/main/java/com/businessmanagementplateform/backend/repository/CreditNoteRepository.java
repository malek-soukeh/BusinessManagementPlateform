package com.businessmanagementplateform.backend.repository;

import com.businessmanagementplateform.backend.enums.PaymentMethod;
import org.springframework.data.repository.query.Param;
import java.util.Collection;
import com.businessmanagementplateform.backend.entity.CreditNote;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface CreditNoteRepository extends JpaRepository<CreditNote, Long> {

    @Query(value = "SELECT nextval('credit_note_number_seq')", nativeQuery = true)
    Long nextSequence();

    List<CreditNote> findByInvoiceIdOrderByIdDesc(Long invoiceId);

    /** The refunds a user gave with these methods and did not account for in a handover yet, oldest first. */
    @Query("select c from CreditNote c join fetch c.invoice i join fetch i.order o join fetch o.customer "
            + "where c.createdBy.id = :userId and c.handover is null and c.refundAmount > 0 and c.refundMethod in :methods "
            + "order by c.createdAt, c.id")
    List<CreditNote> findRefundsNotHandedOver(@Param("userId") Long userId,
                                              @Param("methods") Collection<PaymentMethod> methods);

    Optional<CreditNote> findByIdAndInvoiceId(Long id, Long invoiceId);
}
