package com.businessmanagementplateform.backend.mapper;

import com.businessmanagementplateform.backend.dto.OrderItemResponse;
import com.businessmanagementplateform.backend.dto.QuoteResponse;
import com.businessmanagementplateform.backend.dto.QuoteSummaryResponse;
import com.businessmanagementplateform.backend.entity.Customer;
import com.businessmanagementplateform.backend.entity.Order;
import com.businessmanagementplateform.backend.entity.Quote;
import com.businessmanagementplateform.backend.entity.QuoteItem;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Component
public class QuoteMapper {

    public QuoteResponse toResponse(Quote quote) {
        Order order = quote.getOrder();
        BigDecimal tax = taxAmount(quote);
        return new QuoteResponse(
                quote.getId(),
                quote.getQuoteNumber(),
                quote.getCustomer().getId(),
                customerName(quote.getCustomer()),
                quote.getIssueDate(),
                quote.getValidUntil(),
                quote.getStatus().name(),
                quote.getTotalAmount(),
                quote.getTaxRate(),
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

    /** VAT of the quote: total excluding tax times its rate, rounded to the millime. */
    public static BigDecimal taxAmount(Quote quote) {
        return quote.getTotalAmount().multiply(quote.getTaxRate())
                .divide(BigDecimal.valueOf(100), 3, RoundingMode.HALF_UP);
    }

    private OrderItemResponse toItemResponse(QuoteItem item) {
        return new OrderItemResponse(
                item.getId(),
                item.getProduct().getId(),
                item.getProduct().getReference(),
                item.getProduct().getName(),
                item.getQuantity(),
                item.getUnitPrice(),
                item.getSubtotal(), 0);
    }

    private String customerName(Customer customer) {
        return customer.getFirstName() + " " + customer.getLastName();
    }
}
