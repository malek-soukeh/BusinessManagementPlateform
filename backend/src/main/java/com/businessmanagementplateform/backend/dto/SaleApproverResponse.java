package com.businessmanagementplateform.backend.dto;

/** A manager or an administrator who can agree, with his PIN, to cancel a sale at the counter. */
public record SaleApproverResponse(Long id, String name) {
}
