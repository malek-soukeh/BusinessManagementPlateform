package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.dto.CashHandoverResponse;
import com.businessmanagementplateform.backend.dto.CourierCashResponse;
import com.businessmanagementplateform.backend.dto.HandOverRequest;
import com.businessmanagementplateform.backend.entity.CashHandover;
import com.businessmanagementplateform.backend.entity.CreditNote;
import com.businessmanagementplateform.backend.entity.Customer;
import com.businessmanagementplateform.backend.entity.Invoice;
import com.businessmanagementplateform.backend.entity.Order;
import com.businessmanagementplateform.backend.entity.Payment;
import com.businessmanagementplateform.backend.entity.Role;
import com.businessmanagementplateform.backend.entity.User;
import com.businessmanagementplateform.backend.enums.PaymentMethod;
import com.businessmanagementplateform.backend.enums.RoleType;
import com.businessmanagementplateform.backend.exception.ConflictException;
import com.businessmanagementplateform.backend.exception.ResourceNotFoundException;
import com.businessmanagementplateform.backend.repository.CashHandoverRepository;
import com.businessmanagementplateform.backend.repository.CreditNoteRepository;
import com.businessmanagementplateform.backend.repository.PaymentRepository;
import com.businessmanagementplateform.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CourierCashServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-21T17:00:00Z");
    private static final String COURIER = "livreur@techdistrib.tn";
    private static final String MANAGER = "manager@techdistrib.tn";

    @Mock
    private UserRepository userRepository;
    @Mock
    private PaymentRepository paymentRepository;
    @Mock
    private CreditNoteRepository creditNoteRepository;
    @Mock
    private CashHandoverRepository handoverRepository;

    private CourierCashService service;
    private final User courier = user(6L, "Nabil", RoleType.COURIER);
    private final Invoice invoice = Invoice.builder().invoiceNumber("INV-2026-00004").order(Order.builder()
            .orderNumber("ORD-2026-00007").customer(Customer.builder().firstName("Sami").lastName("Trabelsi").build())
            .build()).build();
    private final List<Payment> payments = List.of(payment(1L, PaymentMethod.CASH, "100.000"),
            payment(2L, PaymentMethod.CHECK, "50.000"));
    private final CreditNote refund = CreditNote.builder().id(3L).invoice(invoice).refundMethod(PaymentMethod.CASH)
            .refundAmount(new BigDecimal("20.000")).build();

    @BeforeEach
    void setUp() {
        service = new CourierCashService(userRepository, paymentRepository, creditNoteRepository, handoverRepository,
                Clock.fixed(NOW, ZoneId.of("Africa/Tunis")));
    }

    private static User user(Long id, String firstName, RoleType roleType) {
        Role role = new Role();
        role.setName(roleType);
        return User.builder().id(id).firstName(firstName).lastName("Test").role(role).build();
    }

    private Payment payment(Long id, PaymentMethod method, String amount) {
        return Payment.builder().id(id).invoice(invoice).method(method).amount(new BigDecimal(amount)).paymentDate(NOW).build();
    }

    private void givenHeld() {
        when(paymentRepository.findNotHandedOver(6L, CourierCashService.CARRIED)).thenReturn(payments);
        when(creditNoteRepository.findRefundsNotHandedOver(6L, CourierCashService.CARRIED)).thenReturn(List.of(refund));
    }

    @Test
    void theCourierHoldsTheCashCollectedLessTheCashGivenBack_andHisCheques() {
        when(userRepository.findByEmail(COURIER)).thenReturn(Optional.of(courier));
        givenHeld();

        CourierCashResponse held = service.mine(COURIER);

        assertThat(held.cashAmount()).isEqualByComparingTo("80.000");
        assertThat(held.checkCount()).isEqualTo(1);
        assertThat(held.checkAmount()).isEqualByComparingTo("50.000");
        assertThat(held.items()).extracting(CourierCashResponse.Item::kind).containsExactly("PAYMENT", "PAYMENT", "REFUND");
        assertThat(held.items().get(2).amount()).isEqualByComparingTo("-20.000");
        assertThat(held.items().get(0).customerName()).isEqualTo("Sami Trabelsi");
    }

    @Test
    void pending_leavesOutTheCouriersWhoHoldNothing() {
        User other = user(7L, "Ali", RoleType.COURIER);
        when(userRepository.findByRoleNameOrderByFirstNameAscLastNameAsc(RoleType.COURIER)).thenReturn(List.of(courier, other));
        givenHeld();

        assertThat(service.pending()).extracting(CourierCashResponse::courierId).containsExactly(6L);
    }

    @Test
    void handOver_marksEverythingHandedOver_withTheCashCounted() {
        when(userRepository.findByIdForUpdate(6L)).thenReturn(Optional.of(courier));
        givenHeld();
        when(userRepository.findByEmail(MANAGER)).thenReturn(Optional.of(user(1L, "Manager", RoleType.MANAGER)));
        when(handoverRepository.save(any(CashHandover.class))).thenAnswer(call -> call.getArgument(0));

        assertThatThrownBy(() -> service.handOver(6L, new HandOverRequest(new BigDecimal("100"), new BigDecimal("100"), null), MANAGER))
                .isInstanceOf(ConflictException.class).hasMessageContaining("changed: 80.000");
        assertThatThrownBy(() -> service.handOver(6L, new HandOverRequest(new BigDecimal("80"), new BigDecimal("79"), " "), MANAGER))
                .isInstanceOf(ConflictException.class).hasMessageContaining("needs a note");
        CashHandoverResponse handover = service.handOver(6L,
                new HandOverRequest(new BigDecimal("80"), new BigDecimal("79"), " Manque 1 DT "), MANAGER);

        assertThat(handover.difference()).isEqualByComparingTo("-1.000");
        assertThat(handover.checkAmount()).isEqualByComparingTo("50.000");
        assertThat(handover.note()).isEqualTo("Manque 1 DT");
        assertThat(handover.handedAt()).isEqualTo(NOW);
        assertThat(payments).allMatch(payment -> payment.getHandover() != null);
        assertThat(refund.getHandover()).isNotNull();
        verify(paymentRepository).saveAll(payments);
    }

    @Test
    void handOver_needsSomethingHeld() {
        when(userRepository.findByIdForUpdate(6L)).thenReturn(Optional.of(courier));
        when(paymentRepository.findNotHandedOver(6L, CourierCashService.CARRIED)).thenReturn(List.of());
        when(creditNoteRepository.findRefundsNotHandedOver(6L, CourierCashService.CARRIED)).thenReturn(List.of());

        assertThatThrownBy(() -> service.handOver(6L, new HandOverRequest(BigDecimal.ZERO, BigDecimal.ZERO, null), MANAGER))
                .isInstanceOf(ConflictException.class).hasMessageContaining("nothing to hand over");
        verifyNoInteractions(handoverRepository);
    }

    @Test
    void handOver_isOnlyForACourier() {
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user(1L, "Manager", RoleType.MANAGER)));

        assertThatThrownBy(() -> service.handOver(1L, new HandOverRequest(BigDecimal.ZERO, BigDecimal.ZERO, null), MANAGER))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
