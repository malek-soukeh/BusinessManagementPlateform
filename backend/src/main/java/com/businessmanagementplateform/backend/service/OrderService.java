package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.enums.PaymentMethod;
import com.businessmanagementplateform.backend.event.OrderDeliveredEvent;
import org.springframework.context.ApplicationEventPublisher;
import com.businessmanagementplateform.backend.dto.CreateOrderRequest;
import com.businessmanagementplateform.backend.dto.OrderItemRequest;
import com.businessmanagementplateform.backend.dto.OrderResponse;
import com.businessmanagementplateform.backend.dto.OrderSummaryResponse;
import com.businessmanagementplateform.backend.dto.PageResponse;
import com.businessmanagementplateform.backend.entity.Customer;
import com.businessmanagementplateform.backend.entity.Order;
import com.businessmanagementplateform.backend.entity.OrderItem;
import com.businessmanagementplateform.backend.entity.Product;
import com.businessmanagementplateform.backend.entity.User;
import com.businessmanagementplateform.backend.enums.CustomerStatus;
import com.businessmanagementplateform.backend.enums.OrderStatus;
import com.businessmanagementplateform.backend.enums.ProductStatus;
import com.businessmanagementplateform.backend.enums.SaleType;
import com.businessmanagementplateform.backend.enums.StockMovementReason;
import com.businessmanagementplateform.backend.exception.ConflictException;
import com.businessmanagementplateform.backend.exception.ErrorCode;
import com.businessmanagementplateform.backend.exception.ResourceNotFoundException;
import com.businessmanagementplateform.backend.mapper.OrderMapper;
import com.businessmanagementplateform.backend.repository.CustomerRepository;
import com.businessmanagementplateform.backend.repository.DeliveryRepository;
import com.businessmanagementplateform.backend.repository.OrderRepository;
import com.businessmanagementplateform.backend.repository.OrderSpecifications;
import com.businessmanagementplateform.backend.repository.ProductRepository;
import com.businessmanagementplateform.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.Year;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import com.businessmanagementplateform.backend.enums.InvoiceStatus;
import com.businessmanagementplateform.backend.repository.InvoiceRepository;

@Service
@RequiredArgsConstructor
public class OrderService {

    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED_TRANSITIONS = Map.of(
            OrderStatus.PENDING, Set.of(OrderStatus.CONFIRMED, OrderStatus.CANCELLED),
            OrderStatus.CONFIRMED, Set.of(OrderStatus.SHIPPED, OrderStatus.CANCELLED),
            OrderStatus.SHIPPED, Set.of(OrderStatus.DELIVERED));

    private final OrderRepository orderRepository;
    private final CustomerRepository customerRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final StockService stockService;
    private final InvoiceRepository invoiceRepository;
    private final DeliveryRepository deliveryRepository;
    private final InvoiceService invoiceService;
    private final DeliveryPaymentService deliveryPayments;
    private final ApplicationEventPublisher events;
    private final OrderMapper orderMapper;

    /** A line whose price is already decided (null: the current selling price of the product). */
    /**
     * A line to create: the agreed price, or the current selling price when null, less the discount rate.
     *
     * @param discountRate percent taken off the price; null for none
     */
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    public record PricedLine(Long productId, int quantity, BigDecimal unitPrice, BigDecimal discountRate, BigDecimal taxRate) {

        public PricedLine(Long productId, int quantity, BigDecimal unitPrice, BigDecimal discountRate) {
            this(productId, quantity, unitPrice, discountRate, null);
        }


        public PricedLine(Long productId, int quantity, BigDecimal unitPrice) {
            this(productId, quantity, unitPrice, null);
        }
    }

    @Transactional
    public OrderResponse create(CreateOrderRequest request, String userEmail) {
        return orderMapper.toResponse(
                createOrder(request.customerId(), atCurrentPrices(request.items()), userEmail));
    }

    /**
     * Creates a PENDING order whose lines keep the given prices: a quote turned into an order keeps
     * the prices the customer accepted. The same checks apply (active customer and products, stock).
     */
    @Transactional
    public Order createWithPrices(Long customerId, List<PricedLine> lines, String userEmail) {
        return createOrder(customerId, lines, userEmail);
    }

    /**
     * Creates the order of a sale at the counter: the customer leaves with the goods, so the stock goes out
     * and the order is DELIVERED at once. The products must already be locked by the caller.
     */
    @Transactional
    public Order createCounterSale(Long customerId, List<OrderItemRequest> items, UUID clientRequestId,
                                   String userEmail) {
        return createCounterSale(clientRequestId, customerId, atCurrentPrices(items), userEmail);
    }

    /** Same, with the discount of each line. */
    @Transactional
    public Order createCounterSale(UUID clientRequestId, Long customerId, List<PricedLine> lines, String userEmail) {
        Order order = createOrder(customerId, lines, userEmail);
        order.setSaleType(SaleType.COUNTER);
        order.setClientRequestId(clientRequestId);
        moveStock(order, userEmail, -1, StockMovementReason.ORDER_CONFIRMED);
        order.setStatus(OrderStatus.DELIVERED);
        return orderRepository.saveAndFlush(order);
    }

    private Order createOrder(Long customerId, List<PricedLine> lines, String userEmail) {
        User user = getUser(userEmail);
        Customer customer = getActiveCustomer(customerId);

        Order order = Order.builder()
                .customer(customer)
                .orderDate(Instant.now())
                .status(OrderStatus.PENDING)
                .createdBy(user)
                .build();

        order.setTotalAmount(fillItems(order, lines));
        order.setOrderNumber(nextOrderNumber());

        return orderRepository.saveAndFlush(order);
    }

    private static List<PricedLine> atCurrentPrices(List<OrderItemRequest> items) {
        return items.stream().map(item -> new PricedLine(item.productId(), item.quantity(), null)).toList();
    }

    /**
     * Replaces the customer and the lines of a PENDING order. A product that was already in the order keeps
     * the price agreed at that time (the one of the quote, when the order comes from a quote); only a product
     * added now takes its current selling price.
     */
    @Transactional
    public OrderResponse update(Long id, CreateOrderRequest request) {
        Order order = getOrderForUpdate(id);
        if (order.getStatus() != OrderStatus.PENDING) {
            throw new ConflictException(ErrorCode.ORDER_NOT_MODIFIABLE,
                    "Only PENDING orders can be modified, current status: " + order.getStatus());
        }

        Customer customer = getActiveCustomer(request.customerId());
        // The lines kept keep their price and their VAT rate; the new ones take the current ones.
        Map<Long, OrderItem> agreed = order.getItems().stream()
                .collect(Collectors.toMap(item -> item.getProduct().getId(), item -> item));
        List<PricedLine> lines = request.items().stream()
                .map(item -> {
                    OrderItem kept = agreed.get(item.productId());
                    return kept == null ? new PricedLine(item.productId(), item.quantity(), null)
                            : new PricedLine(item.productId(), item.quantity(), kept.getUnitPrice(), null, kept.getTaxRate());
                })
                .toList();

        // Deletes must reach the database before the new rows are inserted (unique order/product).
        order.getItems().clear();
        orderRepository.flush();

        order.setCustomer(customer);
        order.setTotalAmount(fillItems(order, lines));

        return orderMapper.toResponse(orderRepository.saveAndFlush(order));
    }

    @Transactional
    public OrderResponse changeStatus(Long id, OrderStatus newStatus, String userEmail) {
        return changeStatus(id, newStatus, userEmail, null);
    }

    /**
     * Same; a delivered order is paid at once, in full.
     *
     * @param paidWith how the customer paid when he received the goods; cash when not given
     */
    @Transactional
    public OrderResponse changeStatus(Long id, OrderStatus newStatus, String userEmail, PaymentMethod paidWith) {
        Order order = getOrderForUpdate(id);
        OrderStatus current = order.getStatus();

        if (!ALLOWED_TRANSITIONS.getOrDefault(current, Set.of()).contains(newStatus)) {
            throw new ConflictException(ErrorCode.INVALID_ORDER_TRANSITION,
                    "Cannot change order status from " + current + " to " + newStatus);
        }

        if (newStatus == OrderStatus.CONFIRMED) {
            moveStock(order, userEmail, -1, StockMovementReason.ORDER_CONFIRMED);
        } else if (newStatus == OrderStatus.CANCELLED && current == OrderStatus.CONFIRMED) {
            if (invoiceRepository.existsByOrderIdAndStatusNot(order.getId(), InvoiceStatus.CANCELLED)) {
                throw new ConflictException(ErrorCode.ORDER_HAS_ACTIVE_INVOICE, "Cannot cancel order " + order.getOrderNumber()
                        + ": it has an active invoice, cancel the invoice first");
            }
            moveStock(order, userEmail, 1, StockMovementReason.ORDER_CANCELLED);
        }

        order.setStatus(newStatus);
        stampDelivery(order);
        Order saved = orderRepository.saveAndFlush(order);
        invoiceService.generateAutomatically(saved);
        if (newStatus == OrderStatus.DELIVERED) {
            deliveryPayments.collect(saved, paidWith == null ? PaymentMethod.CASH : paidWith, userEmail);
            events.publishEvent(new OrderDeliveredEvent(saved.getId()));
        }
        return orderMapper.toResponse(saved);
    }

    /**
     * The goods of a shipped order come back undelivered: the order is CONFIRMED again, its stock still taken,
     * until the delivery is planned again or the order cancelled (which gives the stock back).
     */
    @Transactional
    public void returnToConfirmed(Long id) {
        Order order = getOrderForUpdate(id);
        if (order.getStatus() != OrderStatus.SHIPPED) {
            throw new ConflictException(ErrorCode.INVALID_ORDER_TRANSITION,
                    "Cannot change order status from " + order.getStatus() + " to " + OrderStatus.CONFIRMED);
        }
        order.setStatus(OrderStatus.CONFIRMED);
        orderRepository.saveAndFlush(order);
    }

    /**
     * Cancels an order whose delivery failed before the given moment and was not planned again: what was paid
     * in advance is cancelled with its invoice, and the stock comes back. False when the order moved meanwhile.
     */
    @Transactional
    public boolean cancelAfterFailedDelivery(Long id, Instant failedBefore) {
        Order order = getOrderForUpdate(id);
        boolean expired = deliveryRepository.findByOrderId(id)
                .map(delivery -> delivery.getFailedAt() != null && delivery.getFailedAt().isBefore(failedBefore))
                .orElse(false);
        if (order.getStatus() != OrderStatus.CONFIRMED || !expired) {
            return false;
        }
        // Done in the name of the seller of the order: no one is connected.
        String sellerEmail = order.getCreatedBy().getEmail();
        deliveryPayments.cancelInvoice(order, "Commande annulée : livraison impossible", sellerEmail);
        moveStock(order, sellerEmail, 1, StockMovementReason.ORDER_CANCELLED);
        order.setStatus(OrderStatus.CANCELLED);
        orderRepository.saveAndFlush(order);
        return true;
    }

    /**
     * The customer refuses part of the goods at the door: the order keeps what he accepts (lines and total), the
     * refused units go back to the stock. Called with the order locked.
     *
     * @param refused quantity refused per order line id
     */
    @Transactional
    public void refuseItems(Order order, Map<Long, Integer> refused, String reason, String userEmail) {
        Map<Long, OrderItem> lines = order.getItems().stream()
                .collect(Collectors.toMap(OrderItem::getId, Function.identity()));
        int ordered = order.getItems().stream().mapToInt(OrderItem::getQuantity).sum();
        int refusedUnits = 0;
        for (Map.Entry<Long, Integer> entry : refused.entrySet()) {
            OrderItem line = lines.get(entry.getKey());
            if (line == null) {
                throw new ResourceNotFoundException("Order line not found with id " + entry.getKey());
            }
            if (entry.getValue() > line.getQuantity()) {
                throw new ConflictException(ErrorCode.REFUSAL_QUANTITY_TOO_HIGH, "Cannot refuse " + entry.getValue()
                        + " of " + line.getProduct().getReference() + ": " + line.getQuantity() + " delivered");
            }
            refusedUnits += entry.getValue();
        }
        if (refusedUnits >= ordered) {
            throw new ConflictException(ErrorCode.REFUSAL_OF_EVERYTHING,
                    "Everything is refused: report a failed delivery of " + order.getOrderNumber());
        }

        User user = getUser(userEmail);
        List<Long> productIds = refused.keySet().stream()
                .map(lineId -> lines.get(lineId).getProduct().getId()).distinct().sorted().toList();
        Map<Long, Product> products = productRepository.findAllByIdForUpdate(productIds).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));
        String note = "Refused at the delivery of " + order.getOrderNumber() + ": " + reason.trim();
        refused.forEach((lineId, quantity) -> {
            OrderItem line = lines.get(lineId);
            stockService.applyOrderMovement(products.get(line.getProduct().getId()), quantity,
                    StockMovementReason.DELIVERY_REFUSED, order.getId(), note, user);
            int kept = line.getQuantity() - quantity;
            if (kept == 0) {
                order.getItems().remove(line);
            } else {
                line.setQuantity(kept);
                line.setSubtotal(line.getUnitPrice().multiply(BigDecimal.valueOf(kept)).setScale(3, RoundingMode.HALF_UP));
            }
        });
        order.setTotalAmount(order.getItems().stream().map(OrderItem::getSubtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(3, RoundingMode.HALF_UP));
        orderRepository.saveAndFlush(order);
    }

    /** Cancels a sale at the counter: the customer brought the goods back, they return to the stock. */
    @Transactional
    public void cancelCounterSale(Order order, String userEmail) {
        moveStock(order, userEmail, 1, StockMovementReason.ORDER_CANCELLED);
        order.setStatus(OrderStatus.CANCELLED);
        orderRepository.saveAndFlush(order);
    }

    /** Puts goods brought back by the customer in the stock again: quantity per product id. */
    @Transactional
    public void restock(Order order, Map<Long, Integer> quantities, String note, User user) {
        productRepository.findAllByIdForUpdate(quantities.keySet().stream().sorted().toList())
                .forEach(product -> stockService.applyOrderMovement(product, quantities.get(product.getId()),
                        StockMovementReason.CUSTOMER_RETURN, order.getId(), note, user));
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderSummaryResponse> findAll(String q, OrderStatus status, Long customerId,
                                                      String ownerEmail, Pageable pageable) {
        return PageResponse.from(
                orderRepository.findAll(
                                OrderSpecifications.search(q, status, customerId, ownerEmail), pageable)
                        .map(orderMapper::toSummary));
    }

    @Transactional(readOnly = true)
    public OrderResponse findById(Long id, String ownerEmail) {
        Order order = orderRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with id " + id));

        if (ownerEmail != null && !order.getCreatedBy().getEmail().equalsIgnoreCase(ownerEmail)) {
            throw new ResourceNotFoundException("Order not found with id " + id);
        }
        return orderMapper.toResponse(order);
    }

    /** Validates the requested lines, adds them to the order and returns the order total. */
    private BigDecimal fillItems(Order order, List<PricedLine> requested) {
        Set<Long> productIds = new HashSet<>();
        for (PricedLine item : requested) {
            if (!productIds.add(item.productId())) {
                throw new ConflictException(ErrorCode.DUPLICATE_ORDER_PRODUCT,
                        "Product appears more than once in the order: " + item.productId());
            }
        }

        BigDecimal total = BigDecimal.ZERO;
        for (PricedLine item : requested) {
            Product product = productRepository.findById(item.productId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Product not found with id " + item.productId()));
            if (product.getStatus() != ProductStatus.ACTIVE) {
                throw new ConflictException(ErrorCode.PRODUCT_INACTIVE, "Product is inactive: " + product.getReference());
            }
            if (item.quantity() > product.getQuantity()) {
                throw new ConflictException(ErrorCode.INSUFFICIENT_STOCK, "Insufficient stock for " + product.getReference()
                        + ": available " + product.getQuantity() + ", requested " + item.quantity());
            }

            BigDecimal basePrice = item.unitPrice() != null ? item.unitPrice() : product.getSellingPrice();
            BigDecimal rate = item.discountRate() == null ? BigDecimal.ZERO : item.discountRate().setScale(2, RoundingMode.HALF_UP);
            BigDecimal unitPrice = rate.signum() == 0 ? basePrice
                    : basePrice.multiply(HUNDRED.subtract(rate)).divide(HUNDRED, 3, RoundingMode.HALF_UP);
            BigDecimal subtotal = unitPrice
                    .multiply(BigDecimal.valueOf(item.quantity()))
                    .setScale(3, RoundingMode.HALF_UP);

            order.addItem(OrderItem.builder()
                    .product(product)
                    .quantity(item.quantity())
                    .unitPrice(unitPrice)
                    .discountRate(rate)
                    .subtotal(subtotal)
                    .taxRate(item.taxRate() != null ? item.taxRate() : product.getTaxRate())
                    .build());
            total = total.add(subtotal);
        }
        return total;
    }

    /** Dates the delivery of the order, when it has one, whoever moves it (the courier or a manager). */
    private void stampDelivery(Order order) {
        if (order.getStatus() == OrderStatus.SHIPPED) {
            deliveryRepository.findByOrderId(order.getId())
                    .ifPresent(delivery -> delivery.setStartedAt(Instant.now()));
        } else if (order.getStatus() == OrderStatus.DELIVERED) {
            deliveryRepository.findByOrderId(order.getId())
                    .ifPresent(delivery -> delivery.setDeliveredAt(Instant.now()));
        }
    }

    /** Locks the products in ascending id order, then applies one stock movement per order line. */
    private void moveStock(Order order, String userEmail, int sign, StockMovementReason reason) {
        User user = getUser(userEmail);

        List<Long> productIds = order.getItems().stream()
                .map(item -> item.getProduct().getId())
                .sorted()
                .toList();
        Map<Long, Product> lockedProducts = productRepository.findAllByIdForUpdate(productIds).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));

        for (OrderItem item : order.getItems()) {
            Product product = lockedProducts.get(item.getProduct().getId());
            stockService.applyOrderMovement(product, sign * item.getQuantity(), reason,
                    order.getId(), "Order " + order.getOrderNumber(), user);
        }
    }

    private Order getOrderForUpdate(Long id) {
        return orderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with id " + id));
    }

    private User getUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private Customer getActiveCustomer(Long id) {
        Customer customer = customerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found with id " + id));
        if (customer.getStatus() != CustomerStatus.ACTIVE) {
            throw new ConflictException(ErrorCode.CUSTOMER_INACTIVE, "Customer is inactive: " + customer.getId());
        }
        return customer;
    }

    private String nextOrderNumber() {
        return String.format("ORD-%d-%05d", Year.now().getValue(), orderRepository.nextOrderSequence());
    }
}