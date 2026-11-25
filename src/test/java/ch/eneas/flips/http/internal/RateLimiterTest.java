package ch.eneas.flips.http.internal;

import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimiterTest {
    private static final long WINDOW = TimeUnit.SECONDS.toNanos(10);

    private final AtomicLong clock = new AtomicLong(1_000);
    private final RateLimiter limiter = new RateLimiter(2, WINDOW, clock::get);

    @Test
    void check_whenOverLimit_thenRejectsWithRetryAfter() {
        // arrange
        limiter.check("a");
        limiter.check("a");
        // act
        RateLimiter.Decision decision = limiter.check("a");
        // assert
        assertThat(decision.allowed()).isFalse();
        assertThat(decision.retryAfterSeconds()).isBetween(1L, 11L);
    }

    @Test
    void check_whenOtherKey_thenIndependent() {
        // arrange
        limiter.check("a");
        limiter.check("a");
        limiter.check("a");
        // act
        RateLimiter.Decision decision = limiter.check("b");
        // assert
        assertThat(decision.allowed()).isTrue();
    }

    @Test
    void check_whenWindowPassed_thenAllowsAgain() {
        // arrange
        limiter.check("a");
        limiter.check("a");
        limiter.check("a");
        clock.addAndGet(WINDOW);
        // act
        RateLimiter.Decision decision = limiter.check("a");
        // assert
        assertThat(decision.allowed()).isTrue();
    }

    @Test
    void check_whenTooManyKeys_thenRejectsNewKeysButNotKnownOnes() {
        // arrange
        RateLimiter big = new RateLimiter(10, WINDOW, clock::get);
        for (int i = 0; i < RateLimiter.MAX_TRACKED; i++) {
            big.check("k" + i);
        }
        // act
        RateLimiter.Decision newKey = big.check("new");
        RateLimiter.Decision known = big.check("k0");
        // assert
        assertThat(newKey.allowed()).isFalse();
        assertThat(known.allowed()).isTrue();
    }
}
