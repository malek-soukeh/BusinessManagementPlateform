package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.entity.Delivery;
import com.businessmanagementplateform.backend.enums.OrderStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * How long an order whose delivery failed waits to be planned again before it is cancelled by itself
 * (app.delivery.failure-cancel-hours; 0 turns the automatic cancellation off).
 */
@Component
public class DeliveryRules {

    private final int cancelAfterHours;

    public DeliveryRules(@Value("${app.delivery.failure-cancel-hours:24}") int cancelAfterHours) {
        this.cancelAfterHours = Math.max(cancelAfterHours, 0);
    }

    public boolean cancelsFailedOrders() {
        return cancelAfterHours > 0;
    }

    /** A delivery that failed before this moment has waited long enough. */
    public Instant failedBefore(Instant now) {
        return now.minus(Duration.ofHours(cancelAfterHours));
    }

    /** When the order of this failed delivery will be cancelled; null when nothing is planned. */
    public Instant autoCancelAt(Delivery delivery) {
        if (!cancelsFailedOrders() || delivery.getFailedAt() == null
                || delivery.getOrder().getStatus() != OrderStatus.CONFIRMED) {
            return null;
        }
        return delivery.getFailedAt().plus(Duration.ofHours(cancelAfterHours));
    }
}
