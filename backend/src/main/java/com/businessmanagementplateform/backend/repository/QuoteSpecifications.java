package com.businessmanagementplateform.backend.repository;

import com.businessmanagementplateform.backend.entity.Quote;
import com.businessmanagementplateform.backend.enums.QuoteStatus;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

public final class QuoteSpecifications {

    private QuoteSpecifications() {
    }

    /** Filters of GET /api/quotes; ownerEmail restricts an employee to his own quotes. */
    public static Specification<Quote> search(String q, QuoteStatus status, Long customerId, String ownerEmail) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (customerId != null) {
                predicates.add(cb.equal(root.get("customer").get("id"), customerId));
            }
            if (ownerEmail != null) {
                predicates.add(cb.equal(
                        cb.lower(root.get("createdBy").<String>get("email")),
                        ownerEmail.trim().toLowerCase()));
            }
            if (q != null && !q.isBlank()) {
                String pattern = "%" + q.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.<String>get("quoteNumber")), pattern),
                        cb.like(cb.lower(root.get("customer").<String>get("company")), pattern),
                        cb.like(cb.lower(root.get("customer").<String>get("lastName")), pattern)));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
