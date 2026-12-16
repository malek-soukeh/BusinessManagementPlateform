package com.businessmanagementplateform.backend.enums;

/**
 * Life of a quote: DRAFT → SENT → ACCEPTED or REJECTED; DRAFT and SENT become EXPIRED after their
 * validity date; SENT or ACCEPTED becomes CONVERTED when it is turned into an order.
 */
public enum QuoteStatus {
    DRAFT,
    SENT,
    ACCEPTED,
    REJECTED,
    EXPIRED,
    CONVERTED
}
