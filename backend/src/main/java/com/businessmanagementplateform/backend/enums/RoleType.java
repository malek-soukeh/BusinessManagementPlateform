package com.businessmanagementplateform.backend.enums;

public enum RoleType {
    ADMIN,
    MANAGER,
    EMPLOYEE,
    /** Livreur: only the deliveries assigned to him, without any amount. */
    COURIER,
    /** Caissier: sells at the counter and sees his own sales. */
    CASHIER
}
