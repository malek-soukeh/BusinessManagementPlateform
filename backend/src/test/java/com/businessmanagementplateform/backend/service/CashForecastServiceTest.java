package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.dto.CashForecastResponse;
import com.businessmanagementplateform.backend.dto.CashForecastResponse.ExpectedPayment;
import com.businessmanagementplateform.backend.entity.Customer;
import com.businessmanagementplateform.backend.entity.Invoice;
import com.businessmanagementplateform.backend.entity.Order;
import com.businessmanagementplateform.backend.enums.InvoiceStatus;
import com.businessmanagementplateform.backend.exception.InvalidRequestException;
import com.businessmanagementplateform.backend.repository.InvoicePaidAmount;
import com.businessmanagementplateform.backend.repository.InvoiceRepository;
import com.businessmanagementplateform.backend.repository.PaidInvoiceRow;
import com.businessmanagementplateform.backend.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CashForecastServiceTest {

    /** Wednesday 16 December 2026, Tunis time: the current week runs from Monday 14 to Sunday 20. */
    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-12-16T09:00:00Z"), ZoneId.of("Africa/Tunis"));
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 16);

    @Mock
    private InvoiceRepository invoiceRepository;
    @Mock
    private PaymentRepository paymentRepository;

    private CashForecastService service;

    @BeforeEach
    void setUp() {
        service = new CashForecastService(invoiceRepository, paymentRepository, CLOCK);
    }

    private static Customer customer(long id) {
        return Customer.builder().id(id).firstName("Client").lastName(String.valueOf(id)).build();
    }

    private static Invoice invoice(long id, Customer customer, String total, LocalDate due) {
        return Invoice.builder().id(id).invoiceNumber(String.format("INV-2026-%05d", id))
                .order(Order.builder().customer(customer).build())
                .totalAmount(new BigDecimal(total)).dueDate(due).status(InvoiceStatus.ISSUED).build();
    }

    private static PaidInvoiceRow paid(long customerId, LocalDate due, LocalDate paidOn) {
        return new PaidInvoiceRow() {
            public Long getCustomerId() { return customerId; }
            public LocalDate getDueDate() { return due; }
            public Instant getPaidAt() { return paidOn.atTime(10, 0).atZone(ZoneId.of("Africa/Tunis")).toInstant(); }
        };
    }

    private static InvoicePaidAmount alreadyPaid(long invoiceId, String amount) {
        return new InvoicePaidAmount() {
            public Long getInvoiceId() { return invoiceId; }
            public BigDecimal getPaidAmount() { return new BigDecimal(amount); }
        };
    }

    @Test
    void forecast_addsTheUsualDelayOfEachCustomerToTheDueDate() {
        Customer punctual = customer(1);
        Customer slow = customer(2);
        when(invoiceRepository.findByStatusIn(List.of(InvoiceStatus.ISSUED, InvoiceStatus.OVERDUE))).thenReturn(List.of(
                invoice(10, punctual, "1000", TODAY.plusDays(2)),     // Friday 18: this week
                invoice(11, slow, "2000", TODAY.plusDays(2)),         // + 12 days: Wednesday 30
                invoice(12, slow, "500", TODAY.minusDays(20)),        // + 12 days: still past -> overdue
                invoice(13, punctual, "300", TODAY.plusDays(120)),    // after the 13 weeks
                invoice(14, punctual, "100", TODAY.plusDays(5))));    // fully paid already
        when(paymentRepository.sumAmountByInvoiceIds(anyCollection()))
                .thenReturn(List.of(alreadyPaid(10, "400"), alreadyPaid(14, "100")));
        // Customer 2 paid 10 and 14 days late (average 12); customer 1 paid early (counts as 0).
        when(paymentRepository.findPaidInvoicesByCustomers(anyCollection())).thenReturn(List.of(
                paid(2, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 11)),
                paid(2, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 15)),
                paid(1, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 10, 28))));
        when(paymentRepository.sumAmountSince(Instant.parse("2026-11-30T23:00:00Z"))).thenReturn(new BigDecimal("750"));

        CashForecastResponse forecast = service.forecast(null);

        assertThat(forecast.weeks()).isEqualTo(13);
        assertThat(forecast.horizonEnd()).isEqualTo(LocalDate.of(2027, 3, 14));
        assertThat(forecast.overdueAmount()).isEqualByComparingTo("500");
        assertThat(forecast.overdueCount()).isEqualTo(1);
        assertThat(forecast.thisWeekAmount()).isEqualByComparingTo("600");
        assertThat(forecast.next30DaysAmount()).isEqualByComparingTo("2600");
        assertThat(forecast.horizonAmount()).isEqualByComparingTo("2600");
        assertThat(forecast.laterAmount()).isEqualByComparingTo("300");
        assertThat(forecast.collectedThisMonth()).isEqualByComparingTo("750");

        assertThat(forecast.weekly()).hasSize(13);
        assertThat(forecast.weekly().get(0).start()).isEqualTo(LocalDate.of(2026, 12, 14));
        assertThat(forecast.weekly().get(0).amount()).isEqualByComparingTo("600");
        assertThat(forecast.weekly().get(2).start()).isEqualTo(LocalDate.of(2026, 12, 28));
        assertThat(forecast.weekly().get(2).amount()).isEqualByComparingTo("2000");
        assertThat(forecast.weekly().get(2).count()).isEqualTo(1);

        assertThat(forecast.payments()).extracting(ExpectedPayment::invoiceNumber)
                .containsExactly("INV-2026-00012", "INV-2026-00010", "INV-2026-00011", "INV-2026-00013");
        ExpectedPayment slowOne = forecast.payments().get(2);
        assertThat(slowOne.customerDelayDays()).isEqualTo(12);
        assertThat(slowOne.expectedDate()).isEqualTo(LocalDate.of(2026, 12, 30));
        assertThat(slowOne.overdue()).isFalse();
        assertThat(forecast.payments().get(0).overdue()).isTrue();
    }

    @Test
    void forecast_ofNothingToCollectIsEmpty() {
        when(invoiceRepository.findByStatusIn(any())).thenReturn(List.of());
        when(paymentRepository.sumAmountSince(any())).thenReturn(null);

        CashForecastResponse forecast = service.forecast(4);

        assertThat(forecast.weekly()).hasSize(4).allSatisfy(week -> assertThat(week.amount()).isZero());
        assertThat(forecast.payments()).isEmpty();
        assertThat(forecast.collectedThisMonth()).isEqualByComparingTo("0");
        verify(paymentRepository, never()).sumAmountByInvoiceIds(any());
    }

    @Test
    void forecast_refusesAPeriodOutOfBounds() {
        assertThatThrownBy(() -> service.forecast(3)).isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> service.forecast(27)).isInstanceOf(InvalidRequestException.class);
    }
}
