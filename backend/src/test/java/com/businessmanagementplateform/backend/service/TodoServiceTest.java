package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.dto.CourierCashResponse;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TodoServiceTest {

    /** 27 December in Tunis. */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-27T09:00:00Z"), ZoneId.of("Africa/Tunis"));
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 27);
    private static final String EMPLOYEE = "employe@techdistrib.tn";

    @Mock
    private ProductRepository productRepository;
    @Mock
    private OrderRepository orderRepository;
    @Mock
    private InvoiceRepository invoiceRepository;
    @Mock
    private QuoteRepository quoteRepository;
    @Mock
    private DeliveryRepository deliveryRepository;
    @Mock
    private PurchaseOrderRepository purchaseOrderRepository;
    @Mock
    private CourierCashService courierCashService;

    private TodoService service;

    @BeforeEach
    void setUp() {
        service = new TodoService(productRepository, orderRepository, invoiceRepository, quoteRepository,
                deliveryRepository, purchaseOrderRepository, courierCashService, CLOCK);
    }

    @Test
    void theManagementSeesEverythingWaitingTheMostPressingFirstAndNothingEmpty() {
        when(deliveryRepository.countFailedWithOrderStatus(OrderStatus.CONFIRMED)).thenReturn(2L);
        when(productRepository.countLowStock(ProductStatus.ACTIVE)).thenReturn(5L);
        when(orderRepository.countByStatus(OrderStatus.PENDING)).thenReturn(0L);
        when(purchaseOrderRepository.countByStatusInAndExpectedDateBefore(PurchaseOrderStatus.EXPECTED, TODAY))
                .thenReturn(1L);
        when(courierCashService.pending()).thenReturn(List.of(mock(CourierCashResponse.class)));
        when(invoiceRepository.countByStatus(InvoiceStatus.ISSUED)).thenReturn(4L);
        when(quoteRepository.countByStatusAndValidUntilBetween(QuoteStatus.SENT, TODAY, TODAY.plusDays(3)))
                .thenReturn(3L);

        assertThat(service.todo(null)).containsExactly(
                new TodoItemResponse("FAILED_DELIVERIES", 2),
                new TodoItemResponse("LOW_STOCK", 5),
                new TodoItemResponse("LATE_PURCHASE_ORDERS", 1),
                new TodoItemResponse("CASH_TO_COLLECT", 1),
                new TodoItemResponse("UNPAID_INVOICES", 4),
                new TodoItemResponse("EXPIRING_QUOTES", 3));
    }

    @Test
    void anEmployeeOnlySeesHisOwnRecordsAndTheStock() {
        when(productRepository.countLowStock(ProductStatus.ACTIVE)).thenReturn(1L);
        when(orderRepository.countByStatusAndCreatedByEmailIgnoreCase(OrderStatus.PENDING, EMPLOYEE)).thenReturn(2L);
        when(invoiceRepository.countByStatusAndOrder_CreatedBy_EmailIgnoreCase(InvoiceStatus.ISSUED, EMPLOYEE))
                .thenReturn(0L);
        when(quoteRepository.countByStatusAndValidUntilBetweenAndCreatedByEmailIgnoreCase(
                QuoteStatus.SENT, TODAY, TODAY.plusDays(3), EMPLOYEE)).thenReturn(1L);

        assertThat(service.todo(EMPLOYEE)).containsExactly(
                new TodoItemResponse("LOW_STOCK", 1),
                new TodoItemResponse("ORDERS_TO_CONFIRM", 2),
                new TodoItemResponse("EXPIRING_QUOTES", 1));
        verifyNoInteractions(deliveryRepository, purchaseOrderRepository, courierCashService);
    }
}
