package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.dto.CreatePaymentRequest;
import com.businessmanagementplateform.backend.dto.PaymentResponse;
import com.businessmanagementplateform.backend.entity.Invoice;
import com.businessmanagementplateform.backend.entity.Order;
import com.businessmanagementplateform.backend.enums.InvoiceStatus;
import com.businessmanagementplateform.backend.enums.PaymentMethod;
import com.businessmanagementplateform.backend.repository.InvoiceRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DeliveryPaymentServiceTest {

    private static final String EMAIL = "livreur@techdistrib.tn";

    @Mock
    private InvoiceRepository invoiceRepository;
    @Mock
    private InvoiceService invoiceService;
    @Mock
    private PaymentService paymentService;
    @InjectMocks
    private DeliveryPaymentService service;

    private final Order order = Order.builder().id(5L).totalAmount(new BigDecimal("200.000")).build();

    private void givenInvoice(InvoiceStatus status, String paid) {
        when(invoiceRepository.findFirstByOrderIdOrderByIdDesc(5L)).thenReturn(Optional.of(
                Invoice.builder().id(4L).status(status).totalAmount(new BigDecimal("239.000")).build()));
        if (paid != null) {
            when(invoiceService.paidAmount(4L)).thenReturn(new BigDecimal(paid));
        }
    }

    @Test
    void collect_recordsWhatIsLeftToPay() {
        givenInvoice(InvoiceStatus.ISSUED, "39.000");

        service.collect(order, PaymentMethod.CARD, EMAIL);

        verify(paymentService).record(4L, new CreatePaymentRequest(new BigDecimal("200.000"), PaymentMethod.CARD, null), EMAIL);
    }

    @Test
    void collect_recordsNothing_withoutInvoiceOrWhenAlreadyPaid() {
        when(invoiceRepository.findFirstByOrderIdOrderByIdDesc(5L)).thenReturn(Optional.empty());
        assertThat(service.collect(order, PaymentMethod.CASH, EMAIL)).isEmpty();

        givenInvoice(InvoiceStatus.PAID, null);
        assertThat(service.collect(order, PaymentMethod.CASH, EMAIL)).isEmpty();
        verifyNoInteractions(paymentService);
    }

    @Test
    void amountDue_isTheRestOfTheInvoice_orTheInvoiceToCome() {
        givenInvoice(InvoiceStatus.ISSUED, "39.000");
        assertThat(service.amountDue(order)).isEqualByComparingTo("200.000");

        when(invoiceRepository.findFirstByOrderIdOrderByIdDesc(5L)).thenReturn(Optional.empty());
        when(invoiceService.stampDuty()).thenReturn(new BigDecimal("1.000"));
        when(invoiceService.totals(new BigDecimal("200.000"), new BigDecimal("1.000"))).thenReturn(
                new InvoiceService.Totals(null, null, null, new BigDecimal("239.000")));
        assertThat(service.amountDue(order)).isEqualByComparingTo("239.000");
    }

    @Test
    void cancelInvoice_cancelsTheValidPaymentsThenTheInvoice() {
        givenInvoice(InvoiceStatus.ISSUED, null);
        PaymentResponse valid = mock(PaymentResponse.class);
        when(valid.id()).thenReturn(9L);
        PaymentResponse cancelled = mock(PaymentResponse.class);
        when(cancelled.refundedAt()).thenReturn(Instant.parse("2026-12-19T10:00:00Z"));
        when(paymentService.findByInvoice(4L, null)).thenReturn(List.of(valid, cancelled));

        service.cancelInvoice(order, "Annulée", EMAIL);

        verify(paymentService).cancel(4L, 9L, "Annulée", EMAIL);
        verify(paymentService, never()).cancel(4L, null, "Annulée", EMAIL);
        verify(invoiceService).cancel(4L);
    }
}
