package com.businessmanagementplateform.backend.dto;

import java.util.Map;

/** Number of orders per status (all dates), with the total. */
public record OrdersByStatusResponse(
        Map<String, Long> counts,
        long total
) {
}
