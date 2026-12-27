package com.businessmanagementplateform.backend.event;

/** An order has just been delivered: published inside the transaction, handled once it is committed. */
public record OrderDeliveredEvent(Long orderId) {
}
