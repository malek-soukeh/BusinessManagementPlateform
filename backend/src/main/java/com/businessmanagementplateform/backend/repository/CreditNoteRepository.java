package com.businessmanagementplateform.backend.repository;

import com.businessmanagementplateform.backend.entity.CreditNote;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface CreditNoteRepository extends JpaRepository<CreditNote, Long> {

    @Query(value = "SELECT nextval('credit_note_number_seq')", nativeQuery = true)
    Long nextSequence();

    List<CreditNote> findByInvoiceIdOrderByIdDesc(Long invoiceId);

    Optional<CreditNote> findByIdAndInvoiceId(Long id, Long invoiceId);
}
