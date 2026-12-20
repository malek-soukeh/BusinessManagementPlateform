package com.businessmanagementplateform.backend.service;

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

    private DeliveryService service;

    @BeforeEach
    void setUp() {
        service = new DeliveryService(deliveryRepository, orderRepository, userRepository, orderService,
                new DeliveryMapper());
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
        order.addItem(OrderItem.builder().id(1L).quantity(2).unitPrice(new BigDecimal("100.000"))
                .product(Product.builder().id(7L).reference("PC001").name("Portable").build()).build());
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

        DeliveryResponse response = service.complete(9L, " Mme Trabelsi ", COURIER);

        verify(orderService).changeStatus(5L, OrderStatus.DELIVERED, COURIER);
        assertThat(response.recipientName()).isEqualTo("Mme Trabelsi");
    }

    @Test
    void fail_bringsTheOrderBackWithTheReason() {
        givenLockedDelivery();
        when(deliveryRepository.saveAndFlush(any(Delivery.class))).thenAnswer(call -> call.getArgument(0));

        DeliveryResponse response = service.fail(9L,
                new FailDeliveryRequest(DeliveryFailureReason.CUSTOMER_ABSENT, " Personne "), COURIER);

        verify(orderService).returnToConfirmed(5L);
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
        assertThatThrownBy(() -> service.complete(9L, "X", "autre@techdistrib.tn"))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(orderService);
    }
}
