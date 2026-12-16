package com.businessmanagementplateform.backend.repository;

import java.math.BigDecimal;
import java.time.LocalDate;

/** An issued or overdue invoice of a customer, read for several customers in a single query. */
public interface OpenInvoiceRow {
    Long getCustomerId();
    Long getInvoiceId();
    BigDecimal getTotalAmount();
    LocalDate getDueDate();
}
