package com.businessmanagementplateform.backend.repository;

import java.time.Instant;
import java.time.LocalDate;

/** A paid invoice of a customer, with the date of its last payment, read for several customers at once. */
public interface PaidInvoiceRow {
    Long getCustomerId();
    LocalDate getDueDate();
    Instant getPaidAt();
}
