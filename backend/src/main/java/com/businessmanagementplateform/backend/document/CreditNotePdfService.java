package com.businessmanagementplateform.backend.document;

import com.businessmanagementplateform.backend.document.PdfBlocks.Line;
import com.businessmanagementplateform.backend.document.InvoicePdfService.InvoicePdf;
import com.businessmanagementplateform.backend.entity.CreditNote;
import com.businessmanagementplateform.backend.entity.Invoice;
import com.businessmanagementplateform.backend.service.CreditNoteService;
import com.lowagie.text.pdf.PdfPTable;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static com.businessmanagementplateform.backend.document.PdfBlocks.date;
import static com.businessmanagementplateform.backend.document.PdfBlocks.dinars;
import static com.businessmanagementplateform.backend.document.PdfBlocks.percent;
import static com.businessmanagementplateform.backend.document.PdfBlocks.small;
import static com.businessmanagementplateform.backend.document.PdfBlocks.totalRow;

/** Builds the PDF of a credit note, with the number of the invoice it corrects. */
@Service
@RequiredArgsConstructor
public class CreditNotePdfService {

    private final CreditNoteService creditNoteService;
    private final CompanySource companySource;

    @Transactional(readOnly = true)
    public InvoicePdf render(Long invoiceId, Long id, String ownerEmail) {
        CreditNote note = creditNoteService.findVisible(invoiceId, id, ownerEmail);
        Invoice invoice = note.getInvoice();
        byte[] content = PdfBlocks.render("Avoir " + note.getCreditNoteNumber(), document -> {
            document.add(PdfBlocks.header(companySource.current(), "AVOIR", List.of(
                    "N° " + note.getCreditNoteNumber(),
                    "Date : " + date(note.getIssueDate()),
                    "Facture d'origine : " + invoice.getInvoiceNumber() + " du " + date(invoice.getIssueDate()))));
            document.add(PdfBlocks.customerBox("CLIENT", invoice.getOrder().getCustomer()));
            document.add(PdfBlocks.lines(note.getItems().stream()
                    .map(item -> new Line(item.getOrderItem().getProduct().getReference(),
                            item.getOrderItem().getProduct().getName(), item.getQuantity(),
                            item.getOrderItem().getUnitPrice(), item.getSubtotal(), item.getOrderItem().getTaxRate()))
                    .toList()));
            document.add(totals(note));
            document.add(PdfBlocks.amountInWords("Arrêté le présent avoir à la somme de", note.getTotalAmount()));
            document.add(small("Motif : " + note.getReason()));
        });
        return new InvoicePdf("avoir-" + note.getCreditNoteNumber() + ".pdf", content);
    }

    private PdfPTable totals(CreditNote note) {
        PdfPTable table = PdfBlocks.totals();
        totalRow(table, "Total HT", dinars(note.getSubtotal()));
        if (note.getDiscount().signum() > 0) {
            totalRow(table, "Remise", "- " + dinars(note.getDiscount()));
        }
        if (!note.getTaxes().isEmpty()) {
            PdfBlocks.taxRows(table, note.getTaxes());
        }
        if (note.getStampDuty().signum() > 0) {
            totalRow(table, "Timbre fiscal", dinars(note.getStampDuty()));
        }
        PdfBlocks.grandTotalRow(table, "Total de l'avoir TTC", dinars(note.getTotalAmount()));
        if (note.getRefundAmount().signum() > 0) {
            totalRow(table, "Remboursé au client", dinars(note.getRefundAmount()));
        }
        return table;
    }
}
