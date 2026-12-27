package com.businessmanagementplateform.backend.repository;

import com.businessmanagementplateform.backend.entity.Quote;
import com.businessmanagementplateform.backend.enums.QuoteStatus;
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

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface QuoteRepository extends JpaRepository<Quote, Long>, JpaSpecificationExecutor<Quote> {

    @Query(value = "SELECT nextval('quote_number_seq')", nativeQuery = true)
    Long nextQuoteSequence();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select q from Quote q where q.id = :id")
    Optional<Quote> findByIdForUpdate(@Param("id") Long id);

    @Override
    @EntityGraph(attributePaths = {"customer", "createdBy", "order"})
    Page<Quote> findAll(Specification<Quote> spec, Pageable pageable);

    /** The quotes still open whose validity date is past (to be flagged EXPIRED). */
    List<Quote> findByStatusInAndValidUntilBefore(Collection<QuoteStatus> statuses, LocalDate date);

    long countByStatus(QuoteStatus status);

    long countByStatusAndCreatedByEmailIgnoreCase(QuoteStatus status, String email);

    /** Quotes of the status whose validity ends between the two days, included (D55). */
    long countByStatusAndValidUntilBetween(QuoteStatus status, java.time.LocalDate from, java.time.LocalDate to);

    long countByStatusAndValidUntilBetweenAndCreatedByEmailIgnoreCase(QuoteStatus status, java.time.LocalDate from,
                                                                     java.time.LocalDate to, String email);
}
