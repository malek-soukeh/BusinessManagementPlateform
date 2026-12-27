package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.dto.SaleApproverResponse;
import com.businessmanagementplateform.backend.entity.Order;
import com.businessmanagementplateform.backend.entity.User;
import com.businessmanagementplateform.backend.enums.RoleType;
import com.businessmanagementplateform.backend.enums.UserStatus;
import com.businessmanagementplateform.backend.exception.ConflictException;
import com.businessmanagementplateform.backend.exception.ErrorCode;
import com.businessmanagementplateform.backend.exception.InvalidRequestException;
import com.businessmanagementplateform.backend.exception.TooManyRequestsException;
import com.businessmanagementplateform.backend.repository.UserRepository;
import com.businessmanagementplateform.backend.security.AttemptLimiter;
import org.springframework.stereotype.Service;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * The agreement of a manager to cancel a sale at the counter (D54). A manager or an administrator cancels on his
 * own; a cashier cancels only his own sales of the day, with a manager who types his PIN on the register.
 * 5 wrong PINs within 15 minutes block the PIN of that manager for 15 minutes.
 */
@Service
public class PosPinService {

    private static final Set<RoleType> APPROVER_ROLES = Set.of(RoleType.ADMIN, RoleType.MANAGER);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final Clock clock;
    private final AttemptLimiter wrongPins;

    public PosPinService(UserRepository userRepository, PasswordEncoder passwordEncoder, AuditService auditService,
                         Clock clock) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.clock = clock;
        this.wrongPins = new AttemptLimiter(clock, 5, Duration.ofMinutes(15), Duration.ofMinutes(15));
    }

    public static boolean canApprove(User user) {
        return APPROVER_ROLES.contains(user.getRole().getName());
    }

    /** The managers a cashier can ask, by name. */
    public List<SaleApproverResponse> approvers() {
        return userRepository.findByStatusAndRoleNameInAndPosPinHashIsNotNullOrderByFirstNameAscLastNameAsc(
                        UserStatus.ACTIVE, APPROVER_ROLES).stream()
                .map(user -> new SaleApproverResponse(user.getId(), user.getFirstName() + " " + user.getLastName()))
                .toList();
    }

    /** Who agrees to cancel the sale; refuses when the user may not cancel it. */
    public User approve(Order order, User user, Long approverId, String pin) {
        if (canApprove(user)) {
            return user;
        }
        LocalDate today = LocalDate.now(clock);
        boolean own = order.getCreatedBy().getId() != null && order.getCreatedBy().getId().equals(user.getId());
        if (!own || !order.getOrderDate().atZone(clock.getZone()).toLocalDate().equals(today)) {
            throw new ConflictException(ErrorCode.SALE_CANCEL_NOT_ALLOWED,
                    "A cashier can only cancel his own sales of the day: " + order.getOrderNumber());
        }
        if (approverId == null || pin == null || pin.isBlank()) {
            throw new InvalidRequestException(ErrorCode.APPROVAL_REQUIRED,
                    "A manager and his PIN are required to cancel a sale");
        }
        String key = String.valueOf(approverId);
        Instant until = wrongPins.lockedUntil(key);
        if (until != null) {
            throw new TooManyRequestsException(ErrorCode.TOO_MANY_PIN_ATTEMPTS,
                    "Too many wrong PINs: try again in " + wrongPins.minutesUntil(until) + " minutes",
                    wrongPins.secondsUntil(until));
        }
        User approver = userRepository.findById(approverId)
                .filter(found -> found.getStatus() == UserStatus.ACTIVE && canApprove(found))
                .filter(found -> found.getPosPinHash() != null)
                .orElseThrow(() -> new InvalidRequestException(ErrorCode.INVALID_POS_PIN, "Wrong PIN"));
        if (!passwordEncoder.matches(pin, approver.getPosPinHash())) {
            if (wrongPins.recordFailure(key)) {
                auditService.record(new AuditEntry(user.getEmail(), AuditActions.POS_PIN_BLOCKED, "USER",
                        approver.getId(), approver.getEmail(), "POST", "/api/sales/" + order.getId() + "/cancel",
                        "Too many wrong PINs typed on the register of " + user.getEmail()));
            }
            throw new InvalidRequestException(ErrorCode.INVALID_POS_PIN, "Wrong PIN");
        }
        wrongPins.reset(key);
        return approver;
    }
}
