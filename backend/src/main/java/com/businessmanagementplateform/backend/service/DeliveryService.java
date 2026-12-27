package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.dto.RefuseDeliveryRequest;
import com.businessmanagementplateform.backend.dto.CreateCreditNoteRequest;
import com.businessmanagementplateform.backend.dto.CreditNoteResponse;
import com.businessmanagementplateform.backend.dto.InvoiceResponse;
import com.businessmanagementplateform.backend.entity.Invoice;
import com.businessmanagementplateform.backend.enums.PaymentMethod;
import com.businessmanagementplateform.backend.event.DeliveryFailedEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import java.math.BigDecimal;
import java.time.Clock;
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
@Slf4j
public class DeliveryService {

    /** An order can be given to a courier, or to another one, until it is delivered. */
    private static final Set<OrderStatus> OPEN = Set.of(OrderStatus.CONFIRMED, OrderStatus.SHIPPED);

    private final DeliveryRepository deliveryRepository;
    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final OrderService orderService;
    private final DeliveryMapper deliveryMapper;
    private final DeliveryRules rules;
    private final DeliveryPaymentService deliveryPayments;
    private final InvoiceService invoiceService;
    private final CreditNoteService creditNoteService;
    private final ApplicationEventPublisher events;
    private final Clock clock;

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
                toResponse(delivery, items.getOrDefault(delivery.getOrder().getId(), List.of()))));
    }

    /** The courier leaves with the goods: the order becomes SHIPPED. */
    @Transactional
    public DeliveryResponse start(Long id, String courierEmail) {
        Delivery delivery = lockOwn(id, courierEmail);
        delivery.clearFailure();
        orderService.changeStatus(delivery.getOrder().getId(), OrderStatus.SHIPPED, courierEmail);
        return toResponse(delivery);
    }

    /**
     * The goods were received: the order becomes DELIVERED, with the name of who received them.
     *
     * @param paidWith how the customer paid the courier, in full
     */
    @Transactional
    public DeliveryResponse complete(Long id, String recipientName, PaymentMethod paidWith, String courierEmail) {
        Delivery delivery = lockOwn(id, courierEmail);
        orderService.changeStatus(delivery.getOrder().getId(), OrderStatus.DELIVERED, courierEmail, paidWith);
        delivery.setRecipientName(recipientName.trim());
        return toResponse(deliveryRepository.saveAndFlush(delivery));
    }

    /**
     * The customer refuses part of the goods at the door: the order keeps the rest, which is then delivered and
     * invoiced as usual. Refused once the order is invoiced: the goods are then delivered, and a return made.
     */
    @Transactional
    public DeliveryResponse refuse(Long id, RefuseDeliveryRequest request, String courierEmail) {
        Delivery delivery = lockOwn(id, courierEmail);
        Order order = delivery.getOrder();
        if (order.getStatus() != OrderStatus.SHIPPED) {
            throw new ConflictException(ErrorCode.DELIVERY_NOT_ON_THE_WAY,
                    "Only a delivery on the way can be partly refused: " + order.getOrderNumber());
        }
        if (deliveryPayments.activeInvoice(order.getId()).isPresent()) {
            throw new ConflictException(ErrorCode.REFUSAL_AFTER_INVOICE, "The order " + order.getOrderNumber()
                    + " is already invoiced: deliver it, then record a return");
        }
        Map<Long, Integer> refused = request.items().stream().collect(Collectors.toMap(
                RefuseDeliveryRequest.Item::orderItemId, RefuseDeliveryRequest.Item::quantity, Integer::sum));
        orderService.refuseItems(order, refused, request.reason(), courierEmail);
        return toResponse(delivery);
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
        Delivery saved = deliveryRepository.saveAndFlush(delivery);
        events.publishEvent(new DeliveryFailedEvent(delivery.getOrder().getId()));
        return saved;
    }

    /** The invoice of a delivery this courier made, for a return. */
    @Transactional(readOnly = true)
    public InvoiceResponse invoice(Long id, String courierEmail) {
        return invoiceService.findById(deliveredInvoice(own(id, courierEmail)).getId(), null);
    }

    /** The customer gives goods back to the courier who delivered them: a credit note, as on the invoice. */
    @Transactional
    public CreditNoteResponse recordReturn(Long id, CreateCreditNoteRequest request, String courierEmail) {
        return creditNoteService.create(deliveredInvoice(own(id, courierEmail)).getId(), request, courierEmail);
    }

    /**
     * Cancels the orders whose delivery failed long enough ago and was not planned again, one by one: one that
     * cannot be cancelled does not stop the others. Returns how many were cancelled.
     */
    public int cancelExpiredFailures() {
        if (!rules.cancelsFailedOrders()) {
            return 0;
        }
        Instant limit = rules.failedBefore(Instant.now(clock));
        int cancelled = 0;
        for (Long orderId : deliveryRepository.findOrderIdsFailedBefore(limit, OrderStatus.CONFIRMED)) {
            try {
                if (orderService.cancelAfterFailedDelivery(orderId, limit)) {
                    cancelled++;
                }
            } catch (RuntimeException ex) {
                log.warn("Order {} could not be cancelled after its failed delivery: {}", orderId, ex.getMessage());
            }
        }
        return cancelled;
    }

    private Delivery own(Long id, String courierEmail) {
        return deliveryRepository.findById(id)
                .filter(delivery -> delivery.getCourier().getEmail().equalsIgnoreCase(courierEmail))
                .orElseThrow(() -> notFound(id));
    }

    private Invoice deliveredInvoice(Delivery delivery) {
        Order order = delivery.getOrder();
        if (order.getStatus() != OrderStatus.DELIVERED) {
            throw new ConflictException(ErrorCode.ORDER_NOT_DELIVERED,
                    "The order " + order.getOrderNumber() + " is not delivered");
        }
        return deliveryPayments.activeInvoice(order.getId()).orElseThrow(() -> new ConflictException(
                ErrorCode.DELIVERY_NOT_INVOICED, "The order " + order.getOrderNumber() + " has no invoice"));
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
        return toResponse(delivery, delivery.getOrder().getItems());
    }

    /** The amount to collect is only given while the goods are still to deliver. */
    private DeliveryResponse toResponse(Delivery delivery, List<OrderItem> items) {
        Order order = delivery.getOrder();
        BigDecimal due = OPEN.contains(order.getStatus()) ? deliveryPayments.amountDue(order) : null;
        return deliveryMapper.toResponse(delivery, items, rules.autoCancelAt(delivery), due);
    }

    private static String firstNonBlank(String value, String fallback) {
        if (value != null && !value.isBlank()) {
            return value.trim();
        }
        return fallback == null || fallback.isBlank() ? null : fallback.trim();
    }
}
