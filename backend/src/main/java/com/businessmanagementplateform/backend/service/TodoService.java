package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.dto.TodoItemResponse;
import com.businessmanagementplateform.backend.enums.InvoiceStatus;
import com.businessmanagementplateform.backend.enums.OrderStatus;
import com.businessmanagementplateform.backend.enums.ProductStatus;
import com.businessmanagementplateform.backend.enums.PurchaseOrderStatus;
import com.businessmanagementplateform.backend.enums.QuoteStatus;
import com.businessmanagementplateform.backend.repository.DeliveryRepository;
import com.businessmanagementplateform.backend.repository.InvoiceRepository;
import com.businessmanagementplateform.backend.repository.OrderRepository;
import com.businessmanagementplateform.backend.repository.ProductRepository;
import com.businessmanagementplateform.backend.repository.PurchaseOrderRepository;
import com.businessmanagementplateform.backend.repository.QuoteRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * The « À faire » card of the dashboard (D55): what is waiting for someone, the most pressing first. Only the
 * lines with something to do are given.
 * <ul>
 *   <li>everyone: products at or under the minimum stock, orders to confirm, invoices not paid, quotes sent whose
 *   validity ends within {@value #EXPIRING_DAYS} days (an employee: his own orders, invoices and quotes);</li>
 *   <li>the management only: failed deliveries to plan again before they are cancelled, purchase orders whose
 *   expected date is past, couriers who hold cash to hand over.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class TodoService {

    static final int EXPIRING_DAYS = 3;

    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final InvoiceRepository invoiceRepository;
    private final QuoteRepository quoteRepository;
    private final DeliveryRepository deliveryRepository;
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final CourierCashService courierCashService;
    private final Clock clock;

    /** @param ownerEmail null for the management; the employee's e-mail to keep him to his own records. */
    @Transactional(readOnly = true)
    public List<TodoItemResponse> todo(String ownerEmail) {
        boolean management = ownerEmail == null;
        LocalDate today = LocalDate.now(clock);
        List<TodoItemResponse> items = new ArrayList<>();

        if (management) {
            add(items, "FAILED_DELIVERIES", deliveryRepository.countFailedWithOrderStatus(OrderStatus.CONFIRMED));
        }
        add(items, "LOW_STOCK", productRepository.countLowStock(ProductStatus.ACTIVE));
        add(items, "ORDERS_TO_CONFIRM", management
                ? orderRepository.countByStatus(OrderStatus.PENDING)
                : orderRepository.countByStatusAndCreatedByEmailIgnoreCase(OrderStatus.PENDING, ownerEmail));
        if (management) {
            add(items, "LATE_PURCHASE_ORDERS",
                    purchaseOrderRepository.countByStatusInAndExpectedDateBefore(PurchaseOrderStatus.EXPECTED, today));
            add(items, "CASH_TO_COLLECT", courierCashService.pending().size());
        }
        add(items, "UNPAID_INVOICES", management
                ? invoiceRepository.countByStatus(InvoiceStatus.ISSUED)
                : invoiceRepository.countByStatusAndOrder_CreatedBy_EmailIgnoreCase(InvoiceStatus.ISSUED, ownerEmail));
        LocalDate last = today.plusDays(EXPIRING_DAYS);
        add(items, "EXPIRING_QUOTES", management
                ? quoteRepository.countByStatusAndValidUntilBetween(QuoteStatus.SENT, today, last)
                : quoteRepository.countByStatusAndValidUntilBetweenAndCreatedByEmailIgnoreCase(
                        QuoteStatus.SENT, today, last, ownerEmail));
        return items;
    }

    private static void add(List<TodoItemResponse> items, String code, long count) {
        if (count > 0) {
            items.add(new TodoItemResponse(code, count));
        }
    }
}
