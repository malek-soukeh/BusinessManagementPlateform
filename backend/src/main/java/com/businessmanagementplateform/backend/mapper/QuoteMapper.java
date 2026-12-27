package com.businessmanagementplateform.backend.mapper;

import com.businessmanagementplateform.backend.dto.OrderItemResponse;
import com.businessmanagementplateform.backend.dto.QuoteResponse;
import com.businessmanagementplateform.backend.dto.QuoteSummaryResponse;
import com.businessmanagementplateform.backend.entity.Customer;
import com.businessmanagementplateform.backend.entity.Order;
import com.businessmanagementplateform.backend.entity.Quote;
import com.businessmanagementplateform.backend.entity.QuoteItem;
import com.businessmanagementplateform.backend.dto.TaxLineResponse;
import com.businessmanagementplateform.backend.service.Vat;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
public class QuoteMapper {

    public QuoteResponse toResponse(Quote quote) {
        Order order = quote.getOrder();
        Vat.Breakdown vat = vat(quote);
        BigDecimal tax = vat.tax();
        return new QuoteResponse(
                quote.getId(),
                quote.getQuoteNumber(),
                quote.getCustomer().getId(),
                customerName(quote.getCustomer()),
                quote.getIssueDate(),
                quote.getValidUntil(),
                quote.getStatus().name(),
                quote.getTotalAmount(),
                vat.singleRate(),
                TaxLineResponse.of(vat.lines()),
                tax,
                quote.getTotalAmount().add(tax),
                quote.getNotes(),
                order == null ? null : order.getId(),
                order == null ? null : order.getOrderNumber(),
                quote.getCreatedBy().getEmail(),
                quote.getItems().stream().map(this::toItemResponse).toList(),
                quote.getCreatedAt(),
                quote.getUpdatedAt());
    }

    public QuoteSummaryResponse toSummary(Quote quote) {
        Order order = quote.getOrder();
        return new QuoteSummaryResponse(
                quote.getId(),
                quote.getQuoteNumber(),
                quote.getCustomer().getId(),
                customerName(quote.getCustomer()),
                quote.getIssueDate(),
                quote.getValidUntil(),
                quote.getStatus().name(),
                quote.getTotalAmount(),
                quote.getTotalAmount().add(taxAmount(quote)),
                order == null ? null : order.getId(),
                order == null ? null : order.getOrderNumber(),
                quote.getCreatedBy().getEmail());
    }

    /** VAT of the quote, by rate (no discount on a quote). */
    public static Vat.Breakdown vat(Quote quote) {
        return Vat.of(quote.getItems().stream().map(item -> new Vat.Base(item.getTaxRate(), item.getSubtotal())).toList(), null);
    }

    public static BigDecimal taxAmount(Quote quote) {
        return vat(quote).tax();
    }

    private OrderItemResponse toItemResponse(QuoteItem item) {
        return new OrderItemResponse(
                item.getId(),
                item.getProduct().getId(),
                item.getProduct().getReference(),
                item.getProduct().getName(),
                item.getQuantity(),
                item.getUnitPrice(),
                item.getSubtotal(), 0, item.getTaxRate());
    }

    private String customerName(Customer customer) {
        return customer.getFirstName() + " " + customer.getLastName();
    }
}
