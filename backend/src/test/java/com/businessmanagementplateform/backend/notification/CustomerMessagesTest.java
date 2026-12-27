package com.businessmanagementplateform.backend.notification;

import com.businessmanagementplateform.backend.document.CompanyProperties;
import com.businessmanagementplateform.backend.entity.Customer;
import com.businessmanagementplateform.backend.entity.Invoice;
import com.businessmanagementplateform.backend.entity.Order;
import com.businessmanagementplateform.backend.enums.DeliveryFailureReason;
import com.businessmanagementplateform.backend.notification.CustomerMessages.Message;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

class CustomerMessagesTest {

    private static final CompanyProperties COMPANY =
            new CompanyProperties("TechDistrib", null, null, "71 000 000", null, "08 123 456");

    private static Order order() {
        return Order.builder().orderNumber("ORD-2026-00007")
                .customer(Customer.builder().firstName("Sami").lastName("Trabelsi").build()).build();
    }

    private static Invoice invoice() {
        return Invoice.builder().order(order()).invoiceNumber("INV-2026-00004").totalAmount(new BigDecimal("1239.000"))
                .build();
    }

    @Test
    void theInvoiceOfAPaidDelivery() {
        Message message = CustomerMessages.invoice(invoice(), COMPANY);

        assertThat(message.subject()).isEqualTo("Facture INV-2026-00004 de votre commande ORD-2026-00007");
        assertThat(message.text()).contains("Bonjour Sami Trabelsi,", "la facture INV-2026-00004 d'un montant de 1 239,000 DT",
                "réglée à la livraison", "TechDistrib", "Tél. : 71 000 000");
    }

    @Test
    void amountsAreWrittenTheTunisianWay() {
        assertThat(CustomerMessages.dinars(new BigDecimal("1234.5"))).isEqualTo("1 234,500 DT");
    }

    @Test
    void aFailedDeliveryGivesTheReasonAndTheCancellation() {
        Message message = CustomerMessages.failedDelivery(order(), DeliveryFailureReason.CUSTOMER_ABSENT,
                Instant.parse("2026-12-21T08:00:00Z"), ZoneId.of("Africa/Tunis"), COMPANY);

        assertThat(message.subject()).isEqualTo("Livraison impossible : commande ORD-2026-00007");
        assertThat(message.text()).contains("personne n'était présent pour la recevoir",
                "elle sera annulée le 21/12/2026 à 09:00");
        assertThat(CustomerMessages.failedDelivery(order(), DeliveryFailureReason.WRONG_ADDRESS, null,
                ZoneId.of("Africa/Tunis"), COMPANY).text()).contains("introuvable", "Contactez-nous pour convenir");
    }
}
