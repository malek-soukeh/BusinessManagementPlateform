package com.businessmanagementplateform.backend.security;

import jakarta.servlet.http.HttpServletRequest;

/**
 * The address of the browser. Behind nginx it is the X-Real-IP header, which nginx always overwrites with the
 * real address; the backend publishes no port of its own in Docker, so the header cannot be forged from outside.
 */
public final class ClientAddress {

    private ClientAddress() {
    }

    public static String of(HttpServletRequest request) {
        String header = request.getHeader("X-Real-IP");
        return header == null || header.isBlank() ? request.getRemoteAddr() : header.trim();
    }
}
