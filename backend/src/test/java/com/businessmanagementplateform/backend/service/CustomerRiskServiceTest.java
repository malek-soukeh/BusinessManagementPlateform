package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.dto.CustomerRiskResponse;
import com.businessmanagementplateform.backend.entity.Customer;
import com.businessmanagementplateform.backend.enums.InvoiceStatus;
import com.businessmanagementplateform.backend.exception.InvalidRequestException;
import com.businessmanagementplateform.backend.exception.ResourceNotFoundException;
import com.businessmanagementplateform.backend.repository.CustomerRepository;
import com.businessmanagementplateform.backend.repository.InvoicePaidAmount;
import com.businessmanagementplateform.backend.repository.InvoiceRepository;
import com.businessmanagementplateform.backend.repository.OpenInvoiceRow;
import com.businessmanagementplateform.backend.repository.PaidInvoiceRow;
import com.businessmanagementplateform.backend.repository.PaymentRepository;
import com.businessmanagementplateform.backend.security.CurrentUser;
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
import java.util.Set;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerRiskServiceTest {

    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-12-17T08:00:00Z"), ZoneId.of("Africa/Tunis"));
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 17);

    @Mock
    private CustomerRepository customerRepository;
    @Mock
    private InvoiceRepository invoiceRepository;
    @Mock
    private PaymentRepository paymentRepository;
    @Mock
    private CurrentUser currentUser;

    private CustomerRiskService service;

    @BeforeEach
    void setUp() {
        service = new CustomerRiskService(customerRepository, invoiceRepository, paymentRepository, currentUser, CLOCK);
    }

    private static Customer customer(long id, String creditLimit) {
        return Customer.builder().id(id).firstName("C").lastName(String.valueOf(id))
                .creditLimit(creditLimit == null ? null : new BigDecimal(creditLimit)).build();
    }

    private static OpenInvoiceRow open(long customerId, long invoiceId, String total, LocalDate due) {
        return new OpenInvoiceRow() {
            public Long getCustomerId() { return customerId; }
            public Long getInvoiceId() { return invoiceId; }
            public BigDecimal getTotalAmount() { return new BigDecimal(total); }
            public LocalDate getDueDate() { return due; }
        };
    }

    private static PaidInvoiceRow paid(long customerId, LocalDate due, String paidAt) {
        return new PaidInvoiceRow() {
            public Long getCustomerId() { return customerId; }
            public LocalDate getDueDate() { return due; }
            public Instant getPaidAt() { return Instant.parse(paidAt); }
        };
    }

    private static InvoicePaidAmount alreadyPaid(long invoiceId, String amount) {
        return new InvoicePaidAmount() {
            public Long getInvoiceId() { return invoiceId; }
            public BigDecimal getPaidAmount() { return new BigDecimal(amount); }
        };
    }

    private void givenTwoCustomers() {
        when(customerRepository.findAllById(Set.of(1L, 2L))).thenReturn(List.of(customer(1, "1000"), customer(2, null)));
        when(invoiceRepository.findByCustomers(List.of(InvoiceStatus.ISSUED, InvoiceStatus.OVERDUE), Set.of(1L, 2L)))
                .thenReturn(List.of(open(1, 10, "1190", TODAY.minusDays(20))));
        when(paymentRepository.sumAmountByInvoiceIds(List.of(10L))).thenReturn(List.of(alreadyPaid(10, "190")));
        // Due on 1 December, last payment on 4 December (Tunis time): 3 days late.
        when(paymentRepository.findPaidInvoicesByCustomers(Set.of(1L, 2L)))
                .thenReturn(List.of(paid(1, LocalDate.of(2026, 12, 1), "2026-12-03T23:30:00Z")));
    }

    @Test
    void risks_readsAWholePageInFewQueries_andGivesTheAmountsToAManager() {
        givenTwoCustomers();
        when(currentUser.canSeeCosts()).thenReturn(true);

        List<CustomerRiskResponse> risks = service.risks(List.of(1L, 2L));

        assertThat(risks).extracting(CustomerRiskResponse::customerId).containsExactly(1L, 2L);
        CustomerRiskResponse first = risks.get(0);
        // 20 days late now (20), the past invoice paid 3 days late (30 + 3).
        assertThat(first.score()).isEqualTo(47);
        assertThat(first.level()).isEqualTo("RISKY");
        assertThat(first.outstanding()).isEqualByComparingTo("1000");
        assertThat(first.overdueAmount()).isEqualByComparingTo("1000");
        assertThat(first.creditLimit()).isEqualByComparingTo("1000");
        assertThat(first.availableCredit()).isEqualByComparingTo("0");
        assertThat(first.averageDaysLate()).isEqualTo(3);
        assertThat(risks.get(1).level()).isEqualTo("NEW");
    }

    @Test
    void risks_hidesTheAmountsFromAnEmployee() {
        givenTwoCustomers();
        when(currentUser.canSeeCosts()).thenReturn(false);

        CustomerRiskResponse first = service.risks(List.of(1L, 2L)).get(0);

        assertThat(first.score()).isEqualTo(47);
        assertThat(first.overdueInvoices()).isEqualTo(1);
        assertThat(first.outstanding()).isNull();
        assertThat(first.overdueAmount()).isNull();
        assertThat(first.creditLimit()).isNull();
        assertThat(first.availableCredit()).isNull();
    }

    @Test
    void risks_askedForNothingAnswersNothing() {
        assertThat(service.risks(List.of())).isEmpty();
        verify(customerRepository, never()).findAllById(any());
    }

    @Test
    void risks_refusesTooManyCustomersAtOnce() {
        List<Long> ids = LongStream.rangeClosed(1, 101).boxed().toList();

        assertThatThrownBy(() -> service.risks(ids)).isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void risk_ofAnUnknownCustomerIsNotFound() {
        when(customerRepository.existsById(9L)).thenReturn(false);

        assertThatThrownBy(() -> service.risk(9L)).isInstanceOf(ResourceNotFoundException.class);
    }
}
