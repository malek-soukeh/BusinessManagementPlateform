package com.businessmanagementplateform.backend.document;

import com.businessmanagementplateform.backend.document.PdfBlocks.Line;
import com.businessmanagementplateform.backend.entity.Quote;
import com.businessmanagementplateform.backend.enums.QuoteStatus;
import com.businessmanagementplateform.backend.mapper.QuoteMapper;
import com.businessmanagementplateform.backend.service.Vat;
import com.businessmanagementplateform.backend.service.QuoteService;
import com.lowagie.text.Element;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static com.businessmanagementplateform.backend.document.PdfBlocks.blank;
import static com.businessmanagementplateform.backend.document.PdfBlocks.date;
import static com.businessmanagementplateform.backend.document.PdfBlocks.dinars;
import static com.businessmanagementplateform.backend.document.PdfBlocks.percent;
import static com.businessmanagementplateform.backend.document.PdfBlocks.small;
import static com.businessmanagementplateform.backend.document.PdfBlocks.totalRow;

/** Builds the PDF of a quote, with the "bon pour accord" box the customer signs. */
@Service
@RequiredArgsConstructor
public class QuotePdfService {

    private final QuoteService quoteService;
    private final CompanySource companySource;

    public record QuotePdf(String fileName, byte[] content) {
    }

    /** The PDF of a quote the user may see (an employee only his own). */
    @Transactional(readOnly = true)
    public QuotePdf render(Long quoteId, String ownerEmail) {
        Quote quote = quoteService.findVisible(quoteId, ownerEmail);
        Vat.Breakdown vat = QuoteMapper.vat(quote);
        BigDecimal tax = vat.tax();
        BigDecimal totalWithTax = quote.getTotalAmount().add(tax);

        CompanyProperties company = companySource.current();
        byte[] content = PdfBlocks.render("Devis " + quote.getQuoteNumber(), document -> {
            List<String> references = new ArrayList<>(List.of(
                    "N° " + quote.getQuoteNumber(),
                    "Date : " + date(quote.getIssueDate()),
                    "Valable jusqu'au : " + date(quote.getValidUntil())));
            if (quote.getOrder() != null) {
                references.add("Commande : " + quote.getOrder().getOrderNumber());
            }
            document.add(PdfBlocks.header(company, "DEVIS", references));
            String warning = warning(quote.getStatus());
            if (warning != null) {
                document.add(PdfBlocks.warning(warning));
            }
            document.add(PdfBlocks.customerBox("DESTINATAIRE", quote.getCustomer()));
            document.add(PdfBlocks.lines(quote.getItems().stream()
                    .map(item -> new Line(item.getProduct().getReference(), item.getProduct().getName(),
                            item.getQuantity(), item.getUnitPrice(), item.getSubtotal(), item.getTaxRate()))
                    .toList()));

            PdfPTable totals = PdfBlocks.totals();
            totalRow(totals, "Total HT", dinars(quote.getTotalAmount()));
            PdfBlocks.taxRows(totals, vat.lines());
            PdfBlocks.grandTotalRow(totals, "Total TTC", dinars(totalWithTax));
            document.add(totals);

            document.add(PdfBlocks.amountInWords("Arrêté le présent devis à la somme de", totalWithTax));
            if (!blank(quote.getNotes())) {
                Paragraph notes = new Paragraph("Conditions : " + quote.getNotes(), PdfBlocks.NORMAL);
                notes.setSpacingAfter(14);
                document.add(notes);
            }
            document.add(agreementBox());
            document.add(small("Offre valable jusqu'au " + date(quote.getValidUntil())
                    + ". Montant TTC hors timbre fiscal, ajouté sur la facture."));
            if (!blank(company.bankAccount())) {
                document.add(small("Règlement par virement : RIB " + company.bankAccount()));
            }
        });
        return new QuotePdf("devis-" + quote.getQuoteNumber() + ".pdf", content);
    }

    private static String warning(QuoteStatus status) {
        return switch (status) {
            case REJECTED -> "DEVIS REFUSÉ";
            case EXPIRED -> "DEVIS EXPIRÉ";
            default -> null;
        };
    }

    /** The box where the customer writes "bon pour accord", the date, and signs. */
    private static PdfPTable agreementBox() {
        PdfPTable table = PdfBlocks.table(new float[]{100});
        table.setWidthPercentage(48);
        table.setHorizontalAlignment(Element.ALIGN_RIGHT);
        table.setSpacingAfter(16);
        PdfPCell box = PdfBlocks.cell();
        box.setBorder(Rectangle.BOX);
        box.setBorderColor(PdfBlocks.MUTED);
        box.setPadding(8);
        box.setMinimumHeight(80);
        box.addElement(new Paragraph("BON POUR ACCORD", PdfBlocks.LABEL));
        box.addElement(new Paragraph("Date, signature et cachet du client :", PdfBlocks.SMALL));
        table.addCell(box);
        return table;
    }
}
