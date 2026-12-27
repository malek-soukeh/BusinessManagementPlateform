package com.businessmanagementplateform.backend.document;

import com.businessmanagementplateform.backend.document.PdfBlocks.Line;
import com.businessmanagementplateform.backend.entity.PurchaseOrder;
import com.businessmanagementplateform.backend.enums.PurchaseOrderStatus;
import com.businessmanagementplateform.backend.service.PurchaseOrderService;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.PdfPTable;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

import static com.businessmanagementplateform.backend.document.PdfBlocks.blank;
import static com.businessmanagementplateform.backend.document.PdfBlocks.date;
import static com.businessmanagementplateform.backend.document.PdfBlocks.dinars;
import static com.businessmanagementplateform.backend.document.PdfBlocks.totalRow;

/** The purchase order to send to the supplier, excluding tax. */
@Service
@RequiredArgsConstructor
public class PurchaseOrderPdfService {

    private final PurchaseOrderService purchaseOrderService;
    private final CompanySource companySource;

    public record PurchaseOrderPdf(String fileName, byte[] content) {
    }

    @Transactional(readOnly = true)
    public PurchaseOrderPdf render(Long id) {
        PurchaseOrder order = purchaseOrderService.get(id);
        byte[] content = PdfBlocks.render("Bon de commande " + order.getOrderNumber(), document -> {
            List<String> references = new ArrayList<>(List.of(
                    "N° " + order.getOrderNumber(),
                    "Date : " + date(order.getOrderDate())));
            if (order.getExpectedDate() != null) {
                references.add("Livraison souhaitée : " + date(order.getExpectedDate()));
            }
            document.add(PdfBlocks.header(companySource.current(), "BON DE COMMANDE", references));
            if (order.getStatus() == PurchaseOrderStatus.CANCELLED) {
                document.add(PdfBlocks.warning("BON DE COMMANDE ANNULÉ"));
            }
            document.add(PdfBlocks.supplierBox("FOURNISSEUR", order.getSupplier()));
            document.add(PdfBlocks.lines(order.getItems().stream()
                    .map(item -> new Line(item.getProduct().getReference(), item.getProduct().getName(),
                            item.getQuantity(), item.getUnitCost(), item.getSubtotal(), null))
                    .toList()));
            PdfPTable totals = PdfBlocks.totals();
            totalRow(totals, "Total HT", dinars(order.getTotalAmount()));
            document.add(totals);
            if (!blank(order.getNotes())) {
                Paragraph notes = new Paragraph("Conditions : " + order.getNotes(), PdfBlocks.NORMAL);
                notes.setSpacingAfter(14);
                document.add(notes);
            }
            document.add(PdfBlocks.small("Merci de rappeler le numéro du bon de commande sur le bon de livraison et la facture."));
        });
        return new PurchaseOrderPdf("bon-de-commande-" + order.getOrderNumber() + ".pdf", content);
    }
}
