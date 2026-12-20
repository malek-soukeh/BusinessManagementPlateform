package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.document.CompanyProperties;
import com.businessmanagementplateform.backend.document.InvoicePdfService;
import com.businessmanagementplateform.backend.document.ReminderProperties;
import com.businessmanagementplateform.backend.dto.ReminderHistoryResponse;
import com.businessmanagementplateform.backend.dto.ReminderResponse;
import com.businessmanagementplateform.backend.entity.Invoice;
import com.businessmanagementplateform.backend.entity.PaymentReminder;
import com.businessmanagementplateform.backend.enums.InvoiceStatus;
import com.businessmanagementplateform.backend.enums.ReminderStatus;
import com.businessmanagementplateform.backend.exception.ConflictException;
import com.businessmanagementplateform.backend.exception.ErrorCode;
import com.businessmanagementplateform.backend.notification.Mailer;
import com.businessmanagementplateform.backend.notification.Mailer.Mail;
import com.businessmanagementplateform.backend.notification.Mailer.MailFailedException;
import com.businessmanagementplateform.backend.notification.ReminderMessages;
import com.businessmanagementplateform.backend.notification.ReminderMessages.Message;
import com.businessmanagementplateform.backend.repository.InvoiceRepository;
import com.businessmanagementplateform.backend.repository.PaymentReminderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Set;

/**
 * Payment reminders: an e-mail to the customer, with the invoice PDF attached. Level 1 is polite,
 * level 2 firmer, level 3 the last one. The daily job sends the level that is due; a manager can
 * also send the next level by hand. Every attempt is kept, failed ones included.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentReminderService {

    static final int MAX_LEVEL = 3;

    private static final Set<InvoiceStatus> REMINDABLE = Set.of(InvoiceStatus.ISSUED, InvoiceStatus.OVERDUE);

    private final InvoiceRepository invoiceRepository;
    private final PaymentReminderRepository reminderRepository;
    private final InvoiceService invoiceService;
    private final InvoicePdfService invoicePdfService;
    private final Mailer mailer;
    private final CompanyProperties company;
    private final ReminderProperties properties;
    private final Clock clock;

    /** The reminders of an invoice the user may see, and whether a new one can be sent. */
    @Transactional(readOnly = true)
    public ReminderHistoryResponse history(Long invoiceId, String ownerEmail) {
        Invoice invoice = invoiceService.findVisible(invoiceId, ownerEmail);
        BigDecimal remaining = remaining(invoice);
        return new ReminderHistoryResponse(
                mailer.isConfigured(),
                isRemindable(invoice, remaining),
                nextLevel(reminderRepository.maxSentLevel(invoiceId)),
                invoice.getOrder().getCustomer().getEmail(),
                reminderRepository.findByInvoiceIdOrderBySentAtDescIdDesc(invoiceId).stream()
                        .map(PaymentReminderService::toResponse)
                        .toList());
    }

    /**
     * Sends the next level now (a manager, from the invoice). A failure of the mail server is kept in the
     * history and answered as such, it does not cancel anything.
     */
    @Transactional
    public ReminderResponse sendNow(Long invoiceId, String userEmail) {
        Invoice invoice = invoiceService.findVisible(invoiceId, null);
        BigDecimal remaining = remaining(invoice);
        if (!isRemindable(invoice, remaining)) {
            throw new ConflictException(ErrorCode.INVOICE_NOT_REMINDABLE, "Invoice " + invoice.getInvoiceNumber()
                    + " cannot be reminded: it must be ISSUED or OVERDUE with an amount left to pay");
        }
        if (invoice.getOrder().getCustomer().getEmail() == null) {
            throw new ConflictException(ErrorCode.CUSTOMER_WITHOUT_EMAIL,
                    "The customer has no e-mail: the reminder cannot be sent");
        }
        if (!mailer.isConfigured()) {
            throw new ConflictException(ErrorCode.MAIL_NOT_CONFIGURED,
                    "No mail server is configured: the reminder cannot be sent");
        }
        int level = nextLevel(reminderRepository.maxSentLevel(invoiceId));
        return toResponse(send(invoice, level, remaining, false, userEmail));
    }

    /**
     * The daily job: for each overdue invoice, sends the level due after its days of delay, unless the
     * customer already received it. A level is never sent twice; levels skipped while the job was off
     * are not caught up (only the highest due one is sent). Returns how many e-mails left.
     */
    @Transactional
    public int sendDueReminders() {
        if (!properties.automatic()) {
            return 0;
        }
        if (!mailer.isConfigured()) {
            log.info("Payment reminders skipped: no mail server configured (MAIL_HOST)");
            return 0;
        }
        LocalDate today = LocalDate.now(clock);
        int sent = 0;
        for (Invoice invoice : invoiceRepository.findByStatus(InvoiceStatus.OVERDUE)) {
            BigDecimal remaining = remaining(invoice);
            if (remaining.signum() <= 0 || invoice.getOrder().getCustomer().getEmail() == null) {
                continue;
            }
            int due = properties.levelDueAfter(ChronoUnit.DAYS.between(invoice.getDueDate(), today));
            Integer received = reminderRepository.maxSentLevel(invoice.getId());
            if (due > (received == null ? 0 : received)) {
                if (send(invoice, due, remaining, true, null).getStatus() == ReminderStatus.SENT) {
                    sent++;
                }
            }
        }
        return sent;
    }

    // ---------- helpers ----------

    private PaymentReminder send(Invoice invoice, int level, BigDecimal remaining, boolean automatic, String userEmail) {
        String recipient = invoice.getOrder().getCustomer().getEmail();
        long daysLate = Math.max(ChronoUnit.DAYS.between(invoice.getDueDate(), LocalDate.now(clock)), 0);
        Message message = ReminderMessages.build(level, invoice, remaining, daysLate, company);

        ReminderStatus status = ReminderStatus.SENT;
        String error = null;
        try {
            byte[] pdf = invoicePdfService.render(invoice.getId(), null).content();
            mailer.send(new Mail(from(), recipient, message.subject(), message.text(),
                    "facture-" + invoice.getInvoiceNumber() + ".pdf", pdf));
        } catch (MailFailedException ex) {
            status = ReminderStatus.FAILED;
            error = truncate(ex.getMessage());
            log.warn("Reminder {} of invoice {} could not be sent to {}: {}",
                    level, invoice.getInvoiceNumber(), recipient, ex.getMessage());
        }

        return reminderRepository.save(PaymentReminder.builder()
                .invoice(invoice)
                .level(level)
                .recipient(recipient)
                .status(status)
                .error(error)
                .automatic(automatic)
                .sentBy(userEmail)
                .sentAt(Instant.now(clock))
                .build());
    }

    private BigDecimal remaining(Invoice invoice) {
        return invoice.getNetTotal().subtract(invoiceService.paidAmount(invoice.getId())).max(BigDecimal.ZERO);
    }

    private static boolean isRemindable(Invoice invoice, BigDecimal remaining) {
        return REMINDABLE.contains(invoice.getStatus()) && remaining.signum() > 0;
    }

    /** After the last level, a new reminder repeats it. */
    static int nextLevel(Integer received) {
        return received == null ? 1 : Math.min(received + 1, MAX_LEVEL);
    }

    private String from() {
        return properties.from() == null || properties.from().isBlank() ? company.email() : properties.from();
    }

    private static String truncate(String message) {
        String text = message == null ? "Unknown error" : message;
        return text.length() <= 500 ? text : text.substring(0, 500);
    }

    private static ReminderResponse toResponse(PaymentReminder reminder) {
        return new ReminderResponse(reminder.getId(), reminder.getLevel(), reminder.getRecipient(),
                reminder.getStatus().name(), reminder.getError(), reminder.isAutomatic(), reminder.getSentBy(),
                reminder.getSentAt());
    }
}
