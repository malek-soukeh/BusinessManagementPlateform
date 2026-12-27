package com.businessmanagementplateform.backend.security;

import com.businessmanagementplateform.backend.exception.ErrorCode;
import com.businessmanagementplateform.backend.exception.TooManyRequestsException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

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

    /** Above this many tracked keys, the stale ones are dropped. */
    private static final int PURGE_ABOVE = 10_000;

    private final Clock clock;
    private final int maxAttempts;
    private final int ipMaxAttempts;
    private final Duration window;
    private final Duration lock;
    private final Map<String, Attempts> byAccount = new ConcurrentHashMap<>();
    private final Map<String, Attempts> byAddress = new ConcurrentHashMap<>();

    public LoginAttemptService(Clock clock,
                               @Value("${app.security.login.max-attempts:5}") int maxAttempts,
                               @Value("${app.security.login.ip-max-attempts:20}") int ipMaxAttempts,
                               @Value("${app.security.login.window-minutes:15}") long windowMinutes,
                               @Value("${app.security.login.lock-minutes:15}") long lockMinutes) {
        this.clock = clock;
        this.maxAttempts = maxAttempts;
        this.ipMaxAttempts = ipMaxAttempts;
        this.window = Duration.ofMinutes(windowMinutes);
        this.lock = Duration.ofMinutes(lockMinutes);
    }

    /** Refuses the login while the e-mail from this address, or this address, is blocked. */
    public void check(String email, String address) {
        Instant now = clock.instant();
        Instant until = latest(lockedUntil(byAccount.get(key(email, address)), now),
                lockedUntil(byAddress.get(address), now));
        if (until != null) {
            long minutes = Math.max(1, (Duration.between(now, until).toSeconds() + 59) / 60);
            throw new TooManyRequestsException(ErrorCode.TOO_MANY_LOGIN_ATTEMPTS,
                    "Too many failed logins: try again in " + minutes + " minutes",
                    Duration.between(now, until).toSeconds());
        }
    }

    /** Counts a failure; true when it is the one that blocks (the caller records it in the audit trail). */
    public boolean recordFailure(String email, String address) {
        Instant now = clock.instant();
        if (byAccount.size() + byAddress.size() > PURGE_ABOVE) {
            purge(now);
        }
        boolean accountBlocked = byAccount.computeIfAbsent(key(email, address), k -> new Attempts())
                .fail(now, window, maxAttempts, lock);
        boolean addressBlocked = byAddress.computeIfAbsent(address, k -> new Attempts())
                .fail(now, window, ipMaxAttempts, lock);
        return accountBlocked || addressBlocked;
    }

    /** A success forgets the failures of this e-mail from this address (not those of the address). */
    public void recordSuccess(String email, String address) {
        byAccount.remove(key(email, address));
    }

    private void purge(Instant now) {
        byAccount.values().removeIf(attempts -> attempts.stale(now, window));
        byAddress.values().removeIf(attempts -> attempts.stale(now, window));
    }

    private static String key(String email, String address) {
        return email + '|' + address;
    }

    private static Instant lockedUntil(Attempts attempts, Instant now) {
        return attempts == null ? null : attempts.lockedUntil(now);
    }

    private static Instant latest(Instant a, Instant b) {
        if (a == null) {
            return b;
        }
        return b == null || a.isAfter(b) ? a : b;
    }

    /** The failures of one key within the window, and the end of its block. */
    private static final class Attempts {

        private final Deque<Instant> failures = new ArrayDeque<>();
        private Instant lockedUntil;

        synchronized boolean fail(Instant now, Duration window, int max, Duration lock) {
            if (lockedUntil != null && now.isBefore(lockedUntil)) {
                return false;
            }
            drop(now, window);
            failures.addLast(now);
            if (failures.size() >= max) {
                failures.clear();
                lockedUntil = now.plus(lock);
                return true;
            }
            return false;
        }

        synchronized Instant lockedUntil(Instant now) {
            return lockedUntil != null && now.isBefore(lockedUntil) ? lockedUntil : null;
        }

        synchronized boolean stale(Instant now, Duration window) {
            drop(now, window);
            return failures.isEmpty() && lockedUntil(now) == null;
        }

        private void drop(Instant now, Duration window) {
            Instant start = now.minus(window);
            while (!failures.isEmpty() && !failures.peekFirst().isAfter(start)) {
                failures.removeFirst();
            }
        }
    }
}
