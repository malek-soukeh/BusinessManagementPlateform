package com.businessmanagementplateform.backend.dto;

/** An active courier, to be chosen for a delivery. */
public record CourierResponse(Long id, String name, String phone) {
}
