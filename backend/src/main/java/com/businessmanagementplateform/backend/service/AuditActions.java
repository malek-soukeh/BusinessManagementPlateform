package com.businessmanagementplateform.backend.service;

/** Actions recorded by hand. The others are built from the route: CREATE_ORDER, UPDATE_PRODUCT, DELETE_USER... */
public final class AuditActions {

    public static final String LOGIN = "LOGIN";
    public static final String LOGIN_FAILED = "LOGIN_FAILED";
    /** The failure that blocks the logins of an e-mail from an address, or of the address (D53). */
    public static final String LOGIN_BLOCKED = "LOGIN_BLOCKED";
    public static final String LOGOUT = "LOGOUT";
    public static final String CHANGE_PASSWORD = "CHANGE_PASSWORD";
    /** A manager or an administrator chose his PIN of the cash register (D54). */
    public static final String CHANGE_POS_PIN = "CHANGE_POS_PIN";
    /** The wrong PIN that blocks the PIN of a manager for a while (D54). */
    public static final String POS_PIN_BLOCKED = "POS_PIN_BLOCKED";

    private AuditActions() {
    }
}
