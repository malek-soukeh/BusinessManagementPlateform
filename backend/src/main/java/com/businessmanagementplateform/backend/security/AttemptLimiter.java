package com.businessmanagementplateform.backend.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Failures counted by key, in memory (D53): {@code max} failures within the window block the key for a while.
 * The failures made during a block do not extend it. Used for the logins and for the PIN of the managers.
 */
public final class AttemptLimiter {

    /** Above this many tracked keys, the stale ones are dropped. */
    private static final int PURGE_ABOVE = 10_000;

    private final Clock clock;
    private final int max;
    private final Duration window;
    private final Duration lock;
    private final Map<String, Attempts> attempts = new ConcurrentHashMap<>();

    public AttemptLimiter(Clock clock, int max, Duration window, Duration lock) {
        this.clock = clock;
        this.max = max;
        this.window = window;
        this.lock = lock;
    }

    /** The end of the block of the key; null when it is not blocked. */
    public Instant lockedUntil(String key) {
        Attempts found = attempts.get(key);
        return found == null ? null : found.lockedUntil(clock.instant());
    }

    /** Counts a failure; true when it is the one that blocks the key. */
    public boolean recordFailure(String key) {
        Instant now = clock.instant();
        if (attempts.size() > PURGE_ABOVE) {
            attempts.values().removeIf(found -> found.stale(now, window));
        }
        return attempts.computeIfAbsent(key, k -> new Attempts()).fail(now, window, max, lock);
    }

    /** Forgets the failures of the key. */
    public void reset(String key) {
        attempts.remove(key);
    }

    /** Whole minutes left until the instant, at least 1. */
    public long minutesUntil(Instant until) {
        return Math.max(1, (secondsUntil(until) + 59) / 60);
    }

    public long secondsUntil(Instant until) {
        return Duration.between(clock.instant(), until).toSeconds();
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
