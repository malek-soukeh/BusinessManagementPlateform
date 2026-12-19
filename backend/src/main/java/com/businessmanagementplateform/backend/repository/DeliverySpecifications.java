package com.businessmanagementplateform.backend.repository;

import com.businessmanagementplateform.backend.entity.Delivery;
import com.businessmanagementplateform.backend.enums.OrderStatus;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public final class DeliverySpecifications {

    private DeliverySpecifications() {
    }

    /** The deliveries whose order has one of these statuses; courierEmail restricts a courier to his own. */
    public static Specification<Delivery> search(Collection<OrderStatus> statuses, String courierEmail) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(root.get("order").get("status").in(statuses));
            if (courierEmail != null) {
                predicates.add(cb.equal(
                        cb.lower(root.get("courier").<String>get("email")), courierEmail.trim().toLowerCase()));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
