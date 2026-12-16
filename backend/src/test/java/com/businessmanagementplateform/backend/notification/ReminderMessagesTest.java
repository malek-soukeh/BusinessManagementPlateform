package com.businessmanagementplateform.backend.notification;

import com.businessmanagementplateform.backend.document.CompanyProperties;
import com.businessmanagementplateform.backend.entity.Customer;
import com.businessmanagementplateform.backend.entity.Invoice;
import com.businessmanagementplateform.backend.entity.Order;
import com.businessmanagementplateform.backend.notification.ReminderMessages.Message;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.beans.factory.ObjectProvider;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReminderMessagesTest {

    private static final CompanyProperties COMPANY = new CompanyProperties("TechDistrib SARL", null, null,
            "+216 71 000 000", "compta@techdistrib.tn", "08 006 0123456789012 34");

    private Invoice invoice() {
        Customer customer = Customer.builder().firstName("Ahmed").lastName("Ben Ali").build();
        return Invoice.builder().invoiceNumber("INV-2026-00009")
                .order(Order.builder().customer(customer).build())
                .issueDate(LocalDate.of(2026, 10, 1)).dueDate(LocalDate.of(2026, 10, 31)).build();
    }

    @Test
    void theFirstReminderIsPolite() {
        Message message = ReminderMessages.build(1, invoice(), new BigDecimal("1234.5"), 1, COMPANY);

        assertThat(message.subject()).isEqualTo("Rappel : facture INV-2026-00009 arrivée à échéance");
        assertThat(message.text()).startsWith("Bonjour Ahmed Ben Ali,")
                .contains("la facture INV-2026-00009 du 01/10/2026, d'un montant restant dû de 1 234,500 DT, "
                        + "payable au 31/10/2026, n'a pas encore été réglée")
                .contains("simple oubli")
                .contains("RIB 08 006 0123456789012 34")
                .contains("merci de ne pas tenir compte de ce message")
                .endsWith("TechDistrib SARL\nTél. : +216 71 000 000\ncompta@techdistrib.tn");
    }

    @Test
    void theNextRemindersAreFirmerAndGiveTheDelay() {
        Message second = ReminderMessages.build(2, invoice(), new BigDecimal("100"), 15, COMPANY);
        Message last = ReminderMessages.build(3, invoice(), new BigDecimal("100"), 31, COMPANY);

        assertThat(second.subject()).isEqualTo("Relance : facture INV-2026-00009 impayée");
        assertThat(second.text()).contains("Malgré notre précédent rappel").contains("15 jours de retard");
        assertThat(last.subject()).isEqualTo("Dernier rappel : facture INV-2026-00009 impayée");
        assertThat(last.text()).contains("Malgré nos relances").contains("31 jours de retard").contains("sous 8 jours");
    }

    @Test
    void anEmptyCompanyIsLeftOut() {
        Message message = ReminderMessages.build(1, invoice(), new BigDecimal("10"), 1,
                new CompanyProperties(null, null, null, null, null, null));

        assertThat(message.text()).doesNotContain("RIB").endsWith("Le service comptabilité");
    }

    @Test
    void theMailerIsOnlyConfiguredWithAHost() {
        @SuppressWarnings("unchecked")
        ObjectProvider<JavaMailSender> none = mock(ObjectProvider.class);
        assertThat(new Mailer(none).isConfigured()).isFalse();

        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost("");
        @SuppressWarnings("unchecked")
        ObjectProvider<JavaMailSender> empty = mock(ObjectProvider.class);
        when(empty.getIfAvailable()).thenReturn(sender);
        assertThat(new Mailer(empty).isConfigured()).isFalse();

        sender.setHost("mailpit");
        assertThat(new Mailer(empty).isConfigured()).isTrue();
    }
}
