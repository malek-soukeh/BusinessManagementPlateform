package com.businessmanagementplateform.backend.audit;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AuditResponseAdviceTest {

    record OrderLike(Long id, String orderNumber, String name, String status) {
    }

    record CustomerLike(Long id, String email, String phone) {
    }

    record NoIdentity(String state, int count) {
    }

    record InvoiceLike(Long id, String invoiceNumber, String orderNumber) {
    }

    record QuoteLike(Long id, String quoteNumber, String orderNumber) {
    }

    @Test
    void takesTheIdAndTheMostSpecificLabel() {
        AuditResponseAdvice.Target target = AuditResponseAdvice.targetOf(
                new OrderLike(9L, "ORD-2026-00009", "other name", "PENDING"));

        assertThat(target.id()).isEqualTo(9L);
        assertThat(target.label()).isEqualTo("ORD-2026-00009");
        assertThat(target.status()).isEqualTo("PENDING");
    }

    @Test
    void anInvoiceAndAQuoteAreNamedByTheirOwnNumberNotByTheOneOfTheirOrder() {
        assertThat(AuditResponseAdvice.targetOf(new InvoiceLike(4L, "INV-2026-00004", "ORD-2026-00009")).label())
                .isEqualTo("INV-2026-00004");
        assertThat(AuditResponseAdvice.targetOf(new QuoteLike(2L, "DEV-2026-00002", "ORD-2026-00009")).label())
                .isEqualTo("DEV-2026-00002");
    }

    @Test
    void fallsBackOnTheEmailWhenNothingMoreSpecificExists() {
        AuditResponseAdvice.Target target = AuditResponseAdvice.targetOf(
                new CustomerLike(4L, "ahmed@email.com", "98765432"));

        assertThat(target.id()).isEqualTo(4L);
        assertThat(target.label()).isEqualTo("ahmed@email.com");
    }

    @Test
    void anAnswerWithoutIdentityGivesNothing() {
        AuditResponseAdvice.Target target = AuditResponseAdvice.targetOf(new NoIdentity("ok", 3));

        assertThat(target.id()).isNull();
        assertThat(target.label()).isNull();
        assertThat(target.status()).isNull();
    }
}
