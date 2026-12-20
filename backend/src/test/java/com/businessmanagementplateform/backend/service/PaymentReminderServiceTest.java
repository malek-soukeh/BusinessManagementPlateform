package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.document.CompanyProperties;
import com.businessmanagementplateform.backend.document.InvoicePdfService;
import com.businessmanagementplateform.backend.document.InvoicePdfService.InvoicePdf;
import com.businessmanagementplateform.backend.document.ReminderProperties;
import com.businessmanagementplateform.backend.dto.ReminderHistoryResponse;
import com.businessmanagementplateform.backend.dto.ReminderResponse;
import com.businessmanagementplateform.backend.entity.Customer;
import com.businessmanagementplateform.backend.entity.Invoice;
import com.businessmanagementplateform.backend.entity.Order;
import com.businessmanagementplateform.backend.entity.PaymentReminder;
import com.businessmanagementplateform.backend.enums.InvoiceStatus;
import com.businessmanagementplateform.backend.enums.PaymentStatus;
import com.businessmanagementplateform.backend.enums.ReminderStatus;
import com.businessmanagementplateform.backend.exception.ConflictException;
import com.businessmanagementplateform.backend.exception.ErrorCode;
import com.businessmanagementplateform.backend.notification.Mailer;
import com.businessmanagementplateform.backend.notification.Mailer.Mail;
import com.businessmanagementplateform.backend.notification.Mailer.MailFailedException;
import com.businessmanagementplateform.backend.repository.InvoiceRepository;
import com.businessmanagementplateform.backend.repository.PaymentReminderRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentReminderServiceTest {

    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-12-17T08:00:00Z"), ZoneId.of("Africa/Tunis"));
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 17);
    private static final CompanyProperties COMPANY = new CompanyProperties("TechDistrib SARL", null, null,
            "+216 71 000 000", "compta@techdistrib.tn", "08 006 0123456789012 34");

    @Mock
    private InvoiceRepository invoiceRepository;
    @Mock
    private PaymentReminderRepository reminderRepository;
    @Mock
    private InvoiceService invoiceService;
    @Mock
    private InvoicePdfService invoicePdfService;
    @Mock
    private Mailer mailer;

    private PaymentReminderService service(boolean automatic) {
        return new PaymentReminderService(invoiceRepository, reminderRepository, invoiceService, invoicePdfService,
                mailer, COMPANY, new ReminderProperties(List.of(1, 15, 30), automatic, ""), CLOCK);
    }

    private Invoice invoice(long id, InvoiceStatus status, LocalDate dueDate) {
        Customer customer = Customer.builder().id(3L).firstName("Ahmed").lastName("Ben Ali")
                .email("ahmed@infoplus.tn").build();
        Order order = Order.builder().id(5L).orderNumber("ORD-2026-00005").customer(customer).build();
        return Invoice.builder().id(id).invoiceNumber(String.format("INV-2026-%05d", id)).order(order)
                .issueDate(dueDate.minusDays(30)).dueDate(dueDate).totalAmount(new BigDecimal("1190.000"))
                .status(status).paymentStatus(PaymentStatus.UNPAID).build();
    }

    private void givenPaid(long invoiceId, String paid) {
        when(invoiceService.paidAmount(invoiceId)).thenReturn(new BigDecimal(paid));
    }

    private void givenPdf(long invoiceId) {
        when(invoicePdfService.render(invoiceId, null)).thenReturn(new InvoicePdf("facture.pdf", new byte[]{1, 2}));
    }

    private void givenSavedAsIs() {
        when(reminderRepository.save(any(PaymentReminder.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void aCustomerWithoutEmailIsSkipped_andRefusedByHand() {
        Invoice invoice = invoice(1L, InvoiceStatus.OVERDUE, TODAY.minusDays(20));
        invoice.getOrder().getCustomer().setEmail(null);
        givenPaid(1L, "0");
        when(mailer.isConfigured()).thenReturn(true);
        when(invoiceRepository.findByStatus(InvoiceStatus.OVERDUE)).thenReturn(List.of(invoice));
        when(invoiceService.findVisible(1L, null)).thenReturn(invoice);

        assertThat(service(true).sendDueReminders()).isZero();
        assertThatThrownBy(() -> service(true).sendNow(1L, "a@b.tn")).hasMessageContaining("has no e-mail");
        verify(mailer, never()).send(any());
    }

    // ---------- levels ----------

    @ParameterizedTest(name = "{0} days late -> level {1}")
    @CsvSource({"0, 0", "1, 1", "14, 1", "15, 2", "29, 2", "30, 3", "200, 3"})
    void theLevelDueFollowsTheDaysOfDelay(long daysLate, int level) {
        assertThat(new ReminderProperties(List.of(1, 15, 30), true, null).levelDueAfter(daysLate)).isEqualTo(level);
    }

    @Test
    void theLevelsDefaultTo1_15_30_andNeedThreeValues() {
        assertThat(new ReminderProperties(null, true, null).levelDays()).containsExactly(1, 15, 30);
        assertThatThrownBy(() -> new ReminderProperties(List.of(1, 15), true, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theNextLevelFollowsTheLastOneReceived_andRepeatsTheLast() {
        assertThat(PaymentReminderService.nextLevel(null)).isEqualTo(1);
        assertThat(PaymentReminderService.nextLevel(1)).isEqualTo(2);
        assertThat(PaymentReminderService.nextLevel(3)).isEqualTo(3);
    }

    // ---------- history ----------

    @Test
    void history_tellsWhatWasSentAndWhatComesNext() {
        Invoice invoice = invoice(9L, InvoiceStatus.OVERDUE, TODAY.minusDays(20));
        when(invoiceService.findVisible(9L, "employee@techdistrib.tn")).thenReturn(invoice);
        givenPaid(9L, "190.000");
        when(mailer.isConfigured()).thenReturn(true);
        when(reminderRepository.maxSentLevel(9L)).thenReturn(1);
        when(reminderRepository.findByInvoiceIdOrderBySentAtDescIdDesc(9L)).thenReturn(List.of(
                PaymentReminder.builder().id(1L).invoice(invoice).level(1).recipient("ahmed@infoplus.tn")
                        .status(ReminderStatus.SENT).automatic(true).sentAt(Instant.parse("2026-11-28T08:00:00Z")).build()));

        ReminderHistoryResponse history = service(true).history(9L, "employee@techdistrib.tn");

        assertThat(history.emailEnabled()).isTrue();
        assertThat(history.remindable()).isTrue();
        assertThat(history.nextLevel()).isEqualTo(2);
        assertThat(history.recipient()).isEqualTo("ahmed@infoplus.tn");
        assertThat(history.reminders()).singleElement()
                .satisfies(reminder -> assertThat(reminder.automatic()).isTrue());
    }

    @Test
    void history_saysAPaidInvoiceCannotBeReminded() {
        when(invoiceService.findVisible(9L, null)).thenReturn(invoice(9L, InvoiceStatus.PAID, TODAY.minusDays(20)));
        givenPaid(9L, "1190.000");

        assertThat(service(true).history(9L, null).remindable()).isFalse();
    }

    // ---------- sent by hand ----------

    @Test
    void sendNow_mailsTheNextLevelWithThePdfToTheCustomer() {
        when(invoiceService.findVisible(9L, null)).thenReturn(invoice(9L, InvoiceStatus.OVERDUE, TODAY.minusDays(3)));
        givenPaid(9L, "0.000");
        when(mailer.isConfigured()).thenReturn(true);
        when(reminderRepository.maxSentLevel(9L)).thenReturn(1);
        givenPdf(9L);
        givenSavedAsIs();

        ReminderResponse reminder = service(true).sendNow(9L, "manager@techdistrib.tn");

        ArgumentCaptor<Mail> mail = ArgumentCaptor.forClass(Mail.class);
        verify(mailer).send(mail.capture());
        assertThat(mail.getValue().to()).isEqualTo("ahmed@infoplus.tn");
        // No sender address configured: the company e-mail is used.
        assertThat(mail.getValue().from()).isEqualTo("compta@techdistrib.tn");
        assertThat(mail.getValue().subject()).isEqualTo("Relance : facture INV-2026-00009 impayée");
        assertThat(mail.getValue().attachmentName()).isEqualTo("facture-INV-2026-00009.pdf");
        assertThat(mail.getValue().attachment()).containsExactly(1, 2);
        assertThat(reminder.level()).isEqualTo(2);
        assertThat(reminder.status()).isEqualTo("SENT");
        assertThat(reminder.automatic()).isFalse();
        assertThat(reminder.sentBy()).isEqualTo("manager@techdistrib.tn");
        assertThat(reminder.sentAt()).isEqualTo(Instant.now(CLOCK));
    }

    @Test
    void sendNow_keepsAFailureOfTheMailServerInTheHistory() {
        when(invoiceService.findVisible(9L, null)).thenReturn(invoice(9L, InvoiceStatus.ISSUED, TODAY.plusDays(3)));
        givenPaid(9L, "0.000");
        when(mailer.isConfigured()).thenReturn(true);
        givenPdf(9L);
        givenSavedAsIs();
        doThrow(new MailFailedException("Connection refused", null)).when(mailer).send(any());

        ReminderResponse reminder = service(true).sendNow(9L, "manager@techdistrib.tn");

        assertThat(reminder.level()).isEqualTo(1);
        assertThat(reminder.status()).isEqualTo("FAILED");
        assertThat(reminder.error()).isEqualTo("Connection refused");
    }

    @Test
    void sendNow_refusesAnInvoiceWithNothingLeftToPay() {
        when(invoiceService.findVisible(9L, null)).thenReturn(invoice(9L, InvoiceStatus.OVERDUE, TODAY.minusDays(3)));
        givenPaid(9L, "1190.000");

        assertThatThrownBy(() -> service(true).sendNow(9L, "manager@techdistrib.tn"))
                .isInstanceOfSatisfying(ConflictException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(ErrorCode.INVOICE_NOT_REMINDABLE));
        verify(mailer, never()).send(any());
    }

    @Test
    void sendNow_refusesACancelledInvoice() {
        when(invoiceService.findVisible(9L, null)).thenReturn(invoice(9L, InvoiceStatus.CANCELLED, TODAY.minusDays(3)));
        givenPaid(9L, "0.000");

        assertThatThrownBy(() -> service(true).sendNow(9L, "manager@techdistrib.tn"))
                .isInstanceOfSatisfying(ConflictException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(ErrorCode.INVOICE_NOT_REMINDABLE));
    }

    @Test
    void sendNow_saysWhenNoMailServerIsConfigured() {
        when(invoiceService.findVisible(9L, null)).thenReturn(invoice(9L, InvoiceStatus.OVERDUE, TODAY.minusDays(3)));
        givenPaid(9L, "0.000");
        when(mailer.isConfigured()).thenReturn(false);

        assertThatThrownBy(() -> service(true).sendNow(9L, "manager@techdistrib.tn"))
                .isInstanceOfSatisfying(ConflictException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(ErrorCode.MAIL_NOT_CONFIGURED));
        verify(reminderRepository, never()).save(any());
    }

    // ---------- daily job ----------

    @Test
    void sendDueReminders_sendsTheLevelDue_onceOnly() {
        Invoice firstDay = invoice(1L, InvoiceStatus.OVERDUE, TODAY.minusDays(1));      // level 1 due, none sent
        Invoice alreadyDone = invoice(2L, InvoiceStatus.OVERDUE, TODAY.minusDays(10));  // level 1 due, 1 sent
        Invoice muchLater = invoice(3L, InvoiceStatus.OVERDUE, TODAY.minusDays(40));    // level 3 due, 1 sent
        Invoice settled = invoice(4L, InvoiceStatus.OVERDUE, TODAY.minusDays(40));      // nothing left to pay
        when(mailer.isConfigured()).thenReturn(true);
        when(invoiceRepository.findByStatus(InvoiceStatus.OVERDUE))
                .thenReturn(List.of(firstDay, alreadyDone, muchLater, settled));
        givenPaid(1L, "0.000");
        givenPaid(2L, "0.000");
        givenPaid(3L, "100.000");
        givenPaid(4L, "1190.000");
        when(reminderRepository.maxSentLevel(1L)).thenReturn(null);
        when(reminderRepository.maxSentLevel(2L)).thenReturn(1);
        when(reminderRepository.maxSentLevel(3L)).thenReturn(1);
        givenPdf(1L);
        givenPdf(3L);
        givenSavedAsIs();

        assertThat(service(true).sendDueReminders()).isEqualTo(2);

        ArgumentCaptor<PaymentReminder> saved = ArgumentCaptor.forClass(PaymentReminder.class);
        verify(reminderRepository, org.mockito.Mockito.times(2)).save(saved.capture());
        assertThat(saved.getAllValues()).extracting(reminder -> reminder.getInvoice().getId(), PaymentReminder::getLevel,
                        PaymentReminder::isAutomatic)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(1L, 1, true),
                        org.assertj.core.groups.Tuple.tuple(3L, 3, true));
    }

    @Test
    void sendDueReminders_doesNothing_whenTurnedOffOrWithoutMailServer() {
        assertThat(service(false).sendDueReminders()).isZero();
        verify(invoiceRepository, never()).findByStatus(any());

        when(mailer.isConfigured()).thenReturn(false);
        assertThat(service(true).sendDueReminders()).isZero();
        verify(invoiceRepository, never()).findByStatus(any());
    }
}
