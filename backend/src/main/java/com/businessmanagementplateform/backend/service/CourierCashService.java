package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.dto.CashHandoverResponse;
import com.businessmanagementplateform.backend.dto.CourierCashResponse;
import com.businessmanagementplateform.backend.dto.HandOverRequest;
import com.businessmanagementplateform.backend.dto.PageResponse;
import com.businessmanagementplateform.backend.entity.CashHandover;
import com.businessmanagementplateform.backend.entity.CreditNote;
import com.businessmanagementplateform.backend.entity.Customer;
import com.businessmanagementplateform.backend.entity.Invoice;
import com.businessmanagementplateform.backend.entity.Payment;
import com.businessmanagementplateform.backend.entity.User;
import com.businessmanagementplateform.backend.enums.PaymentMethod;
import com.businessmanagementplateform.backend.enums.RoleType;
import com.businessmanagementplateform.backend.exception.ConflictException;
import com.businessmanagementplateform.backend.exception.ErrorCode;
import com.businessmanagementplateform.backend.exception.ResourceNotFoundException;
import com.businessmanagementplateform.backend.repository.CashHandoverRepository;
import com.businessmanagementplateform.backend.repository.CreditNoteRepository;
import com.businessmanagementplateform.backend.repository.PaymentRepository;
import com.businessmanagementplateform.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * The money a courier carries: the cash and cheques he collects at the deliveries, less the cash he gives back
 * for the returns, until he hands it over to a manager who counts it. Card and transfer go straight to the bank.
 */
@Service
@RequiredArgsConstructor
public class CourierCashService {

    static final Set<PaymentMethod> CARRIED = EnumSet.of(PaymentMethod.CASH, PaymentMethod.CHECK);

    private final UserRepository userRepository;
    private final PaymentRepository paymentRepository;
    private final CreditNoteRepository creditNoteRepository;
    private final CashHandoverRepository handoverRepository;
    private final Clock clock;

    /** The couriers who hold something, active or not. */
    @Transactional(readOnly = true)
    public List<CourierCashResponse> pending() {
        return userRepository.findByRoleNameOrderByFirstNameAscLastNameAsc(RoleType.COURIER).stream()
                .map(this::summary)
                .filter(cash -> !cash.items().isEmpty())
                .toList();
    }

    /** What the connected courier holds. */
    @Transactional(readOnly = true)
    public CourierCashResponse mine(String courierEmail) {
        return summary(userRepository.findByEmail(courierEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found")));
    }

    /**
     * The courier gives what he holds: everything collected until now is marked handed over, with the cash the
     * manager counted. A difference needs a note.
     */
    @Transactional
    public CashHandoverResponse handOver(Long courierId, HandOverRequest request, String managerEmail) {
        User courier = userRepository.findByIdForUpdate(courierId)
                .filter(user -> user.getRole().getName() == RoleType.COURIER)
                .orElseThrow(() -> new ResourceNotFoundException("Courier not found with id " + courierId));
        List<Payment> payments = paymentRepository.findNotHandedOver(courierId, CARRIED);
        List<CreditNote> refunds = creditNoteRepository.findRefundsNotHandedOver(courierId, CARRIED);
        if (payments.isEmpty() && refunds.isEmpty()) {
            throw new ConflictException(ErrorCode.NOTHING_TO_HAND_OVER,
                    "The courier " + name(courier) + " has nothing to hand over");
        }
        Totals totals = totals(payments, refunds);
        if (totals.cash().compareTo(request.expectedCash().setScale(3, RoundingMode.HALF_UP)) != 0) {
            throw new ConflictException(ErrorCode.HANDOVER_OUTDATED,
                    "The amounts to hand over changed: " + totals.cash() + " of cash expected now");
        }
        BigDecimal received = request.receivedCash().setScale(3, RoundingMode.HALF_UP);
        String note = request.note() == null || request.note().isBlank() ? null : request.note().trim();
        if (received.compareTo(totals.cash()) != 0 && note == null) {
            throw new ConflictException(ErrorCode.HANDOVER_NOTE_REQUIRED,
                    "A difference of " + received.subtract(totals.cash()) + " needs a note");
        }
        User manager = userRepository.findByEmail(managerEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        CashHandover handover = handoverRepository.save(CashHandover.builder()
                .courier(courier).receivedBy(manager).handedAt(Instant.now(clock))
                .expectedCash(totals.cash()).receivedCash(received)
                .checkCount(totals.checkCount()).checkAmount(totals.checkAmount()).note(note)
                .build());
        payments.forEach(payment -> payment.setHandover(handover));
        refunds.forEach(refund -> refund.setHandover(handover));
        paymentRepository.saveAll(payments);
        creditNoteRepository.saveAll(refunds);
        return toResponse(handover);
    }

    @Transactional(readOnly = true)
    public PageResponse<CashHandoverResponse> history(Pageable pageable) {
        return PageResponse.from(handoverRepository.findAllByOrderByHandedAtDescIdDesc(pageable).map(this::toResponse));
    }

    private record Totals(BigDecimal cash, int checkCount, BigDecimal checkAmount) {
    }

    private static Totals totals(List<Payment> payments, List<CreditNote> refunds) {
        BigDecimal cash = BigDecimal.ZERO;
        BigDecimal checks = BigDecimal.ZERO;
        int checkCount = 0;
        for (Payment payment : payments) {
            if (payment.getMethod() == PaymentMethod.CASH) {
                cash = cash.add(payment.getAmount());
            } else {
                checks = checks.add(payment.getAmount());
                checkCount++;
            }
        }
        for (CreditNote refund : refunds) {
            if (refund.getRefundMethod() == PaymentMethod.CASH) {
                cash = cash.subtract(refund.getRefundAmount());
            } else {
                checks = checks.subtract(refund.getRefundAmount());
            }
        }
        return new Totals(cash.setScale(3, RoundingMode.HALF_UP), checkCount, checks.setScale(3, RoundingMode.HALF_UP));
    }

    private CourierCashResponse summary(User courier) {
        List<Payment> payments = paymentRepository.findNotHandedOver(courier.getId(), CARRIED);
        List<CreditNote> refunds = creditNoteRepository.findRefundsNotHandedOver(courier.getId(), CARRIED);
        List<CourierCashResponse.Item> items = new ArrayList<>();
        payments.forEach(payment -> items.add(item("PAYMENT", payment.getId(), payment.getPaymentDate(),
                payment.getInvoice(), payment.getMethod(), payment.getAmount())));
        refunds.forEach(refund -> items.add(item("REFUND", refund.getId(), refund.getCreatedAt(),
                refund.getInvoice(), refund.getRefundMethod(), refund.getRefundAmount().negate())));
        items.sort(Comparator.comparing(CourierCashResponse.Item::date, Comparator.nullsLast(Comparator.naturalOrder())));
        Totals totals = totals(payments, refunds);
        return new CourierCashResponse(courier.getId(), name(courier), totals.cash(), totals.checkCount(),
                totals.checkAmount(), items);
    }

    private static CourierCashResponse.Item item(String kind, Long id, Instant date, Invoice invoice,
                                                 PaymentMethod method, BigDecimal amount) {
        Customer customer = invoice.getOrder().getCustomer();
        return new CourierCashResponse.Item(kind, id, date, invoice.getOrder().getOrderNumber(),
                invoice.getInvoiceNumber(), customer.getFirstName() + " " + customer.getLastName(), method.name(),
                amount.setScale(3, RoundingMode.HALF_UP));
    }

    private CashHandoverResponse toResponse(CashHandover handover) {
        return new CashHandoverResponse(handover.getId(), handover.getCourier().getId(), name(handover.getCourier()),
                name(handover.getReceivedBy()), handover.getHandedAt(), handover.getExpectedCash(),
                handover.getReceivedCash(), handover.getDifference(), handover.getCheckCount(),
                handover.getCheckAmount(), handover.getNote());
    }

    private static String name(User user) {
        return user.getFirstName() + " " + user.getLastName();
    }
}
