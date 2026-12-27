package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.entity.Delivery;
import com.businessmanagementplateform.backend.entity.Order;
import com.businessmanagementplateform.backend.enums.OrderStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class DeliveryRulesTest {

    private static final Instant FAILED = Instant.parse("2026-12-20T08:00:00Z");

    private static Delivery failed(OrderStatus status, Instant failedAt) {
        return Delivery.builder().order(Order.builder().status(status).build()).failedAt(failedAt).build();
    }

    @Test
    void anOrderWaitsTheDelayAfterItsFailedDelivery() {
        DeliveryRules rules = new DeliveryRules(24);

        assertThat(rules.autoCancelAt(failed(OrderStatus.CONFIRMED, FAILED))).isEqualTo(Instant.parse("2026-12-21T08:00:00Z"));
        assertThat(rules.failedBefore(Instant.parse("2026-12-21T08:00:00Z"))).isEqualTo(FAILED);
        assertThat(rules.autoCancelAt(failed(OrderStatus.CONFIRMED, null))).isNull();
        assertThat(rules.autoCancelAt(failed(OrderStatus.SHIPPED, FAILED))).isNull();
    }

    @Test
    void zeroTurnsTheCancellationOff() {
        DeliveryRules rules = new DeliveryRules(0);

        assertThat(rules.cancelsFailedOrders()).isFalse();
        assertThat(rules.autoCancelAt(failed(OrderStatus.CONFIRMED, FAILED))).isNull();
    }
}
