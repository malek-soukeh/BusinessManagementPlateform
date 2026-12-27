package com.businessmanagementplateform.backend.security;

import com.businessmanagementplateform.backend.exception.ErrorCode;
import com.businessmanagementplateform.backend.exception.TooManyRequestsException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LoginAttemptServiceTest {

    private static final String EMAIL = "admin@techdistrib.tn";
    private static final String HOME = "192.168.1.20";

    /** A clock the test moves forward. */
    private static final class MovingClock extends Clock {
        private Instant now = Instant.parse("2026-12-27T10:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private final MovingClock clock = new MovingClock();
    /** 5 failures for an e-mail from an address, 20 for an address; within 15 minutes; blocked 15 minutes. */
    private final LoginAttemptService attempts = new LoginAttemptService(clock, 5, 20, 15, 15);

    private boolean fail(String email, String address, int times) {
        boolean blocked = false;
        for (int i = 0; i < times; i++) {
            blocked = attempts.recordFailure(email, address);
        }
        return blocked;
    }

    @Test
    void theFifthFailureBlocksTheEmailFromThatAddressForFifteenMinutes() {
        assertThat(fail(EMAIL, HOME, 4)).isFalse();
        assertThatCode(() -> attempts.check(EMAIL, HOME)).doesNotThrowAnyException();

        assertThat(fail(EMAIL, HOME, 1)).isTrue();

        assertThatThrownBy(() -> attempts.check(EMAIL, HOME))
                .isInstanceOfSatisfying(TooManyRequestsException.class, ex -> {
                    assertThat(ex.getCode()).isEqualTo(ErrorCode.TOO_MANY_LOGIN_ATTEMPTS);
                    assertThat(ex.getMessage()).isEqualTo("Too many failed logins: try again in 15 minutes");
                    assertThat(ex.getRetryAfterSeconds()).isEqualTo(900);
                });
        clock.advance(Duration.ofMinutes(14));
        assertThatThrownBy(() -> attempts.check(EMAIL, HOME)).hasMessageContaining("in 1 minutes");
        clock.advance(Duration.ofMinutes(1));
        assertThatCode(() -> attempts.check(EMAIL, HOME)).doesNotThrowAnyException();
    }

    @Test
    void theAdministratorStillLogsInFromElsewhereWhileAnAttackerIsBlocked() {
        fail(EMAIL, "203.0.113.9", 5);

        assertThatThrownBy(() -> attempts.check(EMAIL, "203.0.113.9")).isInstanceOf(TooManyRequestsException.class);
        assertThatCode(() -> attempts.check(EMAIL, HOME)).doesNotThrowAnyException();
    }

    @Test
    void failuresOlderThanTheWindowAreForgotten() {
        fail(EMAIL, HOME, 4);
        clock.advance(Duration.ofMinutes(16));

        assertThat(fail(EMAIL, HOME, 4)).isFalse();
        assertThatCode(() -> attempts.check(EMAIL, HOME)).doesNotThrowAnyException();
    }

    @Test
    void aSuccessClearsTheFailuresOfTheEmail() {
        fail(EMAIL, HOME, 4);
        attempts.recordSuccess(EMAIL, HOME);

        assertThat(fail(EMAIL, HOME, 4)).isFalse();
        assertThatCode(() -> attempts.check(EMAIL, HOME)).doesNotThrowAnyException();
    }

    @Test
    void anAddressTryingManyEmailsIsBlockedForAllOfThem() {
        for (int i = 0; i < 19; i++) {
            assertThat(attempts.recordFailure("user" + i + "@techdistrib.tn", "203.0.113.9")).isFalse();
        }
        assertThat(attempts.recordFailure("user19@techdistrib.tn", "203.0.113.9")).isTrue();

        assertThatThrownBy(() -> attempts.check("someone.else@techdistrib.tn", "203.0.113.9"))
                .isInstanceOf(TooManyRequestsException.class);
        assertThatCode(() -> attempts.check("someone.else@techdistrib.tn", HOME)).doesNotThrowAnyException();
    }

    @Test
    void theFailuresDuringABlockDoNotExtendIt() {
        fail(EMAIL, HOME, 5);
        clock.advance(Duration.ofMinutes(10));

        assertThat(fail(EMAIL, HOME, 3)).isFalse();
        clock.advance(Duration.ofMinutes(5));

        assertThatCode(() -> attempts.check(EMAIL, HOME)).doesNotThrowAnyException();
    }
}
