package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.entity.Order;
import com.businessmanagementplateform.backend.entity.Role;
import com.businessmanagementplateform.backend.entity.User;
import com.businessmanagementplateform.backend.enums.RoleType;
import com.businessmanagementplateform.backend.enums.UserStatus;
import com.businessmanagementplateform.backend.exception.ConflictException;
import com.businessmanagementplateform.backend.exception.ErrorCode;
import com.businessmanagementplateform.backend.exception.InvalidRequestException;
import com.businessmanagementplateform.backend.exception.TooManyRequestsException;
import com.businessmanagementplateform.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PosPinServiceTest {

    /** 10:00 in Tunis on 27 December. */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-27T09:00:00Z"), ZoneId.of("Africa/Tunis"));

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private AuditService auditService;

    private PosPinService service;
    private final User cashier = user(7L, "Rim", RoleType.CASHIER, null);
    private final User manager = user(2L, "Sami", RoleType.MANAGER, "pin-hash");

    private static User user(Long id, String firstName, RoleType role, String pinHash) {
        return User.builder().id(id).firstName(firstName).lastName("Test").email(firstName.toLowerCase() + "@techdistrib.tn")
                .role(Role.builder().name(role).build()).status(UserStatus.ACTIVE).posPinHash(pinHash).build();
    }

    private Order sale(User seller, String soldAt) {
        return Order.builder().id(5L).orderNumber("ORD-2026-00005").createdBy(seller).orderDate(Instant.parse(soldAt)).build();
    }

    @BeforeEach
    void setUp() {
        service = new PosPinService(userRepository, passwordEncoder, auditService, CLOCK);
    }

    @Test
    void aManagerAgreesOnHisOwnWithoutPin() {
        assertThat(service.approve(sale(cashier, "2026-11-02T09:00:00Z"), manager, null, null)).isSameAs(manager);
        verifyNoInteractions(userRepository, passwordEncoder);
    }

    @Test
    void aCashierCancelsHisSaleOfTheDayWithThePinOfAManager() {
        when(userRepository.findById(2L)).thenReturn(Optional.of(manager));
        when(passwordEncoder.matches("4821", "pin-hash")).thenReturn(true);

        assertThat(service.approve(sale(cashier, "2026-12-27T07:30:00Z"), cashier, 2L, "4821")).isSameAs(manager);
    }

    @Test
    void aCashierCannotCancelTheSaleOfAnotherDayOrOfAnotherCashier() {
        User other = user(8L, "Ali", RoleType.CASHIER, null);

        // 23:30 in Tunis on 26 December is yesterday, even though it is still the 26th in UTC.
        assertThatThrownBy(() -> service.approve(sale(cashier, "2026-12-26T22:30:00Z"), cashier, 2L, "4821"))
                .isInstanceOfSatisfying(ConflictException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(ErrorCode.SALE_CANCEL_NOT_ALLOWED));
        assertThatThrownBy(() -> service.approve(sale(other, "2026-12-27T07:30:00Z"), cashier, 2L, "4821"))
                .isInstanceOf(ConflictException.class);
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void aCashierNeedsAManagerAndHisPin() {
        assertThatThrownBy(() -> service.approve(sale(cashier, "2026-12-27T07:30:00Z"), cashier, null, null))
                .isInstanceOfSatisfying(InvalidRequestException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(ErrorCode.APPROVAL_REQUIRED));
    }

    @Test
    void aCashierOrAManagerWithoutPinCannotAgree() {
        when(userRepository.findById(9L)).thenReturn(Optional.of(user(9L, "Nour", RoleType.MANAGER, null)));
        when(userRepository.findById(8L)).thenReturn(Optional.of(user(8L, "Ali", RoleType.CASHIER, "pin-hash")));
        Order sale = sale(cashier, "2026-12-27T07:30:00Z");

        assertThatThrownBy(() -> service.approve(sale, cashier, 9L, "4821"))
                .isInstanceOfSatisfying(InvalidRequestException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(ErrorCode.INVALID_POS_PIN));
        assertThatThrownBy(() -> service.approve(sale, cashier, 8L, "4821")).isInstanceOf(InvalidRequestException.class);
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void fiveWrongPinsBlockThePinOfTheManagerAndAreAudited() {
        when(userRepository.findById(2L)).thenReturn(Optional.of(manager));
        when(passwordEncoder.matches("0000", "pin-hash")).thenReturn(false);
        Order sale = sale(cashier, "2026-12-27T07:30:00Z");

        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> service.approve(sale, cashier, 2L, "0000"))
                    .isInstanceOfSatisfying(InvalidRequestException.class,
                            ex -> assertThat(ex.getCode()).isEqualTo(ErrorCode.INVALID_POS_PIN));
        }
        assertThatThrownBy(() -> service.approve(sale, cashier, 2L, "4821"))
                .isInstanceOfSatisfying(TooManyRequestsException.class, ex -> {
                    assertThat(ex.getCode()).isEqualTo(ErrorCode.TOO_MANY_PIN_ATTEMPTS);
                    assertThat(ex.getMessage()).isEqualTo("Too many wrong PINs: try again in 15 minutes");
                });

        ArgumentCaptor<AuditEntry> entry = ArgumentCaptor.forClass(AuditEntry.class);
        verify(auditService, times(1)).record(entry.capture());
        assertThat(entry.getValue().action()).isEqualTo(AuditActions.POS_PIN_BLOCKED);
        assertThat(entry.getValue().userEmail()).isEqualTo("rim@techdistrib.tn");
        assertThat(entry.getValue().entityId()).isEqualTo(2L);
        verify(passwordEncoder, times(5)).matches(any(), any());
    }

    @Test
    void theRightPinForgetsTheWrongOnes() {
        when(userRepository.findById(2L)).thenReturn(Optional.of(manager));
        when(passwordEncoder.matches("0000", "pin-hash")).thenReturn(false);
        when(passwordEncoder.matches("4821", "pin-hash")).thenReturn(true);
        Order sale = sale(cashier, "2026-12-27T07:30:00Z");

        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> service.approve(sale, cashier, 2L, "0000")).isInstanceOf(InvalidRequestException.class);
        }
        service.approve(sale, cashier, 2L, "4821");
        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> service.approve(sale, cashier, 2L, "0000")).isInstanceOf(InvalidRequestException.class);
        }

        assertThat(service.approve(sale, cashier, 2L, "4821")).isSameAs(manager);
        verify(auditService, never()).record(any());
    }

    @Test
    void theApproversAreTheActiveManagersWithAPin() {
        when(userRepository.findByStatusAndRoleNameInAndPosPinHashIsNotNullOrderByFirstNameAscLastNameAsc(
                UserStatus.ACTIVE, Set.of(RoleType.ADMIN, RoleType.MANAGER))).thenReturn(List.of(manager));

        assertThat(service.approvers()).singleElement().satisfies(approver -> {
            assertThat(approver.id()).isEqualTo(2L);
            assertThat(approver.name()).isEqualTo("Sami Test");
        });
    }
}
