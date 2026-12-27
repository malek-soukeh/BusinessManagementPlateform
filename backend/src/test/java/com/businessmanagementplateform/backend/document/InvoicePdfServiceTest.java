package com.businessmanagementplateform.backend.document;

import com.businessmanagementplateform.backend.document.InvoicePdfService.InvoicePdf;
import com.businessmanagementplateform.backend.entity.Customer;
import com.businessmanagementplateform.backend.entity.Invoice;
import com.businessmanagementplateform.backend.entity.Order;
import com.businessmanagementplateform.backend.entity.OrderItem;
import com.businessmanagementplateform.backend.entity.Product;
import com.businessmanagementplateform.backend.entity.User;
import com.businessmanagementplateform.backend.enums.InvoiceStatus;
import com.businessmanagementplateform.backend.enums.OrderStatus;
import com.businessmanagementplateform.backend.enums.PaymentStatus;
import com.businessmanagementplateform.backend.exception.ResourceNotFoundException;
import com.businessmanagementplateform.backend.service.InvoiceService;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InvoicePdfServiceTest {

    private static final CompanyProperties COMPANY = new CompanyProperties("TechDistrib SARL",
            "12 rue de Marseille, Tunis", "1234567/A/M/000", "+216 71 000 000", "contact@techdistrib.tn",
            "08 006 0123456789012 34");

    @Mock
    private InvoiceService invoiceService;

    private Invoice invoice(InvoiceStatus status) {
        Customer customer = Customer.builder().id(3L).firstName("Ahmed").lastName("Ben Ali")
                .company("Info Plus").address("5 avenue Habib Bourguiba, Sfax").taxNumber("7654321/B")
                .email("ahmed@infoplus.tn").phone("+216 98 000 000").build();
        Order order = Order.builder().id(5L).orderNumber("ORD-2026-00005").customer(customer)
                .orderDate(Instant.now()).status(OrderStatus.CONFIRMED).totalAmount(new BigDecimal("1000.000"))
                .createdBy(User.builder().id(1L).email("admin@techdistrib.tn").build()).build();
        order.addItem(OrderItem.builder().taxRate(new BigDecimal("19.00"))
                .product(Product.builder().taxRate(new BigDecimal("19.00")).id(7L).reference("PC001").name("Laptop Dell").build())
                .quantity(2).unitPrice(new BigDecimal("500.000")).subtotal(new BigDecimal("1000.000")).build());
        return Invoice.builder().id(9L).invoiceNumber("INV-2026-00009").order(order)
                .issueDate(LocalDate.of(2026, 11, 12)).dueDate(LocalDate.of(2026, 12, 12))
                .subtotal(new BigDecimal("1000.000")).discount(new BigDecimal("100.000"))
                .taxRate(new BigDecimal("19.00")).taxAmount(new BigDecimal("171.000"))
                .taxes(new java.util.ArrayList<>(java.util.List.of(new com.businessmanagementplateform.backend.entity.TaxLine(
                        new BigDecimal("19.00"), new BigDecimal("900.000"), new BigDecimal("171.000")))))
                .stampDuty(new BigDecimal("1.000")).totalAmount(new BigDecimal("1072.000"))
                .status(status).paymentStatus(PaymentStatus.PARTIALLY_PAID).build();
    }

    private String text(byte[] pdf) throws IOException {
        PdfReader reader = new PdfReader(pdf);
        try {
            StringBuilder text = new StringBuilder();
            PdfTextExtractor extractor = new PdfTextExtractor(reader);
            for (int page = 1; page <= reader.getNumberOfPages(); page++) {
                text.append(extractor.getTextFromPage(page)).append('\n');
            }
            return text.toString();
        } finally {
            reader.close();
        }
    }

    @Test
    void render_buildsAReadyToSendInvoice() throws IOException {
        when(invoiceService.findVisible(9L, null)).thenReturn(invoice(InvoiceStatus.ISSUED));
        when(invoiceService.paidAmount(9L)).thenReturn(new BigDecimal("500.000"));

        InvoicePdf pdf = new InvoicePdfService(invoiceService, () -> COMPANY).render(9L, null);

        assertThat(pdf.fileName()).isEqualTo("facture-INV-2026-00009.pdf");
        assertThat(new String(pdf.content(), 0, 5)).isEqualTo("%PDF-");
        String text = text(pdf.content());
        assertThat(text).contains(
                // seller and customer
                "TechDistrib SARL", "Matricule fiscal : 1234567/A/M/000",
                "Info Plus", "À l'attention de Ahmed Ben Ali", "Matricule fiscal : 7654321/B",
                // references and dates
                "FACTURE", "N° INV-2026-00009", "Date : 12/11/2026", "ORD-2026-00005",
                // lines and totals
                "Laptop Dell", "PC001", "500,000", "1 000,000",
                "Remise", "Net HT", "900,000", "TVA (19 %)", "171,000", "Timbre fiscal", "1,000",
                "Total TTC", "1 072,000 DT", "Déjà payé", "Reste à payer", "572,000 DT",
                // amount in words and payment
                "Mille soixante-douze dinars", "RIB 08 006 0123456789012 34");
        assertThat(text).doesNotContain("ANNULÉE");
    }

    @Test
    void render_marksACancelledInvoice_andShowsNoPayment() throws IOException {
        when(invoiceService.findVisible(9L, null)).thenReturn(invoice(InvoiceStatus.CANCELLED));
        when(invoiceService.paidAmount(9L)).thenReturn(new BigDecimal("0.000"));

        String text = text(new InvoicePdfService(invoiceService, () -> COMPANY).render(9L, null).content());

        assertThat(text).contains("FACTURE ANNULÉE").doesNotContain("Reste à payer");
    }

    @Test
    void render_leavesOutWhatTheCompanyDidNotFillIn() throws IOException {
        when(invoiceService.findVisible(9L, null)).thenReturn(invoice(InvoiceStatus.ISSUED));
        when(invoiceService.paidAmount(9L)).thenReturn(new BigDecimal("0.000"));
        CompanyProperties empty = new CompanyProperties("", null, null, null, null, null);

        String text = text(new InvoicePdfService(invoiceService, () -> empty).render(9L, null).content());

        assertThat(text).contains("FACTURE", "Total TTC").doesNotContain("RIB", "Déjà payé", "1234567");
    }

    @Test
    void render_refusesAnInvoiceTheUserMayNotSee() {
        when(invoiceService.findVisible(9L, "other@techdistrib.tn"))
                .thenThrow(new ResourceNotFoundException("Invoice not found with id 9"));

        assertThatThrownBy(() -> new InvoicePdfService(invoiceService, () -> COMPANY).render(9L, "other@techdistrib.tn"))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoMoreInteractions(invoiceService);
    }

    @Test
    void formats_useTheFrenchConventions() {
        assertThat(PdfBlocks.money(new BigDecimal("1234567.5"))).isEqualTo("1 234 567,500");
        assertThat(PdfBlocks.percent(new BigDecimal("19.00"))).isEqualTo("19 %");
        assertThat(PdfBlocks.percent(new BigDecimal("13.50"))).isEqualTo("13,5 %");
    }
}
