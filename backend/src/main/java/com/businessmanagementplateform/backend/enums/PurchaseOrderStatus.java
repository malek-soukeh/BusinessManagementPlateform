package com.businessmanagementplateform.backend.enums;

/** Life of a purchase order: draft, sent to the supplier, received in part or in full; closed when the rest will not come. */
public enum PurchaseOrderStatus {
    DRAFT,
    SENT,
    PARTIALLY_RECEIVED,
    RECEIVED,
    CLOSED,
    CANCELLED
}
