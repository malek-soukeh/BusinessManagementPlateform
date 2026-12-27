package com.businessmanagementplateform.backend.document;

import com.businessmanagementplateform.backend.entity.Customer;
import com.businessmanagementplateform.backend.entity.Supplier;
import com.businessmanagementplateform.backend.entity.TaxLine;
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

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Layout shared by the PDF documents (invoices, quotes): same header, boxes, tables and totals. */
final class PdfBlocks {

    static final Color ACCENT = new Color(0x1E, 0x3A, 0x5F);
    static final Color LIGHT = new Color(0xF2, 0xF5, 0xF9);
    static final Color MUTED = new Color(0x6B, 0x72, 0x80);
    static final Color DANGER = new Color(0xB4, 0x23, 0x18);
    private static final Color RULE = new Color(0xE5, 0xE7, 0xEB);
    private static final Color BORDER = new Color(0xD1, 0xD5, 0xDB);

    static final Font TITLE = font(20, Font.BOLD, ACCENT);
    static final Font COMPANY = font(15, Font.BOLD, ACCENT);
    static final Font NORMAL = font(9.5f, Font.NORMAL, Color.BLACK);
    static final Font BOLD = font(9.5f, Font.BOLD, Color.BLACK);
    static final Font SMALL = font(8, Font.NORMAL, MUTED);
    static final Font LABEL = font(8, Font.BOLD, MUTED);
    static final Font HEADER = font(9, Font.BOLD, Color.WHITE);
    static final Font TOTAL = font(11, Font.BOLD, Color.WHITE);
    static final Font WARNING = font(13, Font.BOLD, DANGER);

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** One line of the table of a document. */
    record Line(String reference, String name, int quantity, BigDecimal unitPrice, BigDecimal subtotal, BigDecimal taxRate) {
    }

    /** The content of a document, added block after block. */
    @FunctionalInterface
    interface Content {
        void addTo(Document document) throws DocumentException;
    }

    private PdfBlocks() {
    }

    /** An A4 document with its title, built by {@code content}. */
    static byte[] render(String title, Content content) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 42, 42, 40, 40);
        try {
            PdfWriter.getInstance(document, out);
            document.addTitle(title);
            document.addCreator("Business Management Platform");
            document.open();
            content.addTo(document);
            document.close();
        } catch (DocumentException ex) {
            throw new IllegalStateException("The PDF \"" + title + "\" could not be built", ex);
        }
        return out.toByteArray();
    }

    /** The seller on the left; the title of the document and its references on the right. */
    static PdfPTable header(CompanyProperties company, String title, List<String> references) {
        PdfPTable table = table(new float[]{55, 45});
        table.setSpacingAfter(14);

        PdfPCell seller = cell();
        if (!blank(company.name())) {
            seller.addElement(new Paragraph(company.name(), COMPANY));
        }
        List<String> lines = new ArrayList<>();
        addIfPresent(lines, "", company.address());
        addIfPresent(lines, "Matricule fiscal : ", company.taxNumber());
        addIfPresent(lines, "Tél. : ", company.phone());
        addIfPresent(lines, "", company.email());
        for (String line : lines) {
            seller.addElement(new Paragraph(line, NORMAL));
        }
        table.addCell(seller);

        PdfPCell right = cell();
        right.addElement(right(new Paragraph(title, TITLE)));
        for (int i = 0; i < references.size(); i++) {
            right.addElement(right(new Paragraph(references.get(i), i == 0 ? BOLD : NORMAL)));
        }
        table.addCell(right);
        return table;
    }

    /** A warning in red under the header, e.g. "FACTURE ANNULÉE". */
    static Paragraph warning(String text) {
        Paragraph warning = new Paragraph(text, WARNING);
        warning.setAlignment(Element.ALIGN_RIGHT);
        return warning;
    }

    /** The box of the customer, under a label such as "FACTURÉ À". */
    static PdfPTable customerBox(String label, Customer customer) {
        String fullName = customer.getFirstName() + " " + customer.getLastName();
        boolean hasCompany = !blank(customer.getCompany());
        List<String> lines = new ArrayList<>();
        if (hasCompany) {
            lines.add("À l'attention de " + fullName);
        }
        addIfPresent(lines, "", customer.getAddress());
        addIfPresent(lines, "Matricule fiscal : ", customer.getTaxNumber());
        addIfPresent(lines, "", customer.getEmail());
        addIfPresent(lines, "Tél. : ", customer.getPhone());
        return partyBox(label, hasCompany ? customer.getCompany() : fullName, lines);
    }

    /** The box of the supplier of a purchase order. */
    static PdfPTable supplierBox(String label, Supplier supplier) {
        List<String> lines = new ArrayList<>();
        addIfPresent(lines, "À l'attention de ", supplier.getContactName());
        addIfPresent(lines, "", supplier.getAddress());
        addIfPresent(lines, "Matricule fiscal : ", supplier.getTaxNumber());
        addIfPresent(lines, "", supplier.getEmail());
        addIfPresent(lines, "Tél. : ", supplier.getPhone());
        return partyBox(label, supplier.getName(), lines);
    }

    private static PdfPTable partyBox(String label, String name, List<String> lines) {
        PdfPTable table = table(new float[]{100});
        table.setWidthPercentage(55);
        table.setHorizontalAlignment(Element.ALIGN_RIGHT);
        table.setSpacingAfter(16);

        PdfPCell box = cell();
        box.setBorder(Rectangle.BOX);
        box.setBorderColor(BORDER);
        box.setBackgroundColor(LIGHT);
        box.setPadding(8);
        box.addElement(new Paragraph(label, LABEL));
        box.addElement(new Paragraph(name, BOLD));
        for (String line : lines) {
            box.addElement(new Paragraph(line, NORMAL));
        }
        table.addCell(box);
        return table;
    }

    static PdfPTable lines(List<Line> lines) {
        PdfPTable table = table(new float[]{15, 38, 8, 9, 15, 15});
        table.setHeaderRows(1);
        table.setSpacingAfter(10);
        String[] titles = {"Réf.", "Désignation", "Qté", "TVA", "P.U. HT", "Total HT"};
        for (int i = 0; i < titles.length; i++) {
            PdfPCell cell = new PdfPCell(new Phrase(titles[i], HEADER));
            cell.setBackgroundColor(ACCENT);
            cell.setBorder(Rectangle.NO_BORDER);
            cell.setPadding(6);
            cell.setHorizontalAlignment(i < 2 ? Element.ALIGN_LEFT : Element.ALIGN_RIGHT);
            table.addCell(cell);
        }
        int row = 0;
        for (Line line : lines) {
            Color background = row++ % 2 == 1 ? LIGHT : Color.WHITE;
            table.addCell(lineCell(line.reference(), Element.ALIGN_LEFT, background));
            table.addCell(lineCell(line.name(), Element.ALIGN_LEFT, background));
            table.addCell(lineCell(String.valueOf(line.quantity()), Element.ALIGN_RIGHT, background));
            table.addCell(lineCell(line.taxRate() == null ? "" : percent(line.taxRate()), Element.ALIGN_RIGHT, background));
            table.addCell(lineCell(money(line.unitPrice()), Element.ALIGN_RIGHT, background));
            table.addCell(lineCell(money(line.subtotal()), Element.ALIGN_RIGHT, background));
        }
        return table;
    }

    /** An empty table of totals, on the right half of the page; filled with the methods below. */
    static PdfPTable totals() {
        PdfPTable table = table(new float[]{60, 40});
        table.setWidthPercentage(48);
        table.setHorizontalAlignment(Element.ALIGN_RIGHT);
        table.setSpacingAfter(14);
        return table;
    }

    static void totalRow(PdfPTable table, String label, String value) {
        PdfPCell left = new PdfPCell(new Phrase(label, NORMAL));
        PdfPCell right = new PdfPCell(new Phrase(value, BOLD));
        for (PdfPCell cell : new PdfPCell[]{left, right}) {
            cell.setBorder(Rectangle.BOTTOM);
            cell.setBorderColor(RULE);
            cell.setPadding(5);
        }
        right.setHorizontalAlignment(Element.ALIGN_RIGHT);
        table.addCell(left);
        table.addCell(right);
    }

    /** The highlighted row of the total to pay. */
    /** One row of VAT per rate; with several rates, each says on which amount excluding tax. */
    static void taxRows(PdfPTable table, List<TaxLine> taxes) {
        if (taxes.size() == 1) {
            totalRow(table, "TVA (" + percent(taxes.get(0).getRate()) + ")", dinars(taxes.get(0).getTaxAmount()));
            return;
        }
        for (TaxLine tax : taxes) {
            totalRow(table, "TVA " + percent(tax.getRate()) + " sur " + money(tax.getTaxable()), dinars(tax.getTaxAmount()));
        }
    }

    static void grandTotalRow(PdfPTable table, String label, String value) {
        PdfPCell left = new PdfPCell(new Phrase(label, TOTAL));
        PdfPCell right = new PdfPCell(new Phrase(value, TOTAL));
        for (PdfPCell cell : new PdfPCell[]{left, right}) {
            cell.setBackgroundColor(ACCENT);
            cell.setBorder(Rectangle.NO_BORDER);
            cell.setPadding(7);
        }
        right.setHorizontalAlignment(Element.ALIGN_RIGHT);
        table.addCell(left);
        table.addCell(right);
    }

    /** "Arrêtée la présente facture à la somme de : Mille ... dinars." */
    static Paragraph amountInWords(String sentence, BigDecimal amount) {
        Paragraph paragraph = new Paragraph();
        paragraph.add(new Chunk(sentence + " : ", NORMAL));
        paragraph.add(new Chunk(AmountInWords.dinars(amount) + ".", BOLD));
        paragraph.setSpacingAfter(18);
        return paragraph;
    }

    static Paragraph small(String text) {
        return new Paragraph(text, SMALL);
    }

    // ---------- formats ----------

    /** 1234.5 gives "1 234,500" (a plain space: the standard PDF fonts have no narrow one). */
    static String money(BigDecimal amount) {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.FRANCE);
        symbols.setGroupingSeparator(' ');
        symbols.setDecimalSeparator(',');
        return new DecimalFormat("#,##0.000", symbols).format(amount.setScale(3, RoundingMode.HALF_UP));
    }

    /** "1 234,500 DT" */
    static String dinars(BigDecimal amount) {
        return money(amount) + " DT";
    }

    /** 19.00 gives "19 %", 13.50 gives "13,5 %". */
    static String percent(BigDecimal rate) {
        return rate.stripTrailingZeros().toPlainString().replace('.', ',') + " %";
    }

    static String date(LocalDate date) {
        return DATE.format(date);
    }

    static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    // ---------- helpers ----------

    private static PdfPCell lineCell(String text, int alignment, Color background) {
        PdfPCell cell = new PdfPCell(new Phrase(text == null ? "" : text, NORMAL));
        cell.setHorizontalAlignment(alignment);
        cell.setBackgroundColor(background);
        cell.setBorder(Rectangle.BOTTOM);
        cell.setBorderColor(RULE);
        cell.setPadding(5);
        return cell;
    }

    static PdfPTable table(float[] widths) {
        PdfPTable table = new PdfPTable(widths);
        table.setWidthPercentage(100);
        return table;
    }

    static PdfPCell cell() {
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

    private static Font font(float size, int style, Color color) {
        return FontFactory.getFont(FontFactory.HELVETICA, size, style, color);
    }
}
