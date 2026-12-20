package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.enums.DeliveryFailureReason;
import com.businessmanagementplateform.backend.dto.AssignDeliveryRequest;
import com.businessmanagementplateform.backend.dto.CourierResponse;
import com.businessmanagementplateform.backend.dto.DeliveryResponse;
import com.businessmanagementplateform.backend.dto.FailDeliveryRequest;
import com.businessmanagementplateform.backend.dto.PageResponse;
import com.businessmanagementplateform.backend.entity.Delivery;
import com.businessmanagementplateform.backend.entity.Order;
import com.businessmanagementplateform.backend.entity.OrderItem;
import com.businessmanagementplateform.backend.entity.User;
import com.businessmanagementplateform.backend.enums.OrderStatus;
import com.businessmanagementplateform.backend.enums.RoleType;
import com.businessmanagementplateform.backend.enums.UserStatus;
import com.businessmanagementplateform.backend.exception.ConflictException;
import com.businessmanagementplateform.backend.exception.ErrorCode;
import com.businessmanagementplateform.backend.exception.ResourceNotFoundException;
import com.businessmanagementplateform.backend.mapper.DeliveryMapper;
import com.businessmanagementplateform.backend.repository.DeliveryRepository;
import com.businessmanagementplateform.backend.repository.DeliverySpecifications;
import com.businessmanagementplateform.backend.repository.OrderRepository;
import com.businessmanagementplateform.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Deliveries: a manager gives a confirmed order to a courier, who then marks it on the way and delivered.
 * The progress is the status of the order itself, so every move goes through {@link OrderService#changeStatus}.
 */
@Service
@RequiredArgsConstructor
public class DeliveryService {

    /** An order can be given to a courier, or to another one, until it is delivered. */
    private static final Set<OrderStatus> OPEN = Set.of(OrderStatus.CONFIRMED, OrderStatus.SHIPPED);

    private final DeliveryRepository deliveryRepository;
    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final OrderService orderService;
    private final DeliveryMapper deliveryMapper;

    /** Gives an order to a courier, or changes the delivery already planned. */
    @Transactional
    public DeliveryResponse assign(Long orderId, AssignDeliveryRequest request) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with id " + orderId));
        if (!OPEN.contains(order.getStatus())) {
            throw new ConflictException(ErrorCode.ORDER_NOT_DELIVERABLE,
                    "Only CONFIRMED or SHIPPED orders can be given to a courier, current status: " + order.getStatus());
        }

        User courier = userRepository.findById(request.courierId())
                .filter(user -> user.getRole().getName() == RoleType.COURIER && user.getStatus() == UserStatus.ACTIVE)
                .orElseThrow(() -> new ConflictException(ErrorCode.INVALID_COURIER,
                        "Not an active courier: " + request.courierId()));

        String address = firstNonBlank(request.address(), order.getCustomer().getAddress());
        if (address == null) {
            throw new ConflictException(ErrorCode.DELIVERY_ADDRESS_REQUIRED,
                    "The customer has no address: a delivery address is required");
        }

        Delivery delivery = deliveryRepository.findByOrderId(orderId)
                .orElseGet(() -> Delivery.builder().order(order).build());
        delivery.setCourier(courier);
        delivery.setAddress(address);
        delivery.setPhone(firstNonBlank(request.phone(), order.getCustomer().getPhone()));
        delivery.setPlannedDate(request.plannedDate());
        delivery.setNote(firstNonBlank(request.note(), null));
        delivery.clearFailure();
        return toResponse(deliveryRepository.saveAndFlush(delivery));
    }

    /** The delivery of an order, if any; with an owner filter (employee), only for one of his orders. */
    @Transactional(readOnly = true)
    public Optional<DeliveryResponse> findByOrder(Long orderId, String ownerEmail) {
        // Checks that the order exists and may be seen.
        orderService.findById(orderId, ownerEmail);
        return deliveryRepository.findByOrderId(orderId).map(this::toResponse);
    }

    /** The deliveries still to make (earliest planned first) or done (latest first); a courier only sees his own. */
    @Transactional(readOnly = true)
    public PageResponse<DeliveryResponse> findAll(boolean delivered, String courierEmail, Pageable pageable) {
        Set<OrderStatus> statuses = delivered ? Set.of(OrderStatus.DELIVERED) : OPEN;
        // PostgreSQL puts the deliveries without planned date last in an ascending sort.
        Sort sort = delivered
                ? Sort.by(Sort.Order.desc("deliveredAt"), Sort.Order.desc("id"))
                : Sort.by(Sort.Order.asc("plannedDate"), Sort.Order.asc("id"));
        Page<Delivery> page = deliveryRepository.findAll(DeliverySpecifications.search(statuses, courierEmail),
                PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), sort));

        List<Long> orderIds = page.map(delivery -> delivery.getOrder().getId()).getContent();
        Map<Long, List<OrderItem>> items = orderIds.isEmpty() ? Map.of()
                : orderRepository.findItems(orderIds).stream()
                        .collect(Collectors.groupingBy(item -> item.getOrder().getId()));
        return PageResponse.from(page.map(delivery ->
                deliveryMapper.toResponse(delivery, items.getOrDefault(delivery.getOrder().getId(), List.of()))));
    }

    /** The courier leaves with the goods: the order becomes SHIPPED. */
    @Transactional
    public DeliveryResponse start(Long id, String courierEmail) {
        Delivery delivery = lockOwn(id, courierEmail);
        delivery.clearFailure();
        orderService.changeStatus(delivery.getOrder().getId(), OrderStatus.SHIPPED, courierEmail);
        return toResponse(delivery);
    }

    /** The goods were received: the order becomes DELIVERED, with the name of who received them. */
    @Transactional
    public DeliveryResponse complete(Long id, String recipientName, String courierEmail) {
        Delivery delivery = lockOwn(id, courierEmail);
        orderService.changeStatus(delivery.getOrder().getId(), OrderStatus.DELIVERED, courierEmail);
        delivery.setRecipientName(recipientName.trim());
        return toResponse(deliveryRepository.saveAndFlush(delivery));
    }

    /** The goods could not be delivered: they come back, and the delivery waits to be planned again. */
    @Transactional
    public DeliveryResponse fail(Long id, FailDeliveryRequest request, String courierEmail) {
        Delivery delivery = lockOwn(id, courierEmail);
        orderService.returnToConfirmed(delivery.getOrder().getId());
        return toResponse(recordFailure(delivery, request.reason(), request.note()));
    }

    /**
     * Same, reported by a manager: the courier forgot, or the order was shipped without any courier
     * (there is then nothing to note, the order only comes back).
     */
    @Transactional
    public void failByManager(Long orderId, FailDeliveryRequest request) {
        orderService.returnToConfirmed(orderId);
        deliveryRepository.findByOrderId(orderId)
                .ifPresent(delivery -> recordFailure(delivery, request.reason(), request.note()));
    }

    private Delivery recordFailure(Delivery delivery, DeliveryFailureReason reason, String note) {
        delivery.setStartedAt(null);
        delivery.setFailedAttempts(delivery.getFailedAttempts() + 1);
        delivery.setFailedAt(Instant.now());
        delivery.setFailureReason(reason);
        delivery.setFailureNote(firstNonBlank(note, null));
        return deliveryRepository.saveAndFlush(delivery);
    }

    @Transactional(readOnly = true)
    public List<CourierResponse> couriers() {
        return userRepository
                .findByRoleNameAndStatusOrderByFirstNameAscLastNameAsc(RoleType.COURIER, UserStatus.ACTIVE).stream()
                .map(deliveryMapper::toCourier)
                .toList();
    }

    /**
     * The delivery of this courier, its order locked first: a manager cannot give it to someone else meanwhile.
     * The delivery of another courier is answered "not found", so that its existence is not revealed.
     */
    private Delivery lockOwn(Long id, String courierEmail) {
        Long orderId = deliveryRepository.findOrderId(id).orElseThrow(() -> notFound(id));
        orderRepository.findByIdForUpdate(orderId).orElseThrow(() -> notFound(id));
        return deliveryRepository.findById(id)
                .filter(delivery -> delivery.getCourier().getEmail().equalsIgnoreCase(courierEmail))
                .orElseThrow(() -> notFound(id));
    }

    private static ResourceNotFoundException notFound(Long id) {
        return new ResourceNotFoundException("Delivery not found with id " + id);
    }

    private DeliveryResponse toResponse(Delivery delivery) {
        return deliveryMapper.toResponse(delivery, delivery.getOrder().getItems());
    }

    private static String firstNonBlank(String value, String fallback) {
        if (value != null && !value.isBlank()) {
            return value.trim();
        }
        return fallback == null || fallback.isBlank() ? null : fallback.trim();
    }
}
