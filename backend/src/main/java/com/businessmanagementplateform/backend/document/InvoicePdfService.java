package com.businessmanagementplateform.backend.document;

import com.businessmanagementplateform.backend.entity.Customer;
import com.businessmanagementplateform.backend.entity.Invoice;
import com.businessmanagementplateform.backend.entity.Order;
import com.businessmanagementplateform.backend.entity.OrderItem;
import com.businessmanagementplateform.backend.enums.InvoiceStatus;
import com.businessmanagementplateform.backend.service.InvoiceService;
import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Builds the PDF of an invoice, ready to be sent to the customer. */
@Service
@RequiredArgsConstructor
public class InvoicePdfService {

    private static final Color ACCENT = new Color(0x1E, 0x3A, 0x5F);
    private static final Color LIGHT = new Color(0xF2, 0xF5, 0xF9);
    private static final Color MUTED = new Color(0x6B, 0x72, 0x80);
    private static final Color DANGER = new Color(0xB4, 0x23, 0x18);

    private static final Font TITLE = font(20, Font.BOLD, ACCENT);
    private static final Font COMPANY = font(15, Font.BOLD, ACCENT);
    private static final Font NORMAL = font(9.5f, Font.NORMAL, Color.BLACK);
    private static final Font BOLD = font(9.5f, Font.BOLD, Color.BLACK);
    private static final Font SMALL = font(8, Font.NORMAL, MUTED);
    private static final Font LABEL = font(8, Font.BOLD, MUTED);
    private static final Font HEADER = font(9, Font.BOLD, Color.WHITE);
    private static final Font TOTAL = font(11, Font.BOLD, Color.WHITE);
    private static final Font CANCELLED = font(13, Font.BOLD, DANGER);

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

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
        return new InvoicePdf("facture-" + invoice.getInvoiceNumber() + ".pdf", build(invoice, paid));
    }

    private byte[] build(Invoice invoice, BigDecimal paid) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 42, 42, 40, 40);
        try {
            PdfWriter.getInstance(document, out);
            document.addTitle("Facture " + invoice.getInvoiceNumber());
            document.addCreator("Business Management Platform");
            document.open();

            document.add(header(invoice));
            if (invoice.getStatus() == InvoiceStatus.CANCELLED) {
                Paragraph cancelled = new Paragraph("FACTURE ANNULÉE", CANCELLED);
                cancelled.setAlignment(Element.ALIGN_RIGHT);
                document.add(cancelled);
            }
            document.add(customer(invoice.getOrder().getCustomer()));
            document.add(lines(invoice.getOrder()));
            document.add(totals(invoice, paid));
            document.add(amountInWords(invoice));
            document.add(footer(invoice));

            document.close();
        } catch (DocumentException ex) {
            throw new IllegalStateException("The PDF of invoice " + invoice.getInvoiceNumber() + " could not be built", ex);
        }
        return out.toByteArray();
    }

    // ---------- blocks ----------

    /** The seller on the left, the invoice number and dates on the right. */
    private PdfPTable header(Invoice invoice) {
        PdfPTable table = table(new float[]{55, 45});
        table.setSpacingAfter(14);

        PdfPCell seller = cell();
        if (!blank(company.name())) {
            seller.addElement(new Paragraph(company.name(), COMPANY));
        }
        for (String line : sellerLines()) {
            seller.addElement(new Paragraph(line, NORMAL));
        }
        table.addCell(seller);

        PdfPCell title = cell();
        title.addElement(right(new Paragraph("FACTURE", TITLE)));
        title.addElement(right(new Paragraph("N° " + invoice.getInvoiceNumber(), BOLD)));
        title.addElement(right(new Paragraph("Date : " + DATE.format(invoice.getIssueDate()), NORMAL)));
        title.addElement(right(new Paragraph("Échéance : " + DATE.format(invoice.getDueDate()), NORMAL)));
        title.addElement(right(new Paragraph("Commande : " + invoice.getOrder().getOrderNumber(), NORMAL)));
        table.addCell(title);
        return table;
    }

    private List<String> sellerLines() {
        List<String> lines = new ArrayList<>();
        addIfPresent(lines, "", company.address());
        addIfPresent(lines, "Matricule fiscal : ", company.taxNumber());
        addIfPresent(lines, "Tél. : ", company.phone());
        addIfPresent(lines, "", company.email());
        return lines;
    }

    /** The "billed to" box. */
    private PdfPTable customer(Customer customer) {
        PdfPTable table = table(new float[]{100});
        table.setWidthPercentage(55);
        table.setHorizontalAlignment(Element.ALIGN_RIGHT);
        table.setSpacingAfter(16);

        PdfPCell box = cell();
        box.setBorder(Rectangle.BOX);
        box.setBorderColor(new Color(0xD1, 0xD5, 0xDB));
        box.setBackgroundColor(LIGHT);
        box.setPadding(8);
        box.addElement(new Paragraph("FACTURÉ À", LABEL));

        String fullName = customer.getFirstName() + " " + customer.getLastName();
        boolean hasCompany = !blank(customer.getCompany());
        box.addElement(new Paragraph(hasCompany ? customer.getCompany() : fullName, BOLD));
        List<String> lines = new ArrayList<>();
        if (hasCompany) {
            lines.add("À l'attention de " + fullName);
        }
        addIfPresent(lines, "", customer.getAddress());
        addIfPresent(lines, "Matricule fiscal : ", customer.getTaxNumber());
        addIfPresent(lines, "", customer.getEmail());
        addIfPresent(lines, "Tél. : ", customer.getPhone());
        for (String line : lines) {
            box.addElement(new Paragraph(line, NORMAL));
        }
        table.addCell(box);
        return table;
    }

    private PdfPTable lines(Order order) {
        PdfPTable table = table(new float[]{16, 42, 9, 16.5f, 16.5f});
        table.setHeaderRows(1);
        table.setSpacingAfter(10);
        for (String title : new String[]{"Réf.", "Désignation", "Qté", "P.U. HT", "Total HT"}) {
            PdfPCell cell = new PdfPCell(new Phrase(title, HEADER));
            cell.setBackgroundColor(ACCENT);
            cell.setBorder(Rectangle.NO_BORDER);
            cell.setPadding(6);
            cell.setHorizontalAlignment(title.equals("Réf.") || title.equals("Désignation")
                    ? Element.ALIGN_LEFT : Element.ALIGN_RIGHT);
            table.addCell(cell);
        }
        int row = 0;
        for (OrderItem item : order.getItems()) {
            Color background = row++ % 2 == 1 ? LIGHT : Color.WHITE;
            table.addCell(line(item.getProduct().getReference(), Element.ALIGN_LEFT, background));
            table.addCell(line(item.getProduct().getName(), Element.ALIGN_LEFT, background));
            table.addCell(line(String.valueOf(item.getQuantity()), Element.ALIGN_RIGHT, background));
            table.addCell(line(money(item.getUnitPrice()), Element.ALIGN_RIGHT, background));
            table.addCell(line(money(item.getSubtotal()), Element.ALIGN_RIGHT, background));
        }
        return table;
    }

    private PdfPTable totals(Invoice invoice, BigDecimal paid) {
        PdfPTable table = table(new float[]{60, 40});
        table.setWidthPercentage(48);
        table.setHorizontalAlignment(Element.ALIGN_RIGHT);
        table.setSpacingAfter(14);

        BigDecimal discount = invoice.getDiscount();
        totalRow(table, "Total HT", money(invoice.getSubtotal()) + " DT");
        if (discount.signum() > 0) {
            totalRow(table, "Remise", "- " + money(discount) + " DT");
            totalRow(table, "Net HT", money(invoice.getSubtotal().subtract(discount)) + " DT");
        }
        totalRow(table, "TVA (" + percent(invoice.getTaxRate()) + ")", money(invoice.getTaxAmount()) + " DT");
        if (invoice.getStampDuty().signum() > 0) {
            totalRow(table, "Timbre fiscal", money(invoice.getStampDuty()) + " DT");
        }

        PdfPCell label = new PdfPCell(new Phrase("Total TTC", TOTAL));
        PdfPCell value = new PdfPCell(new Phrase(money(invoice.getTotalAmount()) + " DT", TOTAL));
        for (PdfPCell cell : new PdfPCell[]{label, value}) {
            cell.setBackgroundColor(ACCENT);
            cell.setBorder(Rectangle.NO_BORDER);
            cell.setPadding(7);
        }
        value.setHorizontalAlignment(Element.ALIGN_RIGHT);
        table.addCell(label);
        table.addCell(value);

        if (invoice.getStatus() != InvoiceStatus.CANCELLED && paid.signum() > 0) {
            BigDecimal remaining = invoice.getTotalAmount().subtract(paid).max(BigDecimal.ZERO);
            totalRow(table, "Déjà payé", money(paid) + " DT");
            totalRow(table, "Reste à payer", money(remaining) + " DT");
        }
        return table;
    }

    private Paragraph amountInWords(Invoice invoice) {
        Paragraph paragraph = new Paragraph();
        paragraph.add(new Chunk("Arrêtée la présente facture à la somme de : ", NORMAL));
        paragraph.add(new Chunk(AmountInWords.dinars(invoice.getTotalAmount()) + ".", BOLD));
        paragraph.setSpacingAfter(18);
        return paragraph;
    }

    private Paragraph footer(Invoice invoice) {
        Paragraph footer = new Paragraph();
        footer.add(new Paragraph("Conditions de paiement : à régler au plus tard le "
                + DATE.format(invoice.getDueDate()) + ".", SMALL));
        if (!blank(company.bankAccount())) {
            footer.add(new Paragraph("Règlement par virement : RIB " + company.bankAccount(), SMALL));
        }
        footer.add(new Paragraph("Merci de votre confiance.", SMALL));
        return footer;
    }

    // ---------- helpers ----------

    private void totalRow(PdfPTable table, String label, String value) {
        PdfPCell left = new PdfPCell(new Phrase(label, NORMAL));
        PdfPCell right = new PdfPCell(new Phrase(value, BOLD));
        for (PdfPCell cell : new PdfPCell[]{left, right}) {
            cell.setBorder(Rectangle.BOTTOM);
            cell.setBorderColor(new Color(0xE5, 0xE7, 0xEB));
            cell.setPadding(5);
        }
        right.setHorizontalAlignment(Element.ALIGN_RIGHT);
        table.addCell(left);
        table.addCell(right);
    }

    private PdfPCell line(String text, int alignment, Color background) {
        PdfPCell cell = new PdfPCell(new Phrase(text == null ? "" : text, NORMAL));
        cell.setHorizontalAlignment(alignment);
        cell.setBackgroundColor(background);
        cell.setBorder(Rectangle.BOTTOM);
        cell.setBorderColor(new Color(0xE5, 0xE7, 0xEB));
        cell.setPadding(5);
        return cell;
    }

    private static PdfPTable table(float[] widths) {
        PdfPTable table = new PdfPTable(widths);
        table.setWidthPercentage(100);
        return table;
    }

    private static PdfPCell cell() {
        PdfPCell cell = new PdfPCell();
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setPadding(0);
        return cell;
    }

    private static Paragraph right(Paragraph paragraph) {
        paragraph.setAlignment(Element.ALIGN_RIGHT);
        return paragraph;
    }

    private static void addIfPresent(List<String> lines, String prefix, String value) {
        if (!blank(value)) {
            lines.add(prefix + value);
        }
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static Font font(float size, int style, Color color) {
        return FontFactory.getFont(FontFactory.HELVETICA, size, style, color);
    }

    /** 1234.5 gives "1 234,500" (a plain space: the standard PDF fonts have no narrow one). */
    static String money(BigDecimal amount) {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.FRANCE);
        symbols.setGroupingSeparator(' ');
        symbols.setDecimalSeparator(',');
        return new DecimalFormat("#,##0.000", symbols).format(amount.setScale(3, RoundingMode.HALF_UP));
    }

    /** 19.00 gives "19 %", 13.50 gives "13,5 %". */
    static String percent(BigDecimal rate) {
        return rate.stripTrailingZeros().toPlainString().replace('.', ',') + " %";
    }
}
