package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.dto.CreatePurchaseOrderRequest;
import com.businessmanagementplateform.backend.dto.PageResponse;
import com.businessmanagementplateform.backend.dto.PurchaseOrderResponse;
import com.businessmanagementplateform.backend.dto.PurchaseOrderSummaryResponse;
import com.businessmanagementplateform.backend.dto.ReceivePurchaseRequest;
import com.businessmanagementplateform.backend.entity.Product;
import com.businessmanagementplateform.backend.entity.PurchaseOrder;
import com.businessmanagementplateform.backend.entity.PurchaseOrderItem;
import com.businessmanagementplateform.backend.entity.StockMovement;
import com.businessmanagementplateform.backend.entity.Supplier;
import com.businessmanagementplateform.backend.entity.User;
import com.businessmanagementplateform.backend.enums.PurchaseOrderStatus;
import com.businessmanagementplateform.backend.exception.ConflictException;
import com.businessmanagementplateform.backend.exception.ErrorCode;
import com.businessmanagementplateform.backend.exception.ResourceNotFoundException;
import com.businessmanagementplateform.backend.repository.ProductRepository;
import com.businessmanagementplateform.backend.repository.PurchaseOrderRepository;
import com.businessmanagementplateform.backend.repository.StockMovementRepository;
import com.businessmanagementplateform.backend.repository.UserRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Purchase orders (D51): made in draft at the costs agreed with the supplier, sent, then received in one or
 * several times. Each reception puts the goods in the stock at the weighted average cost.
 */
@Service
public class PurchaseOrderService {

    private static final Set<PurchaseOrderStatus> RECEIVABLE =
            Set.of(PurchaseOrderStatus.SENT, PurchaseOrderStatus.PARTIALLY_RECEIVED);

    private final PurchaseOrderRepository purchaseOrderRepository;
    private final SupplierService supplierService;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final StockService stockService;
    private final StockMovementRepository stockMovementRepository;
    private final Clock clock;

    public PurchaseOrderService(PurchaseOrderRepository purchaseOrderRepository, SupplierService supplierService,
                                ProductRepository productRepository, UserRepository userRepository,
                                StockService stockService, StockMovementRepository stockMovementRepository, Clock clock) {
        this.purchaseOrderRepository = purchaseOrderRepository;
        this.supplierService = supplierService;
        this.productRepository = productRepository;
        this.userRepository = userRepository;
        this.stockService = stockService;
        this.stockMovementRepository = stockMovementRepository;
        this.clock = clock;
    }

    @Transactional
    public PurchaseOrderResponse create(CreatePurchaseOrderRequest request, String userEmail) {
        LocalDate today = LocalDate.now(clock);
        PurchaseOrder order = PurchaseOrder.builder()
                .supplier(activeSupplier(request.supplierId()))
                .orderDate(today)
                .expectedDate(request.expectedDate())
                .notes(clean(request.notes()))
                .createdBy(user(userEmail))
                .status(PurchaseOrderStatus.DRAFT)
                .build();
        order.setTotalAmount(fillItems(order, request.items()));
        order.setOrderNumber(String.format("BC-%d-%05d", today.getYear(), purchaseOrderRepository.nextPurchaseOrderSequence()));
        return toResponse(purchaseOrderRepository.saveAndFlush(order));
    }

    /** Only a draft changes: once sent, the supplier has it. */
    @Transactional
    public PurchaseOrderResponse update(Long id, CreatePurchaseOrderRequest request) {
        PurchaseOrder order = getForUpdate(id);
        if (order.getStatus() != PurchaseOrderStatus.DRAFT) {
            throw new ConflictException(ErrorCode.PURCHASE_ORDER_NOT_MODIFIABLE,
                    "Only DRAFT purchase orders can be modified, current status: " + order.getStatus());
        }
        Supplier supplier = order.getSupplier().getId().equals(request.supplierId()) ? order.getSupplier()
                : activeSupplier(request.supplierId());
        // Deletes must reach the database before the new rows are inserted (unique order/product).
        order.getItems().clear();
        purchaseOrderRepository.flush();
        order.setSupplier(supplier);
        order.setExpectedDate(request.expectedDate());
        order.setNotes(clean(request.notes()));
        order.setTotalAmount(fillItems(order, request.items()));
        return toResponse(purchaseOrderRepository.saveAndFlush(order));
    }

    /** Draft → sent or cancelled; sent → cancelled while nothing came; received in part → closed (the rest will not come). */
    @Transactional
    public PurchaseOrderResponse changeStatus(Long id, PurchaseOrderStatus target) {
        PurchaseOrder order = getForUpdate(id);
        PurchaseOrderStatus current = order.getStatus();
        boolean allowed = switch (target) {
            case SENT -> current == PurchaseOrderStatus.DRAFT;
            case CANCELLED -> current == PurchaseOrderStatus.DRAFT || current == PurchaseOrderStatus.SENT;
            case CLOSED -> current == PurchaseOrderStatus.PARTIALLY_RECEIVED;
            default -> false;
        };
        if (!allowed) {
            throw new ConflictException(ErrorCode.INVALID_PURCHASE_TRANSITION,
                    "Cannot change a purchase order from " + current + " to " + target);
        }
        order.setStatus(target);
        return toResponse(purchaseOrderRepository.saveAndFlush(order));
    }

    /** Puts what arrived in the stock; the order is received once every line is. */
    @Transactional
    public PurchaseOrderResponse receive(Long id, ReceivePurchaseRequest request, String userEmail) {
        PurchaseOrder order = getForUpdate(id);
        if (!RECEIVABLE.contains(order.getStatus())) {
            throw new ConflictException(ErrorCode.PURCHASE_ORDER_NOT_RECEIVABLE,
                    "Only a SENT or PARTIALLY_RECEIVED purchase order can be received, current status: " + order.getStatus());
        }
        Map<Long, PurchaseOrderItem> lines = order.getItems().stream()
                .collect(Collectors.toMap(PurchaseOrderItem::getId, Function.identity()));
        Map<Long, Integer> quantities = request.items().stream().filter(item -> item.quantity() > 0)
                .collect(Collectors.toMap(ReceivePurchaseRequest.Item::itemId, ReceivePurchaseRequest.Item::quantity, Integer::sum));
        if (quantities.isEmpty()) {
            throw new ConflictException(ErrorCode.NOTHING_RECEIVED, "Nothing received on " + order.getOrderNumber());
        }
        User user = user(userEmail);
        String note = clean(request.note());
        String text = "Réception " + order.getOrderNumber() + (note == null ? "" : " : " + note);
        // The products are locked in ascending order, like everywhere else.
        productRepository.findAllByIdForUpdate(quantities.keySet().stream().map(lines::get).filter(java.util.Objects::nonNull)
                .map(line -> line.getProduct().getId()).sorted().toList());
        quantities.keySet().stream().sorted().forEach(itemId -> {
            PurchaseOrderItem line = lines.get(itemId);
            if (line == null) {
                throw new ResourceNotFoundException("Purchase order line not found with id " + itemId);
            }
            int quantity = quantities.get(itemId);
            if (quantity > line.left()) {
                throw new ConflictException(ErrorCode.RECEIVED_QUANTITY_TOO_HIGH, "Cannot receive " + quantity + " of "
                        + line.getProduct().getReference() + ": " + line.left() + " left");
            }
            stockService.receive(line.getProduct(), quantity, line.getUnitCost(), order.getId(), truncate(text), user);
            line.setReceivedQuantity(line.getReceivedQuantity() + quantity);
        });
        boolean everything = order.getItems().stream().allMatch(line -> line.left() == 0);
        order.setStatus(everything ? PurchaseOrderStatus.RECEIVED : PurchaseOrderStatus.PARTIALLY_RECEIVED);
        return toResponse(purchaseOrderRepository.saveAndFlush(order));
    }

    @Transactional(readOnly = true)
    public PageResponse<PurchaseOrderSummaryResponse> findAll(String q, PurchaseOrderStatus status, Long supplierId,
                                                             Pageable pageable) {
        Specification<PurchaseOrder> spec = (root, query, cb) -> cb.conjunction();
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (supplierId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("supplier").get("id"), supplierId));
        }
        String term = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        if (!term.isEmpty()) {
            String like = "%" + term.replace("%", "\\%").replace("_", "\\_") + "%";
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("orderNumber")), like),
                    cb.like(cb.lower(root.join("supplier").get("name")), like)));
        }
        return PageResponse.from(purchaseOrderRepository.findAll(spec, pageable).map(PurchaseOrderService::toSummary));
    }

    @Transactional(readOnly = true)
    public PurchaseOrderResponse findById(Long id) {
        return toResponse(get(id));
    }

    @Transactional(readOnly = true)
    public PurchaseOrder get(Long id) {
        return purchaseOrderRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Purchase order not found with id " + id));
    }

    private PurchaseOrder getForUpdate(Long id) {
        return purchaseOrderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Purchase order not found with id " + id));
    }

    private BigDecimal fillItems(PurchaseOrder order, List<CreatePurchaseOrderRequest.Item> items) {
        Set<Long> seen = new HashSet<>();
        BigDecimal total = BigDecimal.ZERO.setScale(3);
        for (CreatePurchaseOrderRequest.Item item : items) {
            if (!seen.add(item.productId())) {
                throw new ConflictException(ErrorCode.DUPLICATE_PURCHASE_PRODUCT,
                        "Product appears more than once in the purchase order: " + item.productId());
            }
            Product product = productRepository.findById(item.productId())
                    .orElseThrow(() -> new ResourceNotFoundException("Product not found with id " + item.productId()));
            BigDecimal cost = item.unitCost().setScale(3, RoundingMode.HALF_UP);
            BigDecimal subtotal = cost.multiply(BigDecimal.valueOf(item.quantity())).setScale(3, RoundingMode.HALF_UP);
            order.addItem(PurchaseOrderItem.builder().product(product).quantity(item.quantity()).unitCost(cost)
                    .subtotal(subtotal).build());
            total = total.add(subtotal);
        }
        return total;
    }

    private Supplier activeSupplier(Long id) {
        Supplier supplier = supplierService.get(id);
        if (!supplier.isActive()) {
            throw new ConflictException(ErrorCode.SUPPLIER_INACTIVE, "Supplier is inactive: " + supplier.getName());
        }
        return supplier;
    }

    private User user(String email) {
        return userRepository.findByEmail(email).orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private PurchaseOrderResponse toResponse(PurchaseOrder order) {
        List<PurchaseOrderResponse.Reception> receptions = order.getId() == null ? List.of()
                : stockMovementRepository.findByPurchaseOrderIdOrderByIdAsc(order.getId()).stream()
                .map(PurchaseOrderService::toReception).toList();
        return new PurchaseOrderResponse(order.getId(), order.getOrderNumber(), order.getSupplier().getId(),
                order.getSupplier().getName(), order.getOrderDate(), order.getExpectedDate(), order.getStatus().name(),
                order.getTotalAmount(), order.getNotes(), order.getCreatedBy().getEmail(),
                order.getItems().stream().map(item -> new PurchaseOrderResponse.Item(item.getId(), item.getProduct().getId(),
                        item.getProduct().getReference(), item.getProduct().getName(), item.getQuantity(), item.getUnitCost(),
                        item.getSubtotal(), item.getReceivedQuantity())).toList(),
                receptions, order.getCreatedAt(), order.getUpdatedAt());
    }

    private static PurchaseOrderResponse.Reception toReception(StockMovement movement) {
        User by = movement.getCreatedBy();
        return new PurchaseOrderResponse.Reception(movement.getCreatedAt(), movement.getProduct().getReference(),
                movement.getProduct().getName(), movement.getQuantityChange(), by.getFirstName() + " " + by.getLastName(),
                movement.getNote());
    }

    private static PurchaseOrderSummaryResponse toSummary(PurchaseOrder order) {
        return new PurchaseOrderSummaryResponse(order.getId(), order.getOrderNumber(), order.getSupplier().getId(),
                order.getSupplier().getName(), order.getOrderDate(), order.getExpectedDate(), order.getStatus().name(),
                order.getTotalAmount(), order.getItems().size());
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String truncate(String text) {
        return text.length() <= 255 ? text : text.substring(0, 255);
    }
}
