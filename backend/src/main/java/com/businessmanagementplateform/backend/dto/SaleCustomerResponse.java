package com.businessmanagementplateform.backend.dto;

/** A customer to put on a sale: no contact details, a cashier does not need them. */
public record SaleCustomerResponse(Long id, String name, String company) {
}
