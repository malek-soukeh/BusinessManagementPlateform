package com.businessmanagementplateform.backend.event;

/** The goods of an order could not be delivered: published inside the transaction, handled once it is committed. */
public record DeliveryFailedEvent(Long orderId) {
}
