package com.businessmanagementplateform.backend.notification;

import com.businessmanagementplateform.backend.notification.CustomerMessages.Message;
import com.businessmanagementplateform.backend.document.CompanySource;
import com.businessmanagementplateform.backend.document.InvoicePdfService;
import com.businessmanagementplateform.backend.entity.Delivery;
import com.businessmanagementplateform.backend.entity.Invoice;
import com.businessmanagementplateform.backend.entity.Order;
import com.businessmanagementplateform.backend.enums.InvoiceStatus;
import com.businessmanagementplateform.backend.event.DeliveryFailedEvent;
import com.businessmanagementplateform.backend.event.OrderDeliveredEvent;
import com.businessmanagementplateform.backend.notification.Mailer.Mail;
import com.businessmanagementplateform.backend.repository.DeliveryRepository;
import com.businessmanagementplateform.backend.repository.InvoiceRepository;
import com.businessmanagementplateform.backend.service.DeliveryRules;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Clock;
import java.time.Instant;

/**
 * Tells the customer what happened to his delivery, by e-mail, once the change is saved. Nothing is sent without
 * mail server or without customer e-mail; a refused e-mail is only logged: the delivery itself is never undone.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class CustomerNotifier {

    private final InvoiceRepository invoiceRepository;
    private final DeliveryRepository deliveryRepository;
    private final InvoicePdfService invoicePdfService;
    private final DeliveryRules deliveryRules;
    private final Mailer mailer;
    private final CompanySource companySource;
    private final MailProperties properties;
    private final Clock clock;

    /** Sends the invoice of the delivered order, paid or not, and keeps when it left. */
    @Async
    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onDelivered(OrderDeliveredEvent event) {
        Invoice invoice = invoiceRepository.findFirstByOrderIdOrderByIdDesc(event.orderId())
                .filter(found -> found.getStatus() != InvoiceStatus.CANCELLED)
                .orElse(null);
        if (invoice == null || !canWrite(invoice.getOrder())) {
            return;
        }
        Message message = CustomerMessages.invoice(invoice, companySource.current());
        byte[] pdf = invoicePdfService.render(invoice.getId(), null).content();
        if (send(invoice.getOrder(), message, "facture-" + invoice.getInvoiceNumber() + ".pdf", pdf)) {
            invoice.setEmailedAt(Instant.now(clock));
            invoiceRepository.save(invoice);
        }
    }

    /** Says why the goods did not come, and when the order is cancelled without news. */
    @Async
    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void onDeliveryFailed(DeliveryFailedEvent event) {
        Delivery delivery = deliveryRepository.findByOrderId(event.orderId()).orElse(null);
        if (delivery == null || delivery.getFailureReason() == null || !canWrite(delivery.getOrder())) {
            return;
        }
        send(delivery.getOrder(), CustomerMessages.failedDelivery(delivery.getOrder(), delivery.getFailureReason(),
                deliveryRules.autoCancelAt(delivery), clock.getZone(), companySource.current()), null, null);
    }

    private boolean canWrite(Order order) {
        String email = order.getCustomer().getEmail();
        return mailer.isConfigured() && email != null && !email.isBlank();
    }

    private boolean send(Order order, Message message, String attachmentName, byte[] attachment) {
        String to = order.getCustomer().getEmail();
        try {
            mailer.send(new Mail(from(), to, message.subject(), message.text(), attachmentName, attachment));
            return true;
        } catch (RuntimeException ex) {
            log.warn("E-mail \"{}\" could not be sent to {}: {}", message.subject(), to, ex.getMessage());
            return false;
        }
    }

    private String from() {
        return properties.from() == null || properties.from().isBlank() ? companySource.current().email() : properties.from();
    }
}
