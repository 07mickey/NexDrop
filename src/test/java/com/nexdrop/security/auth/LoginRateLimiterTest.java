package com.nexdrop.security.auth;

import com.nexdrop.exception.RateLimitExceededException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LoginRateLimiterTest {

    private LoginRateLimiter rateLimiter;

    @BeforeEach
    void setUp() {
        rateLimiter = new LoginRateLimiter();
    }

    @Test
    @DisplayName("Allows attempts within threshold")
    void allowsAttemptsWithinThreshold() {
        String ip = "192.168.1.10";
        String phone = "+919876543210";

        for (int i = 0; i < 4; i++) {
            assertThatCode(() -> rateLimiter.checkRateLimit(ip, phone))
                    .doesNotThrowAnyException();
            rateLimiter.recordFailure(ip, phone);
        }

        // 5th attempt check still allowed before failure
        assertThatCode(() -> rateLimiter.checkRateLimit(ip, phone))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Blocks phone after 5 failed attempts")
    void blocksPhoneAfterFiveFailures() {
        String ip = "192.168.1.10";
        String phone = "+919876543210";

        for (int i = 0; i < 5; i++) {
            rateLimiter.recordFailure(ip, phone);
        }

        assertThatThrownBy(() -> rateLimiter.checkRateLimit(ip, phone))
                .isInstanceOf(RateLimitExceededException.class)
                .hasMessageContaining("Too many failed login attempts for this account");
    }

    @Test
    @DisplayName("Blocks IP after 20 failed attempts even across different phones")
    void blocksIpAfterTwentyFailures() {
        String ip = "10.0.0.5";

        for (int i = 0; i < 20; i++) {
            rateLimiter.recordFailure(ip, "+9190000000" + (i < 10 ? "0" + i : i));
        }

        // Check with an unused phone number: IP must still be blocked
        assertThatThrownBy(() -> rateLimiter.checkRateLimit(ip, "+919999999999"))
                .isInstanceOf(RateLimitExceededException.class)
                .hasMessageContaining("Too many failed login attempts from this network");
    }

    @Test
    @DisplayName("Successful login resets phone counter")
    void successResetsPhoneCounter() {
        String ip = "192.168.1.20";
        String phone = "+919876543211";

        for (int i = 0; i < 4; i++) {
            rateLimiter.recordFailure(ip, phone);
        }

        rateLimiter.recordSuccess(ip, phone);

        // Can record 4 more failures without being blocked
        for (int i = 0; i < 4; i++) {
            assertThatCode(() -> rateLimiter.checkRateLimit(ip, phone))
                    .doesNotThrowAnyException();
            rateLimiter.recordFailure(ip, phone);
        }
    }

    @Test
    @DisplayName("resetAll clears all rate limiting buckets")
    void resetAllClearsBuckets() {
        String ip = "192.168.1.30";
        String phone = "+919876543212";

        for (int i = 0; i < 5; i++) {
            rateLimiter.recordFailure(ip, phone);
        }

        assertThatThrownBy(() -> rateLimiter.checkRateLimit(ip, phone))
                .isInstanceOf(RateLimitExceededException.class);

        rateLimiter.resetAll();

        assertThatCode(() -> rateLimiter.checkRateLimit(ip, phone))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Phone and IP limits operate independently")
    void phoneAndIpLimitsOperateIndependently() {
        String ip1 = "10.0.0.1";
        String ip2 = "10.0.0.2";
        String phone1 = "+919111111111";
        String phone2 = "+919222222222";

        // Block phone1 on ip1
        for (int i = 0; i < 5; i++) {
            rateLimiter.recordFailure(ip1, phone1);
        }

        // phone1 is blocked on any IP
        assertThatThrownBy(() -> rateLimiter.checkRateLimit(ip2, phone1))
                .isInstanceOf(RateLimitExceededException.class);

        // phone2 is NOT blocked on ip2
        assertThatCode(() -> rateLimiter.checkRateLimit(ip2, phone2))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Thread-safe concurrent failure recording enforces threshold accurately")
    void concurrentFailureRecordingIsThreadSafe() throws InterruptedException {
        String ip = "172.16.0.1";
        String phone = "+919333333333";
        int threads = 10;
        java.util.concurrent.ExecutorService executor = java.util.concurrent.Executors.newFixedThreadPool(threads);
        java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(threads);

        for (int i = 0; i < threads; i++) {
            executor.submit(() -> {
                try {
                    rateLimiter.recordFailure(ip, phone);
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await(5, java.util.concurrent.TimeUnit.SECONDS);
        executor.shutdown();

        // 10 concurrent failures recorded; phone threshold (5) must be breached
        assertThatThrownBy(() -> rateLimiter.checkRateLimit(ip, phone))
                .isInstanceOf(RateLimitExceededException.class);
    }
}

