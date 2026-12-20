package com.businessmanagementplateform.backend.document;

import com.businessmanagementplateform.backend.document.PdfBlocks.Line;
import com.businessmanagementplateform.backend.entity.Invoice;
import com.businessmanagementplateform.backend.enums.InvoiceStatus;
import com.businessmanagementplateform.backend.service.InvoiceService;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.PdfPTable;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static com.businessmanagementplateform.backend.document.PdfBlocks.blank;
import static com.businessmanagementplateform.backend.document.PdfBlocks.date;
import static com.businessmanagementplateform.backend.document.PdfBlocks.dinars;
import static com.businessmanagementplateform.backend.document.PdfBlocks.percent;
import static com.businessmanagementplateform.backend.document.PdfBlocks.small;
import static com.businessmanagementplateform.backend.document.PdfBlocks.totalRow;

/** Builds the PDF of an invoice, ready to be sent to the customer. */
@Service
@RequiredArgsConstructor
public class InvoicePdfService {

    private final InvoiceService invoiceService;
    private final CompanyProperties company;

    /** The file to download: its name and its bytes. */
    public record InvoicePdf(String fileName, byte[] content) {
    }

    /** The PDF of an invoice the user may see (same rule as {@link InvoiceService#findById}). */
    @Transactional(readOnly = true)
    public InvoicePdf render(Long invoiceId, String ownerEmail) {
        Invoice invoice = invoiceService.findVisible(invoiceId, ownerEmail);
        BigDecimal paid = invoiceService.paidAmount(invoiceId);
        byte[] content = PdfBlocks.render("Facture " + invoice.getInvoiceNumber(), document -> {
            document.add(PdfBlocks.header(company, "FACTURE", List.of(
                    "N° " + invoice.getInvoiceNumber(),
                    "Date : " + date(invoice.getIssueDate()),
                    "Échéance : " + date(invoice.getDueDate()),
                    "Commande : " + invoice.getOrder().getOrderNumber())));
            if (invoice.getStatus() == InvoiceStatus.CANCELLED) {
                document.add(PdfBlocks.warning("FACTURE ANNULÉE"));
            }
            document.add(PdfBlocks.customerBox("FACTURÉ À", invoice.getOrder().getCustomer()));
            document.add(PdfBlocks.lines(invoice.getOrder().getItems().stream()
                    .map(item -> new Line(item.getProduct().getReference(), item.getProduct().getName(),
                            item.getQuantity(), item.getUnitPrice(), item.getSubtotal()))
                    .toList()));
            document.add(totals(invoice, paid));
            document.add(PdfBlocks.amountInWords("Arrêtée la présente facture à la somme de", invoice.getTotalAmount()));
            document.add(footer(invoice));
        });
        return new InvoicePdf("facture-" + invoice.getInvoiceNumber() + ".pdf", content);
    }

    private PdfPTable totals(Invoice invoice, BigDecimal paid) {
        PdfPTable table = PdfBlocks.totals();
        BigDecimal discount = invoice.getDiscount();
        totalRow(table, "Total HT", dinars(invoice.getSubtotal()));
        if (discount.signum() > 0) {
            totalRow(table, "Remise", "- " + dinars(discount));
            totalRow(table, "Net HT", dinars(invoice.getSubtotal().subtract(discount)));
        }
        totalRow(table, "TVA (" + percent(invoice.getTaxRate()) + ")", dinars(invoice.getTaxAmount()));
        if (invoice.getStampDuty().signum() > 0) {
            totalRow(table, "Timbre fiscal", dinars(invoice.getStampDuty()));
        }
        PdfBlocks.grandTotalRow(table, "Total TTC", dinars(invoice.getTotalAmount()));

        boolean credited = invoice.getCreditedAmount().signum() > 0;
        if (invoice.getStatus() != InvoiceStatus.CANCELLED && (paid.signum() > 0 || credited)) {
            if (credited) {
                totalRow(table, "Avoirs", "- " + dinars(invoice.getCreditedAmount()));
            }
            totalRow(table, "Déjà payé", dinars(paid.subtract(invoice.getRefundedAmount())));
            totalRow(table, "Reste à payer", dinars(invoice.getNetTotal().subtract(paid).max(BigDecimal.ZERO)));
        }
        return table;
    }

    private Paragraph footer(Invoice invoice) {
        Paragraph footer = new Paragraph();
        footer.add(small("Conditions de paiement : à régler au plus tard le " + date(invoice.getDueDate()) + "."));
        if (!blank(company.bankAccount())) {
            footer.add(small("Règlement par virement : RIB " + company.bankAccount()));
        }
        footer.add(small("Merci de votre confiance."));
        return footer;
    }
}
