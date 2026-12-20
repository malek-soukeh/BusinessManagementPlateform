package com.businessmanagementplateform.backend.enums;

/** When the invoice of an order is created by itself (app.invoice.automatic). */
public enum InvoiceAutomation {
    /** Never: a manager creates it. */
    OFF,
    CONFIRMED,
    DELIVERED
}
