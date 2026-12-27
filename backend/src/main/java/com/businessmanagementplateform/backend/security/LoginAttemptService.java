package com.businessmanagementplateform.backend.security;

import com.businessmanagementplateform.backend.exception.ErrorCode;
import com.businessmanagementplateform.backend.exception.TooManyRequestsException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Limit of the failed logins (D53), kept in memory: one installation runs one backend.
 * <ul>
 *   <li>an e-mail tried from one address: blocked after {@code max-attempts} failures within the window;</li>
 *   <li>one address, whatever the e-mails: blocked after {@code ip-max-attempts} failures, against a scan of the
 *   accounts.</li>
 * </ul>
 * The e-mail alone is never blocked, so that an attacker elsewhere cannot lock the administrator out.
 * A blocked login is refused before the password is checked; a success clears the e-mail of that address.
 */
@Component
public class LoginAttemptService {

    private final AttemptLimiter byAccount;
    private final AttemptLimiter byAddress;

    public LoginAttemptService(Clock clock,
                               @Value("${app.security.login.max-attempts:5}") int maxAttempts,
                               @Value("${app.security.login.ip-max-attempts:20}") int ipMaxAttempts,
                               @Value("${app.security.login.window-minutes:15}") long windowMinutes,
                               @Value("${app.security.login.lock-minutes:15}") long lockMinutes) {
        Duration window = Duration.ofMinutes(windowMinutes);
        Duration lock = Duration.ofMinutes(lockMinutes);
        this.byAccount = new AttemptLimiter(clock, maxAttempts, window, lock);
        this.byAddress = new AttemptLimiter(clock, ipMaxAttempts, window, lock);
    }

    /** Refuses the login while the e-mail from this address, or this address, is blocked. */
    public void check(String email, String address) {
        Instant until = latest(byAccount.lockedUntil(key(email, address)), byAddress.lockedUntil(address));
        if (until != null) {
            throw new TooManyRequestsException(ErrorCode.TOO_MANY_LOGIN_ATTEMPTS,
                    "Too many failed logins: try again in " + byAccount.minutesUntil(until) + " minutes",
                    byAccount.secondsUntil(until));
        }
    }

    /** Counts a failure; true when it is the one that blocks (the caller records it in the audit trail). */
    public boolean recordFailure(String email, String address) {
        boolean accountBlocked = byAccount.recordFailure(key(email, address));
        boolean addressBlocked = byAddress.recordFailure(address);
        return accountBlocked || addressBlocked;
    }

    /** A success forgets the failures of this e-mail from this address (not those of the address). */
    public void recordSuccess(String email, String address) {
        byAccount.reset(key(email, address));
    }

    private static String key(String email, String address) {
        return email + '|' + address;
    }

    private static Instant latest(Instant a, Instant b) {
        if (a == null) {
            return b;
        }
        return b == null || a.isAfter(b) ? a : b;
    }
}
