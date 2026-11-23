package com.nexdrop.security.auth;

import com.nexdrop.exception.RateLimitExceededException;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Thread-safe, in-process rate limiter defending the login endpoint (/api/v1/auth/login) against
 * brute-force and credential stuffing attacks.
 *
 * <p>Enforces dual threshold policies without leaking account existence:
 * <ul>
 *   <li>Per-Phone Threshold: Maximum 5 consecutive failed attempts per 15-minute sliding window.</li>
 *   <li>Per-IP Threshold: Maximum 20 consecutive failed attempts per 15-minute sliding window.</li>
 * </ul>
 *
 * <p><strong>Architectural Limitations:</strong>
 * This implementation maintains state in-memory (JVM heap) for simplicity and zero external dependencies.
 * In a horizontally scaled cluster behind a round-robin load balancer, state is not shared between nodes.
 * For distributed production environments, an external Redis-backed rate limiter or an API gateway
 * (e.g., Envoy, Kong, Cloudflare) should be positioned ahead of the application instances.
 */
@Component
public class LoginRateLimiter {

    public static final int MAX_FAILED_ATTEMPTS_PER_PHONE = 5;
    public static final int MAX_FAILED_ATTEMPTS_PER_IP = 20;
    public static final long WINDOW_SECONDS = 15 * 60; // 15 minutes

    private final ConcurrentHashMap<String, AttemptBucket> phoneBuckets = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, AttemptBucket> ipBuckets = new ConcurrentHashMap<>();

    private static class AttemptBucket {
        private final AtomicInteger failureCount = new AtomicInteger(0);
        private volatile long windowStartEpochSecond;

        AttemptBucket(long now) {
            this.windowStartEpochSecond = now;
        }

        boolean isExpired(long now) {
            return (now - windowStartEpochSecond) > WINDOW_SECONDS;
        }

        void reset(long now) {
            failureCount.set(0);
            windowStartEpochSecond = now;
        }

        int increment(long now) {
            if (isExpired(now)) {
                reset(now);
            }
            return failureCount.incrementAndGet();
        }

        int getCount(long now) {
            if (isExpired(now)) {
                return 0;
            }
            return failureCount.get();
        }
    }

    /**
     * Inspects client IP and target phone number against rate limit policies.
     * Throws {@link RateLimitExceededException} if either threshold is breached.
     *
     * @param clientIp caller IP address
     * @param phoneNumber target account phone number
     */
    public void checkRateLimit(String clientIp, String phoneNumber) {
        long now = Instant.now().getEpochSecond();

        if (clientIp != null && !clientIp.isBlank()) {
            AttemptBucket ipBucket = ipBuckets.get(clientIp.trim());
            if (ipBucket != null && ipBucket.getCount(now) >= MAX_FAILED_ATTEMPTS_PER_IP) {
                throw new RateLimitExceededException(
                        "Too many failed login attempts from this network. Please try again in 15 minutes.");
            }
        }

        if (phoneNumber != null && !phoneNumber.isBlank()) {
            AttemptBucket phoneBucket = phoneBuckets.get(normalizePhone(phoneNumber));
            if (phoneBucket != null && phoneBucket.getCount(now) >= MAX_FAILED_ATTEMPTS_PER_PHONE) {
                throw new RateLimitExceededException(
                        "Too many failed login attempts for this account. Please try again in 15 minutes.");
            }
        }
    }

    /**
     * Records a failed authentication attempt against both IP and phone buckets.
     *
     * @param clientIp caller IP address
     * @param phoneNumber target account phone number
     */
    public void recordFailure(String clientIp, String phoneNumber) {
        long now = Instant.now().getEpochSecond();

        if (clientIp != null && !clientIp.isBlank()) {
            ipBuckets.compute(clientIp.trim(), (k, bucket) -> {
                if (bucket == null || bucket.isExpired(now)) {
                    AttemptBucket b = new AttemptBucket(now);
                    b.increment(now);
                    return b;
                }
                bucket.increment(now);
                return bucket;
            });
        }

        if (phoneNumber != null && !phoneNumber.isBlank()) {
            phoneBuckets.compute(normalizePhone(phoneNumber), (k, bucket) -> {
                if (bucket == null || bucket.isExpired(now)) {
                    AttemptBucket b = new AttemptBucket(now);
                    b.increment(now);
                    return b;
                }
                bucket.increment(now);
                return bucket;
            });
        }

        cleanupExpiredIfNecessary(now);
    }

    /**
     * Clears failed attempt tracking upon successful authentication.
     *
     * @param clientIp caller IP address
     * @param phoneNumber target account phone number
     */
    public void recordSuccess(String clientIp, String phoneNumber) {
        if (phoneNumber != null && !phoneNumber.isBlank()) {
            phoneBuckets.remove(normalizePhone(phoneNumber));
        }
    }

    /**
     * Clears all tracking state. Intended for testing and administrative resets.
     */
    public void resetAll() {
        phoneBuckets.clear();
        ipBuckets.clear();
    }

    private String normalizePhone(String phone) {
        return phone.trim().replaceAll("\\s+", "");
    }

    private void cleanupExpiredIfNecessary(long now) {
        if (ipBuckets.size() > 5000) {
            ipBuckets.entrySet().removeIf(e -> e.getValue().isExpired(now));
        }
        if (phoneBuckets.size() > 5000) {
            phoneBuckets.entrySet().removeIf(e -> e.getValue().isExpired(now));
        }
    }
}

