package com.businessmanagementplateform.backend.document;

import com.businessmanagementplateform.backend.document.QuotePdfService.QuotePdf;
import com.businessmanagementplateform.backend.entity.Customer;
import com.businessmanagementplateform.backend.entity.Order;
import com.businessmanagementplateform.backend.entity.Product;
import com.businessmanagementplateform.backend.entity.Quote;
import com.businessmanagementplateform.backend.entity.QuoteItem;
import com.businessmanagementplateform.backend.entity.User;
import com.businessmanagementplateform.backend.enums.QuoteStatus;
import com.businessmanagementplateform.backend.exception.ResourceNotFoundException;
import com.businessmanagementplateform.backend.service.QuoteService;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QuotePdfServiceTest {

    private static final CompanyProperties COMPANY = new CompanyProperties("TechDistrib SARL",
            "12 rue de Marseille, Tunis", "1234567/A/M/000", null, null, null);

    @Mock
    private QuoteService quoteService;

    private Quote quote(QuoteStatus status, String notes) {
        Customer customer = Customer.builder().id(3L).firstName("Ahmed").lastName("Ben Ali")
                .company("Info Plus").build();
        Quote quote = Quote.builder().id(9L).quoteNumber("DEV-2026-00009").customer(customer)
                .issueDate(LocalDate.of(2026, 11, 20)).validUntil(LocalDate.of(2026, 12, 20)).status(status)
                .totalAmount(new BigDecimal("1000.000")).taxRate(new BigDecimal("19.00")).notes(notes)
                .createdBy(User.builder().id(1L).email("employee@techdistrib.tn").build()).build();
        quote.addItem(QuoteItem.builder().taxRate(new BigDecimal("19.00")).product(Product.builder().taxRate(new BigDecimal("19.00")).reference("PC001").name("Laptop Dell").build())
                .quantity(2).unitPrice(new BigDecimal("500.000")).subtotal(new BigDecimal("1000.000")).build());
        return quote;
    }

    private String text(byte[] pdf) throws IOException {
        PdfReader reader = new PdfReader(pdf);
        try {
            return new PdfTextExtractor(reader).getTextFromPage(1);
        } finally {
            reader.close();
        }
    }

    @Test
    void render_buildsAQuoteToSign() throws IOException {
        when(quoteService.findVisible(9L, null)).thenReturn(quote(QuoteStatus.SENT, "Livraison sous 10 jours."));

        QuotePdf pdf = new QuotePdfService(quoteService, () -> COMPANY).render(9L, null);

        assertThat(pdf.fileName()).isEqualTo("devis-DEV-2026-00009.pdf");
        assertThat(text(pdf.content())).contains(
                "TechDistrib SARL", "DEVIS", "N° DEV-2026-00009", "Date : 20/11/2026",
                "Valable jusqu'au : 20/12/2026", "DESTINATAIRE", "Info Plus", "Laptop Dell",
                "Total HT", "1 000,000 DT", "TVA (19 %)", "190,000 DT", "Total TTC", "1 190,000 DT",
                "Arrêté le présent devis à la somme de", "Mille cent quatre-vingt-dix dinars",
                "Conditions : Livraison sous 10 jours.", "BON POUR ACCORD", "hors timbre fiscal")
                .doesNotContain("REFUSÉ", "EXPIRÉ", "Commande :");
    }

    @Test
    void render_showsTheOrderOfAConvertedQuote() throws IOException {
        Quote quote = quote(QuoteStatus.CONVERTED, null);
        quote.setOrder(Order.builder().id(12L).orderNumber("ORD-2026-00012").build());
        when(quoteService.findVisible(9L, null)).thenReturn(quote);

        assertThat(text(new QuotePdfService(quoteService, () -> COMPANY).render(9L, null).content()))
                .contains("Commande : ORD-2026-00012").doesNotContain("Conditions :");
    }

    @Test
    void render_marksARejectedOrExpiredQuote() throws IOException {
        when(quoteService.findVisible(9L, null)).thenReturn(quote(QuoteStatus.REJECTED, null));
        assertThat(text(new QuotePdfService(quoteService, () -> COMPANY).render(9L, null).content())).contains("DEVIS REFUSÉ");

        when(quoteService.findVisible(9L, null)).thenReturn(quote(QuoteStatus.EXPIRED, null));
        assertThat(text(new QuotePdfService(quoteService, () -> COMPANY).render(9L, null).content())).contains("DEVIS EXPIRÉ");
    }

    @Test
    void render_refusesAQuoteTheUserMayNotSee() {
        when(quoteService.findVisible(9L, "other@techdistrib.tn"))
                .thenThrow(new ResourceNotFoundException("Quote not found with id 9"));

        assertThatThrownBy(() -> new QuotePdfService(quoteService, () -> COMPANY).render(9L, "other@techdistrib.tn"))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
