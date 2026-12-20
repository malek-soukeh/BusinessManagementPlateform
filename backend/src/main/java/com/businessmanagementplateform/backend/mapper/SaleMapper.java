package com.businessmanagementplateform.backend.mapper;

import com.businessmanagementplateform.backend.dto.SaleCustomerResponse;
import com.businessmanagementplateform.backend.dto.SaleResponse;
import com.businessmanagementplateform.backend.entity.Customer;
import com.businessmanagementplateform.backend.entity.Invoice;
import com.businessmanagementplateform.backend.entity.Order;
import com.businessmanagementplateform.backend.entity.OrderItem;
import com.businessmanagementplateform.backend.entity.Payment;
import com.businessmanagementplateform.backend.enums.InvoiceStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

@Component
@RequiredArgsConstructor
public class SaleMapper {

    private final OrderMapper orderMapper;

    /** @param payment null when there was nothing to pay */
    public SaleResponse toResponse(Invoice invoice, List<OrderItem> items, Payment payment) {
        Order order = invoice.getOrder();
        BigDecimal received = payment == null ? null : payment.getCashReceived();
        return new SaleResponse(
                order.getId(),
                order.getOrderNumber(),
                invoice.getId(),
                invoice.getInvoiceNumber(),
                order.getOrderDate(),
                order.getCreatedBy().getFirstName() + " " + order.getCreatedBy().getLastName(),
                name(order.getCustomer()),
                order.getCustomer().isWalkIn(),
                items.stream().map(orderMapper::toItemResponse).toList(),
                invoice.getSubtotal(),
                invoice.getTaxRate(),
                invoice.getTaxAmount(),
                invoice.getStampDuty(),
                invoice.getTotalAmount(),
                payment == null ? null : payment.getMethod().name(),
                received,
                received == null ? null : received.subtract(payment.getAmount()),
                invoice.getStatus() == InvoiceStatus.CANCELLED,
                payment == null ? null : payment.getRefundedAt(),
                payment == null ? null : payment.getRefundReason());
    }

    public SaleCustomerResponse toCustomer(Customer customer) {
        return new SaleCustomerResponse(customer.getId(), name(customer), customer.getCompany());
    }

    private static String name(Customer customer) {
        return customer.getFirstName() + " " + customer.getLastName();
    }
}
