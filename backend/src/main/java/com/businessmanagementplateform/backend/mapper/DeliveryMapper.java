package com.businessmanagementplateform.backend.mapper;

import java.math.BigDecimal;
import java.time.Instant;
import com.businessmanagementplateform.backend.dto.CourierResponse;
import com.businessmanagementplateform.backend.dto.DeliveryItemResponse;
import com.businessmanagementplateform.backend.dto.DeliveryResponse;
import com.businessmanagementplateform.backend.entity.Customer;
import com.businessmanagementplateform.backend.entity.Delivery;
import com.businessmanagementplateform.backend.entity.OrderItem;
import com.businessmanagementplateform.backend.entity.User;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class DeliveryMapper {

    public DeliveryResponse toResponse(Delivery delivery, List<OrderItem> items, Instant autoCancelAt, BigDecimal amountDue) {
        Customer customer = delivery.getOrder().getCustomer();
        return new DeliveryResponse(
                delivery.getId(),
                delivery.getOrder().getId(),
                delivery.getOrder().getOrderNumber(),
                delivery.getOrder().getStatus().name(),
                customer.getFirstName() + " " + customer.getLastName(),
                customer.getCompany(),
                delivery.getAddress(),
                delivery.getPhone(),
                delivery.getPlannedDate(),
                delivery.getNote(),
                delivery.getCourier().getId(),
                name(delivery.getCourier()),
                delivery.getStartedAt(),
                delivery.getDeliveredAt(),
                delivery.getRecipientName(),
                delivery.getFailedAttempts(),
                delivery.getFailedAt(),
                delivery.getFailureReason() == null ? null : delivery.getFailureReason().name(),
                delivery.getFailureNote(),
                autoCancelAt,
                amountDue,
                items.stream().map(item -> new DeliveryItemResponse(item.getId(),
                        item.getProduct().getReference(), item.getProduct().getName(), item.getQuantity())).toList());
    }

    public CourierResponse toCourier(User user) {
        return new CourierResponse(user.getId(), name(user), user.getPhone());
    }

    private String name(User user) {
        return user.getFirstName() + " " + user.getLastName();
    }
}
