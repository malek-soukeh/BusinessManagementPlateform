package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.dto.RefuseDeliveryRequest;
import java.util.Map;
import com.businessmanagementplateform.backend.enums.PaymentMethod;
import com.businessmanagementplateform.backend.event.DeliveryFailedEvent;
import com.businessmanagementplateform.backend.entity.Invoice;
import com.businessmanagementplateform.backend.dto.CreateCreditNoteRequest;
import org.springframework.context.ApplicationEventPublisher;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import com.businessmanagementplateform.backend.dto.AssignDeliveryRequest;
import com.businessmanagementplateform.backend.dto.DeliveryResponse;
import com.businessmanagementplateform.backend.dto.FailDeliveryRequest;
import com.businessmanagementplateform.backend.entity.Customer;
import com.businessmanagementplateform.backend.entity.Delivery;
import com.businessmanagementplateform.backend.entity.Order;
import com.businessmanagementplateform.backend.entity.OrderItem;
import com.businessmanagementplateform.backend.entity.Product;
import com.businessmanagementplateform.backend.entity.Role;
import com.businessmanagementplateform.backend.entity.User;
import com.businessmanagementplateform.backend.enums.DeliveryFailureReason;
import com.businessmanagementplateform.backend.enums.OrderStatus;
import com.businessmanagementplateform.backend.enums.RoleType;
import com.businessmanagementplateform.backend.enums.UserStatus;
import com.businessmanagementplateform.backend.exception.ConflictException;
import com.businessmanagementplateform.backend.exception.ErrorCode;
import com.businessmanagementplateform.backend.exception.ResourceNotFoundException;
import com.businessmanagementplateform.backend.mapper.DeliveryMapper;
import com.businessmanagementplateform.backend.repository.DeliveryRepository;
import com.businessmanagementplateform.backend.repository.OrderRepository;
import com.businessmanagementplateform.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DeliveryServiceTest {

    private static final String COURIER = "livreur@techdistrib.tn";
    private static final LocalDate PLANNED = LocalDate.of(2026, 12, 22);

    @Mock
    private DeliveryRepository deliveryRepository;
    @Mock
    private OrderRepository orderRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private OrderService orderService;
    @Mock
    private DeliveryPaymentService deliveryPayments;
    @Mock
    private InvoiceService invoiceService;
    @Mock
    private CreditNoteService creditNoteService;
    @Mock
    private ApplicationEventPublisher events;

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-20T10:00:00Z"), ZoneId.of("Africa/Tunis"));

    private DeliveryService service;

    @BeforeEach
    void setUp() {
        service = service(24);
    }

    private DeliveryService service(int cancelAfterHours) {
        return new DeliveryService(deliveryRepository, orderRepository, userRepository, orderService,
                new DeliveryMapper(), new DeliveryRules(cancelAfterHours), deliveryPayments, invoiceService,
                creditNoteService, events, CLOCK);
    }

    private User user(RoleType role, UserStatus status) {
        Role userRole = new Role();
        userRole.setName(role);
        return User.builder().id(6L).firstName("Nabil").lastName("Mejri").email(COURIER).status(status)
                .role(userRole).build();
    }

    private Order order(OrderStatus status, String address) {
        Order order = Order.builder().id(5L).orderNumber("ORD-2026-00005").status(status)
                .customer(Customer.builder().id(3L).firstName("Sami").lastName("Trabelsi").company("Acme")
                        .address(address).phone("98765432").build())
                .build();
        order.addItem(OrderItem.builder().taxRate(new BigDecimal("19.00")).id(1L).quantity(2).unitPrice(new BigDecimal("100.000"))
                .product(Product.builder().taxRate(new BigDecimal("19.00")).id(7L).reference("PC001").name("Portable").build()).build());
        return order;
    }

    private Delivery delivery() {
        return Delivery.builder().id(9L).order(order(OrderStatus.CONFIRMED, "Tunis")).address("Tunis")
                .courier(user(RoleType.COURIER, UserStatus.ACTIVE)).build();
    }

    private AssignDeliveryRequest request(String address) {
        return new AssignDeliveryRequest(6L, address, null, PLANNED, "  ");
    }

    private void givenOrder(OrderStatus status, String address) {
        when(orderRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(order(status, address)));
    }

    private void givenCourier(RoleType role, UserStatus status) {
        when(userRepository.findById(6L)).thenReturn(Optional.of(user(role, status)));
    }

    private void givenLockedDelivery() {
        when(deliveryRepository.findOrderId(9L)).thenReturn(Optional.of(5L));
        givenOrder(OrderStatus.CONFIRMED, "Tunis");
        when(deliveryRepository.findById(9L)).thenReturn(Optional.of(delivery()));
    }

    // ---------- assign ----------

    @Test
    void assign_copiesTheAddressAndThePhoneOfTheCustomer() {
        givenOrder(OrderStatus.CONFIRMED, "12 rue de Marseille, Tunis");
        givenCourier(RoleType.COURIER, UserStatus.ACTIVE);
        when(deliveryRepository.saveAndFlush(any(Delivery.class))).thenAnswer(call -> call.getArgument(0));

        DeliveryResponse response = service.assign(5L, request(null));

        assertThat(response.address()).isEqualTo("12 rue de Marseille, Tunis");
        assertThat(response.phone()).isEqualTo("98765432");
        assertThat(response.note()).isNull();
        assertThat(response.plannedDate()).isEqualTo(PLANNED);
        assertThat(response.courierName()).isEqualTo("Nabil Mejri");
        assertThat(response.items()).hasSize(1);
        assertThat(response.items().get(0).quantity()).isEqualTo(2);
    }

    @Test
    void assign_changesTheDeliveryAlreadyPlanned() {
        Delivery existing = delivery();
        givenOrder(OrderStatus.SHIPPED, "Tunis");
        givenCourier(RoleType.COURIER, UserStatus.ACTIVE);
        when(deliveryRepository.findByOrderId(5L)).thenReturn(Optional.of(existing));
        when(deliveryRepository.saveAndFlush(existing)).thenReturn(existing);

        assertThat(service.assign(5L, request(" Sousse ")).address()).isEqualTo("Sousse");
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"PENDING", "DELIVERED", "CANCELLED"})
    void assign_refusesAnOrderThatIsNotReadyOrAlreadyDone(OrderStatus status) {
        givenOrder(status, "Tunis");

        assertConflict(ErrorCode.ORDER_NOT_DELIVERABLE, request(null));
    }

    @Test
    void assign_refusesSomeoneWhoIsNotACourier() {
        givenOrder(OrderStatus.CONFIRMED, "Tunis");
        givenCourier(RoleType.EMPLOYEE, UserStatus.ACTIVE);

        assertConflict(ErrorCode.INVALID_COURIER, request(null));
    }

    @Test
    void assign_refusesAnInactiveCourier() {
        givenOrder(OrderStatus.CONFIRMED, "Tunis");
        givenCourier(RoleType.COURIER, UserStatus.INACTIVE);

        assertConflict(ErrorCode.INVALID_COURIER, request(null));
    }

    @Test
    void assign_needsAnAddress() {
        givenOrder(OrderStatus.CONFIRMED, null);
        givenCourier(RoleType.COURIER, UserStatus.ACTIVE);

        assertConflict(ErrorCode.DELIVERY_ADDRESS_REQUIRED, request(" "));
    }

    private void assertConflict(ErrorCode code, AssignDeliveryRequest request) {
        assertThatThrownBy(() -> service.assign(5L, request))
                .isInstanceOfSatisfying(ConflictException.class, ex -> assertThat(ex.getCode()).isEqualTo(code));
        verify(deliveryRepository, never()).saveAndFlush(any(Delivery.class));
    }

    // ---------- start, complete ----------

    @Test
    void start_shipsTheOrder() {
        givenLockedDelivery();

        service.start(9L, COURIER);

        verify(orderService).changeStatus(5L, OrderStatus.SHIPPED, COURIER);
    }

    @Test
    void complete_deliversTheOrderAndKeepsWhoReceivedIt() {
        givenLockedDelivery();
        when(deliveryRepository.saveAndFlush(any(Delivery.class))).thenAnswer(call -> call.getArgument(0));

        DeliveryResponse response = service.complete(9L, " Mme Trabelsi ", PaymentMethod.CARD, COURIER);

        verify(orderService).changeStatus(5L, OrderStatus.DELIVERED, COURIER, PaymentMethod.CARD);
        assertThat(response.recipientName()).isEqualTo("Mme Trabelsi");
    }

    @Test
    void fail_bringsTheOrderBackWithTheReason() {
        givenLockedDelivery();
        when(deliveryRepository.saveAndFlush(any(Delivery.class))).thenAnswer(call -> call.getArgument(0));

        DeliveryResponse response = service.fail(9L,
                new FailDeliveryRequest(DeliveryFailureReason.CUSTOMER_ABSENT, " Personne "), COURIER);

        verify(orderService).returnToConfirmed(5L);
        verify(events).publishEvent(new DeliveryFailedEvent(5L));
        assertThat(response.failedAttempts()).isEqualTo(1);
        assertThat(response.failureReason()).isEqualTo("CUSTOMER_ABSENT");
        assertThat(response.failureNote()).isEqualTo("Personne");
        assertThat(response.failedAt()).isNotNull();
        assertThat(response.startedAt()).isNull();
    }

    @Test
    void theDeliveryOfAnotherCourierIsNotFound() {
        givenLockedDelivery();

        assertThatThrownBy(() -> service.start(9L, "autre@techdistrib.tn"))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.complete(9L, "X", null, "autre@techdistrib.tn"))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(orderService);
    }

    @Test
    void anOpenDeliveryShowsWhatToCollectAndWhenItIsCancelledByItself() {
        Delivery delivery = delivery();
        delivery.setFailedAt(Instant.parse("2026-12-20T08:00:00Z"));
        delivery.setFailureReason(DeliveryFailureReason.CUSTOMER_ABSENT);
        when(deliveryRepository.findByOrderId(5L)).thenReturn(Optional.of(delivery));
        when(deliveryPayments.amountDue(delivery.getOrder())).thenReturn(new BigDecimal("239.000"));

        DeliveryResponse response = service.findByOrder(5L, null).orElseThrow();

        assertThat(response.autoCancelAt()).isEqualTo(Instant.parse("2026-12-21T08:00:00Z"));
        assertThat(response.amountDue()).isEqualByComparingTo("239.000");
    }

    @Test
    void cancelExpiredFailures_cancelsEachOrderOnItsOwn() {
        Instant limit = Instant.parse("2026-12-19T10:00:00Z");
        when(deliveryRepository.findOrderIdsFailedBefore(limit, OrderStatus.CONFIRMED)).thenReturn(List.of(1L, 2L, 3L));
        when(orderService.cancelAfterFailedDelivery(1L, limit)).thenReturn(true);
        when(orderService.cancelAfterFailedDelivery(2L, limit)).thenThrow(new IllegalStateException("Verrou"));
        when(orderService.cancelAfterFailedDelivery(3L, limit)).thenReturn(false);

        assertThat(service.cancelExpiredFailures()).isEqualTo(1);
    }

    @Test
    void cancelExpiredFailures_doesNothing_whenTurnedOff() {
        assertThat(service(0).cancelExpiredFailures()).isZero();
        verifyNoInteractions(deliveryRepository, orderService);
    }

    @Test
    void aCourierRecordsAReturnOnTheInvoiceOfHisDeliveredOrder() {
        Delivery delivery = delivery();
        delivery.getOrder().setStatus(OrderStatus.DELIVERED);
        when(deliveryRepository.findById(9L)).thenReturn(Optional.of(delivery));
        when(deliveryPayments.activeInvoice(5L)).thenReturn(Optional.of(Invoice.builder().id(4L).build()));
        CreateCreditNoteRequest request = new CreateCreditNoteRequest("Abîmé", true, PaymentMethod.CASH,
                List.of(new CreateCreditNoteRequest.Item(1L, 1)));

        service.recordReturn(9L, request, COURIER);
        service.invoice(9L, COURIER);

        verify(creditNoteService).create(4L, request, COURIER);
        verify(invoiceService).findById(4L, null);
        assertThatThrownBy(() -> service.recordReturn(9L, request, "autre@techdistrib.tn"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void aReturnNeedsADeliveredAndInvoicedOrder() {
        Delivery delivery = delivery();
        when(deliveryRepository.findById(9L)).thenReturn(Optional.of(delivery));

        assertThatThrownBy(() -> service.invoice(9L, COURIER))
                .isInstanceOf(ConflictException.class).hasMessageContaining("is not delivered");
        delivery.getOrder().setStatus(OrderStatus.DELIVERED);
        when(deliveryPayments.activeInvoice(5L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.invoice(9L, COURIER))
                .isInstanceOf(ConflictException.class).hasMessageContaining("has no invoice");
        verifyNoInteractions(invoiceService, creditNoteService);
    }
    @Test
    void refuse_needsADeliveryOnTheWay() {
        givenLockedDelivery();

        assertThatThrownBy(() -> service.refuse(9L,
                new RefuseDeliveryRequest("Abîmé", List.of(new RefuseDeliveryRequest.Item(1L, 1))), COURIER))
                .isInstanceOf(ConflictException.class).hasMessageContaining("on the way");
        verify(orderService, never()).refuseItems(any(), any(), any(), any());
    }

    @Test
    void refuse_givesTheRefusedUnitsToTheOrder_untilItIsInvoiced() {
        Delivery delivery = delivery();
        delivery.getOrder().setStatus(OrderStatus.SHIPPED);
        when(deliveryRepository.findOrderId(9L)).thenReturn(Optional.of(5L));
        givenOrder(OrderStatus.SHIPPED, "Tunis");
        when(deliveryRepository.findById(9L)).thenReturn(Optional.of(delivery));
        when(deliveryPayments.activeInvoice(5L)).thenReturn(Optional.empty());
        RefuseDeliveryRequest request = new RefuseDeliveryRequest("Abîmé",
                List.of(new RefuseDeliveryRequest.Item(1L, 1), new RefuseDeliveryRequest.Item(1L, 1)));

        service.refuse(9L, request, COURIER);

        verify(orderService).refuseItems(delivery.getOrder(), Map.of(1L, 2), "Abîmé", COURIER);
        when(deliveryPayments.activeInvoice(5L)).thenReturn(Optional.of(Invoice.builder().id(4L).build()));
        assertThatThrownBy(() -> service.refuse(9L, request, COURIER))
                .isInstanceOf(ConflictException.class).hasMessageContaining("already invoiced");
    }
}
