package com.businessmanagementplateform.backend.document;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The seller printed at the top of the PDF documents (app.company.* / COMPANY_* variables).
 * Every value is optional: an empty one is simply left out of the document.
 */
@ConfigurationProperties(prefix = "app.company")
public record CompanyProperties(
        String name,
        String address,
        String taxNumber,
        String phone,
        String email,
        String bankAccount
) {
}
