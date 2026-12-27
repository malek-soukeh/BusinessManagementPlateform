package com.businessmanagementplateform.backend.enums;

/** Life of a purchase order: draft, sent to the supplier, received in part or in full; closed when the rest will not come. */
public enum PurchaseOrderStatus {
    DRAFT,
    SENT,
    PARTIALLY_RECEIVED,
    RECEIVED,
    CLOSED,
    CANCELLED;

    /** Sent and not fully received: the goods are still expected (D55). */
    public static final java.util.Set<PurchaseOrderStatus> EXPECTED = java.util.Set.of(SENT, PARTIALLY_RECEIVED);
}
