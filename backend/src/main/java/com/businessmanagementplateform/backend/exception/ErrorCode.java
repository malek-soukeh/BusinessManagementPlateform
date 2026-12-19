package com.businessmanagementplateform.backend.exception;

/**
 * Stable, machine-readable identifier of an API error (field {@code code} of the JSON error).
 * The English {@code message} is meant for developers and may be reworded: clients rely on the code.
 * A code is never renamed once it is published.
 */
public enum ErrorCode {

    // ----- Generic -----
    VALIDATION_FAILED,
    MALFORMED_REQUEST,
    INVALID_PARAMETER,
    /** A sort on a property the resource does not have (e.g. {@code ?sort=foo}). */
    INVALID_SORT_PROPERTY,
    UNAUTHENTICATED,
    INVALID_CREDENTIALS,
    ACCESS_DENIED,
    RESOURCE_NOT_FOUND,
    /** A conflict that has no more specific code. */
    CONFLICT,
    CONCURRENT_MODIFICATION,
    DATA_INTEGRITY_VIOLATION,

    // ----- Customers, users, products -----
    EMAIL_ALREADY_USED,
    TAX_NUMBER_ALREADY_USED,
    REFERENCE_ALREADY_USED,
    CUSTOMER_INACTIVE,
    PRODUCT_INACTIVE,
    INSUFFICIENT_STOCK,

    // ----- Categories -----
    CATEGORY_NAME_ALREADY_USED,
    CATEGORY_HAS_SUBCATEGORIES,
    CATEGORY_USED_BY_PRODUCTS,
    CATEGORY_IN_USE,
    PARENT_CATEGORY_NOT_FOUND,
    CATEGORY_CYCLE,

    // ----- Orders -----
    DUPLICATE_ORDER_PRODUCT,
    ORDER_NOT_MODIFIABLE,
    INVALID_ORDER_TRANSITION,
    ORDER_HAS_ACTIVE_INVOICE,

    // ----- Deliveries -----
    /** Only a confirmed or shipped order can be given to a courier. */
    ORDER_NOT_DELIVERABLE,
    /** The user is not an active courier. */
    INVALID_COURIER,
    DELIVERY_ADDRESS_REQUIRED,

    // ----- Sales at the counter -----
    /** The total shown to the customer is not the one of the API (a price changed meanwhile). */
    SALE_TOTAL_CHANGED,
    CASH_RECEIVED_TOO_LOW,

    // ----- Quotes -----
    DUPLICATE_QUOTE_PRODUCT,
    /** Only a draft quote can be modified. */
    QUOTE_NOT_MODIFIABLE,
    INVALID_QUOTE_TRANSITION,
    /** Only a sent or accepted quote can be turned into an order. */
    QUOTE_NOT_CONVERTIBLE,
    /** The validity date of the quote is past. */
    QUOTE_EXPIRED,
    QUOTE_VALIDITY_BEFORE_ISSUE_DATE,

    // ----- Invoices and payments -----
    ORDER_NOT_INVOICEABLE,
    ORDER_ALREADY_INVOICED,
    DISCOUNT_EXCEEDS_TOTAL,
    DUE_DATE_BEFORE_ISSUE_DATE,
    INVOICE_NOT_CANCELLABLE,
    INVOICE_HAS_PAYMENTS,
    INVOICE_NOT_PAYABLE,
    PAYMENT_EXCEEDS_REMAINING,
    PAYMENT_BEFORE_INVOICE,

    // ----- Payment reminders -----
    /** Only an issued or overdue invoice with something left to pay can be reminded. */
    INVOICE_NOT_REMINDABLE,
    /** No mail server is configured: no e-mail can be sent. */
    MAIL_NOT_CONFIGURED,

    // ----- Users -----
    CANNOT_CHANGE_OWN_EMAIL,
    CANNOT_CHANGE_OWN_ROLE,
    CANNOT_DEACTIVATE_OWN_ACCOUNT,
    CANNOT_DELETE_OWN_ACCOUNT,
    USER_HAS_RECORDS,

    // ----- Password change -----
    INVALID_CURRENT_PASSWORD,
    NEW_PASSWORD_SAME_AS_CURRENT,

    // ----- Reports -----
    /** The start of the period is after its end. */
    INVALID_PERIOD,
    /** The period is longer than the report allows. */
    PERIOD_TOO_LONG
}
