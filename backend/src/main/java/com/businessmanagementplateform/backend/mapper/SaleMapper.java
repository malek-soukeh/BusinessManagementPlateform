package com.businessmanagementplateform.backend.mapper;

import com.businessmanagementplateform.backend.dto.SaleCustomerResponse;
import com.businessmanagementplateform.backend.dto.SaleItemResponse;
import com.businessmanagementplateform.backend.dto.SalePaymentResponse;
import com.businessmanagementplateform.backend.dto.TaxLineResponse;
import com.businessmanagementplateform.backend.dto.SaleResponse;
import com.businessmanagementplateform.backend.entity.Customer;
import com.businessmanagementplateform.backend.entity.Invoice;
import com.businessmanagementplateform.backend.entity.Order;
import com.businessmanagementplateform.backend.entity.OrderItem;
import com.businessmanagementplateform.backend.entity.Payment;
import com.businessmanagementplateform.backend.enums.InvoiceStatus;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;

@Component
public class SaleMapper {

    /** @param payments empty when there was nothing to pay */
    public SaleResponse toResponse(Invoice invoice, List<OrderItem> items, List<Payment> payments) {
        Order order = invoice.getOrder();
        List<Payment> sorted = payments.stream().sorted(Comparator.comparing(Payment::getId,
                Comparator.nullsLast(Comparator.naturalOrder()))).toList();
        Payment first = sorted.isEmpty() ? null : sorted.get(0);
        List<SalePaymentResponse> parts = sorted.stream().map(SaleMapper::toPayment).toList();
        BigDecimal change = parts.stream().map(SalePaymentResponse::changeDue).filter(java.util.Objects::nonNull)
                .reduce(BigDecimal::add).orElse(null);
        return new SaleResponse(
                order.getId(),
                order.getOrderNumber(),
                invoice.getId(),
                invoice.getInvoiceNumber(),
                order.getOrderDate(),
                order.getCreatedBy().getFirstName() + " " + order.getCreatedBy().getLastName(),
                name(order.getCustomer()),
                order.getCustomer().isWalkIn(),
                items.stream().map(SaleMapper::toItem).toList(),
                invoice.getSubtotal(),
                invoice.getDiscount() == null ? BigDecimal.ZERO : invoice.getDiscount(),
                invoice.getTaxRate(),
                TaxLineResponse.of(invoice.getTaxes()),
                invoice.getTaxAmount(),
                invoice.getStampDuty(),
                invoice.getTotalAmount(),
                parts,
                change,
                invoice.getStatus() == InvoiceStatus.CANCELLED,
                first == null ? null : first.getRefundedAt(),
                first == null ? null : first.getRefundReason(),
                order.getCancelApprovedBy() == null ? null
                        : order.getCancelApprovedBy().getFirstName() + " " + order.getCancelApprovedBy().getLastName());
    }

    public SaleCustomerResponse toCustomer(Customer customer) {
        return new SaleCustomerResponse(customer.getId(), name(customer), customer.getCompany());
    }

    private static SaleItemResponse toItem(OrderItem item) {
        return new SaleItemResponse(item.getProduct().getId(), item.getProduct().getReference(),
                item.getProduct().getName(), item.getQuantity(), item.getUnitPrice(),
                item.getDiscountRate() == null ? BigDecimal.ZERO : item.getDiscountRate(), item.getSubtotal(),
                item.getTaxRate());
    }

    private static SalePaymentResponse toPayment(Payment payment) {
        BigDecimal received = payment.getCashReceived();
        return new SalePaymentResponse(payment.getMethod().name(), payment.getAmount(), received,
                received == null ? null : received.subtract(payment.getAmount()));
    }

    private static String name(Customer customer) {
        return customer.getFirstName() + " " + customer.getLastName();
    }
}
