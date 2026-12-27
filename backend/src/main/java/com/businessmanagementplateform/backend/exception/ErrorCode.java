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
    /** Too many failed logins of an e-mail from an address, or of the address: refused for a while (D53). */
    TOO_MANY_LOGIN_ATTEMPTS,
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
    BARCODE_ALREADY_USED,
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
    /** A cashier gives at most POS_MAX_DISCOUNT_RATE % off; above, a manager must sell. */
    DISCOUNT_ABOVE_LIMIT,
    /** The payments of a sale must add up to its total. */
    PAYMENTS_DO_NOT_MATCH_TOTAL,
    SALE_ALREADY_CANCELLED,
    /** A cashier cancels only his own sales of the day (D54). */
    SALE_CANCEL_NOT_ALLOWED,
    /** A cashier needs a manager and his PIN to cancel a sale (D54). */
    APPROVAL_REQUIRED,
    /** Wrong PIN, or a manager without PIN (D54). */
    INVALID_POS_PIN,
    /** Too many wrong PINs of a manager: refused for a while (D54). */
    TOO_MANY_PIN_ATTEMPTS,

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
    /** An accepted, refused or converted quote has no validity to extend. */
    QUOTE_NOT_EXTENDABLE,

    // ----- Invoices and payments -----
    ORDER_NOT_INVOICEABLE,
    ORDER_ALREADY_INVOICED,
    DISCOUNT_EXCEEDS_TOTAL,
    INVOICE_NOT_CANCELLABLE,
    INVOICE_HAS_PAYMENTS,
    INVOICE_NOT_PAYABLE,
    PAYMENT_BEFORE_INVOICE,
    PAYMENT_ALREADY_CANCELLED,
    /** The payment of a sale at the counter goes with the sale: the sale is cancelled instead. */
    PAYMENT_OF_COUNTER_SALE,
    /** A credit note already gave money back on this invoice. */
    INVOICE_HAS_REFUNDS,

    // ----- Credit notes -----
    INVOICE_HAS_CREDIT_NOTES,
    /** Only an active invoice whose order was delivered can be credited. */
    INVOICE_NOT_CREDITABLE,
    RETURN_QUANTITY_TOO_HIGH,
    REFUND_METHOD_REQUIRED,

    ORDER_NOT_DELIVERED,
    DELIVERY_NOT_INVOICED,
    DELIVERY_NOT_ON_THE_WAY,
    REFUSAL_AFTER_INVOICE,
    REFUSAL_QUANTITY_TOO_HIGH,
    REFUSAL_OF_EVERYTHING,
    NOTHING_TO_HAND_OVER,
    HANDOVER_OUTDATED,
    HANDOVER_NOTE_REQUIRED,
    PAYMENT_MUST_SETTLE,

    // ----- Purchases -----
    SUPPLIER_INACTIVE,
    DUPLICATE_PURCHASE_PRODUCT,
    PURCHASE_ORDER_NOT_MODIFIABLE,
    INVALID_PURCHASE_TRANSITION,
    PURCHASE_ORDER_NOT_RECEIVABLE,
    RECEIVED_QUANTITY_TOO_HIGH,
    NOTHING_RECEIVED,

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
