package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.dto.CreateCreditNoteRequest;
import com.businessmanagementplateform.backend.dto.CreditNoteResponse;
import com.businessmanagementplateform.backend.entity.CreditNote;
import com.businessmanagementplateform.backend.entity.CreditNoteItem;
import com.businessmanagementplateform.backend.entity.Invoice;
import com.businessmanagementplateform.backend.entity.Order;
import com.businessmanagementplateform.backend.entity.OrderItem;
import com.businessmanagementplateform.backend.entity.User;
import com.businessmanagementplateform.backend.enums.InvoiceStatus;
import com.businessmanagementplateform.backend.enums.OrderStatus;
import com.businessmanagementplateform.backend.exception.ConflictException;
import com.businessmanagementplateform.backend.exception.ErrorCode;
import com.businessmanagementplateform.backend.exception.ResourceNotFoundException;
import com.businessmanagementplateform.backend.repository.CreditNoteRepository;
import com.businessmanagementplateform.backend.repository.InvoiceRepository;
import com.businessmanagementplateform.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Returns after the delivery. The invoice stays as it was issued: a credit note lowers what the customer owes,
 * and gives back what he had already paid beyond that.
 */
@Service
@RequiredArgsConstructor
public class CreditNoteService {

    private final CreditNoteRepository creditNoteRepository;
    private final InvoiceRepository invoiceRepository;
    private final UserRepository userRepository;
    private final InvoiceService invoiceService;
    private final OrderService orderService;
    private final Clock clock;

    /** The amounts of a credit note, all with 3 decimals. */
    private record Amounts(BigDecimal subtotal, BigDecimal discount, BigDecimal tax, BigDecimal stamp) {

        BigDecimal total() {
            return subtotal.subtract(discount).add(tax).add(stamp);
        }
    }

    @Transactional
    public CreditNoteResponse create(Long invoiceId, CreateCreditNoteRequest request, String userEmail) {
        // Two returns on the same invoice wait for each other: no unit can be credited twice.
        Invoice invoice = invoiceRepository.findByIdForUpdate(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found with id " + invoiceId));
        Order order = invoice.getOrder();
        if (invoice.getStatus() == InvoiceStatus.CANCELLED || order.getStatus() != OrderStatus.DELIVERED) {
            throw new ConflictException(ErrorCode.INVOICE_NOT_CREDITABLE,
                    "Only an active invoice of a delivered order can be credited: " + invoice.getInvoiceNumber());
        }
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        LocalDate today = LocalDate.now(clock);
        CreditNote note = CreditNote.builder().invoice(invoice).issueDate(today).reason(request.reason().trim())
                .restocked(request.restock()).createdBy(user).build();
        Map<Long, Integer> returned = takeBack(note, order, request.items());

        Amounts amounts = amounts(invoice, note);
        BigDecimal total = amounts.total();
        note.setSubtotal(amounts.subtotal());
        note.setDiscount(amounts.discount());
        note.setTaxAmount(amounts.tax());
        note.setStampDuty(amounts.stamp());
        note.setTotalAmount(total);
        invoice.setCreditedAmount(invoice.getCreditedAmount().add(total));

        BigDecimal paid = invoiceService.paidAmount(invoiceId);
        BigDecimal refund = paid.subtract(invoice.getRefundedAmount()).subtract(invoice.getNetTotal())
                .max(BigDecimal.ZERO).setScale(3, RoundingMode.HALF_UP);
        if (refund.signum() > 0 && request.refundMethod() == null) {
            throw new ConflictException(ErrorCode.REFUND_METHOD_REQUIRED,
                    "The customer must be given back " + refund + ": a refund method is required");
        }
        note.setRefundAmount(refund);
        note.setRefundMethod(refund.signum() > 0 ? request.refundMethod() : null);
        invoice.setRefundedAmount(invoice.getRefundedAmount().add(refund));
        invoice.refreshPaymentState(paid, today);

        note.setCreditNoteNumber(String.format("AV-%d-%05d", today.getYear(), creditNoteRepository.nextSequence()));
        if (request.restock()) {
            orderService.restock(order, returned, "Credit note " + note.getCreditNoteNumber(), user);
        }
        invoiceRepository.saveAndFlush(invoice);
        return toResponse(creditNoteRepository.saveAndFlush(note));
    }

    @Transactional(readOnly = true)
    public List<CreditNoteResponse> findByInvoice(Long invoiceId, String ownerEmail) {
        invoiceService.findVisible(invoiceId, ownerEmail);
        return creditNoteRepository.findByInvoiceIdOrderByIdDesc(invoiceId).stream()
                .map(CreditNoteService::toResponse).toList();
    }

    /** The credit note, when the user may see its invoice. To be called inside a transaction. */
    @Transactional(readOnly = true)
    public CreditNote findVisible(Long invoiceId, Long id, String ownerEmail) {
        invoiceService.findVisible(invoiceId, ownerEmail);
        return creditNoteRepository.findByIdAndInvoiceId(id, invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException("Credit note not found with id " + id));
    }

    /** Marks the units as returned on the order and lists them on the note. Returns the quantity per product. */
    private Map<Long, Integer> takeBack(CreditNote note, Order order, List<CreateCreditNoteRequest.Item> items) {
        Map<Long, OrderItem> lines = order.getItems().stream()
                .collect(Collectors.toMap(OrderItem::getId, Function.identity()));
        // The same line sent twice counts for the sum.
        Map<Long, Integer> quantities = items.stream().collect(Collectors.toMap(
                CreateCreditNoteRequest.Item::orderItemId, CreateCreditNoteRequest.Item::quantity, Math::addExact));

        quantities.forEach((lineId, quantity) -> {
            OrderItem line = lines.get(lineId);
            if (line == null) {
                throw new ResourceNotFoundException("Order line not found with id " + lineId);
            }
            int left = line.getQuantity() - line.getReturnedQuantity();
            if (quantity > left) {
                throw new ConflictException(ErrorCode.RETURN_QUANTITY_TOO_HIGH,
                        "Cannot return " + quantity + " of " + line.getProduct().getReference() + ": " + left + " left");
            }
            line.setReturnedQuantity(line.getReturnedQuantity() + quantity);
            note.addItem(CreditNoteItem.builder().orderItem(line).quantity(quantity)
                    .subtotal(money(line.getUnitPrice().multiply(BigDecimal.valueOf(quantity)))).build());
        });
        return quantities.entrySet().stream().collect(Collectors.toMap(
                entry -> lines.get(entry.getKey()).getProduct().getId(), Map.Entry::getValue, Integer::sum));
    }

    /**
     * The returned lines with their share of the discount and their VAT. The last return takes what is left of
     * the invoice instead, stamp duty included: the credit notes then add up to the invoice exactly.
     */
    private Amounts amounts(Invoice invoice, CreditNote note) {
        boolean everythingIsBack = invoice.getOrder().getItems().stream()
                .allMatch(line -> line.getReturnedQuantity().equals(line.getQuantity()));
        if (everythingIsBack) {
            BigDecimal subtotal = invoice.getSubtotal();
            BigDecimal discount = invoice.getDiscount();
            BigDecimal tax = invoice.getTaxAmount();
            for (CreditNote earlier : creditNoteRepository.findByInvoiceIdOrderByIdDesc(invoice.getId())) {
                subtotal = subtotal.subtract(earlier.getSubtotal());
                discount = discount.subtract(earlier.getDiscount());
                tax = tax.subtract(earlier.getTaxAmount());
            }
            return new Amounts(subtotal, discount, tax, invoice.getStampDuty());
        }

        BigDecimal subtotal = note.getItems().stream().map(CreditNoteItem::getSubtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        // Rounded down, so that the shares of several returns never exceed the whole.
        BigDecimal discount = invoice.getSubtotal().signum() == 0 ? money(BigDecimal.ZERO)
                : invoice.getDiscount().multiply(subtotal).divide(invoice.getSubtotal(), 3, RoundingMode.DOWN);
        BigDecimal tax = invoice.getSubtotal().compareTo(invoice.getDiscount()) == 0 ? money(BigDecimal.ZERO)
                : invoice.getTaxAmount().multiply(subtotal).divide(invoice.getSubtotal(), 3, RoundingMode.DOWN);
        return new Amounts(money(subtotal), discount, tax, money(BigDecimal.ZERO));
    }

    private static CreditNoteResponse toResponse(CreditNote note) {
        return new CreditNoteResponse(note.getId(), note.getCreditNoteNumber(), note.getInvoice().getId(),
                note.getIssueDate(), note.getReason(), note.isRestocked(), note.getTotalAmount(), note.getRefundAmount(),
                note.getRefundMethod() == null ? null : note.getRefundMethod().name(), note.getCreatedBy().getEmail(),
                note.getItems().stream().map(item -> new CreditNoteResponse.Item(
                        item.getOrderItem().getProduct().getReference(), item.getOrderItem().getProduct().getName(),
                        item.getQuantity(), item.getSubtotal())).toList());
    }

    private static BigDecimal money(BigDecimal amount) {
        return amount.setScale(3, RoundingMode.HALF_UP);
    }
}
