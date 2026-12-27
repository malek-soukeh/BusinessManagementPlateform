package com.businessmanagementplateform.backend.notification;

import com.businessmanagementplateform.backend.document.CompanyProperties;
import com.businessmanagementplateform.backend.document.InvoicePdfService;
import com.businessmanagementplateform.backend.document.InvoicePdfService.InvoicePdf;
import com.businessmanagementplateform.backend.entity.Customer;
import com.businessmanagementplateform.backend.entity.Delivery;
import com.businessmanagementplateform.backend.entity.Invoice;
import com.businessmanagementplateform.backend.entity.Order;
import com.businessmanagementplateform.backend.enums.DeliveryFailureReason;
import com.businessmanagementplateform.backend.enums.InvoiceStatus;
import com.businessmanagementplateform.backend.enums.OrderStatus;
import com.businessmanagementplateform.backend.event.DeliveryFailedEvent;
import com.businessmanagementplateform.backend.event.OrderDeliveredEvent;
import com.businessmanagementplateform.backend.notification.Mailer.Mail;
import com.businessmanagementplateform.backend.repository.DeliveryRepository;
import com.businessmanagementplateform.backend.repository.InvoiceRepository;
import com.businessmanagementplateform.backend.service.DeliveryRules;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerNotifierTest {

    private static final Instant NOW = Instant.parse("2026-12-20T10:00:00Z");

    @Mock
    private InvoiceRepository invoiceRepository;
    @Mock
    private DeliveryRepository deliveryRepository;
    @Mock
    private InvoicePdfService invoicePdfService;
    @Mock
    private Mailer mailer;

    private CustomerNotifier notifier;

    @BeforeEach
    void setUp() {
        notifier = new CustomerNotifier(invoiceRepository, deliveryRepository, invoicePdfService,
                new DeliveryRules(24), mailer, () -> new CompanyProperties("TechDistrib", null, null, null, "contact@td.tn", null),
                new MailProperties(""), Clock.fixed(NOW, ZoneId.of("Africa/Tunis")));
    }

    private static Order order(String email) {
        return Order.builder().id(5L).orderNumber("ORD-2026-00007").status(OrderStatus.CONFIRMED)
                .customer(Customer.builder().firstName("Sami").lastName("Trabelsi").email(email).build()).build();
    }

    private Invoice givenInvoice(String email) {
        Invoice invoice = Invoice.builder().id(4L).order(order(email)).invoiceNumber("INV-2026-00004")
                .status(InvoiceStatus.PAID).totalAmount(new BigDecimal("239.000")).build();
        when(invoiceRepository.findFirstByOrderIdOrderByIdDesc(5L)).thenReturn(Optional.of(invoice));
        return invoice;
    }

    @Test
    void sendsTheInvoiceOfTheDeliveredOrder_andKeepsWhenItLeft() {
        Invoice invoice = givenInvoice("sami@client.tn");
        when(mailer.isConfigured()).thenReturn(true);
        when(invoicePdfService.render(4L, null)).thenReturn(new InvoicePdf("facture.pdf", new byte[] {1}));

        notifier.onDelivered(new OrderDeliveredEvent(5L));

        ArgumentCaptor<Mail> mail = ArgumentCaptor.forClass(Mail.class);
        verify(mailer).send(mail.capture());
        assertThat(mail.getValue().to()).isEqualTo("sami@client.tn");
        assertThat(mail.getValue().from()).isEqualTo("contact@td.tn");
        assertThat(mail.getValue().attachmentName()).isEqualTo("facture-INV-2026-00004.pdf");
        assertThat(mail.getValue().text()).contains("réglée à la livraison");
        assertThat(invoice.getEmailedAt()).isEqualTo(NOW);
        verify(invoiceRepository).save(invoice);
    }

    @Test
    void sendsNothing_withoutCustomerEmail() {
        givenInvoice(null);
        when(mailer.isConfigured()).thenReturn(true);

        notifier.onDelivered(new OrderDeliveredEvent(5L));

        verify(mailer, never()).send(any());
        verifyNoInteractions(invoicePdfService);
    }

    @Test
    void aRefusedEmailNeverBreaksTheDelivery() {
        Invoice invoice = givenInvoice("sami@client.tn");
        when(mailer.isConfigured()).thenReturn(true);
        when(invoicePdfService.render(4L, null)).thenReturn(new InvoicePdf("facture.pdf", new byte[] {1}));
        doThrow(new Mailer.MailFailedException("refusé", null)).when(mailer).send(any());

        notifier.onDelivered(new OrderDeliveredEvent(5L));

        assertThat(invoice.getEmailedAt()).isNull();
    }

    @Test
    void tellsTheCustomerWhyTheGoodsDidNotCome() {
        Delivery delivery = Delivery.builder().order(order("sami@client.tn")).failedAt(Instant.parse("2026-12-20T08:00:00Z"))
                .failureReason(DeliveryFailureReason.REFUSED).build();
        when(deliveryRepository.findByOrderId(5L)).thenReturn(Optional.of(delivery));
        when(mailer.isConfigured()).thenReturn(true);

        notifier.onDeliveryFailed(new DeliveryFailedEvent(5L));

        ArgumentCaptor<Mail> mail = ArgumentCaptor.forClass(Mail.class);
        verify(mailer).send(mail.capture());
        assertThat(mail.getValue().attachment()).isNull();
        assertThat(mail.getValue().text()).contains("la marchandise a été refusée", "annulée le 21/12/2026 à 09:00");
    }
}
