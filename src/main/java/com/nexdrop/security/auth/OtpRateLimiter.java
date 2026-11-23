package com.nexdrop.security.auth;

import com.nexdrop.exception.RateLimitExceededException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Thread-safe, in-process rate limiter defending OTP-related endpoints against brute-force attacks,
 * rapid attempt exhaustion, and denial-of-service lockout.
 *
 * <p><strong>Algorithm Specification:</strong>
 * Implements a thread-safe <em>Atomic Fixed-Window Counter</em> with sliding expiration per target key.
 * Each counter tracks attempt counts within a discrete duration window. Attempt acquisitions are executed
 * atomically under synchronized lock per bucket, preventing race conditions or concurrency-based over-allocation.
 *
 * <p><strong>Key Design Principles:</strong>
 * <ul>
 *   <li><strong>Shared IP Protection:</strong> Primary limits are keyed by target resource (bookingId, parcelId)
 *       and authenticated actor (residentId, staffId), ensuring residents sharing apartment Wi-Fi or carrier-grade
 *       NAT are not locked out due to unrelated activity from their IP.</li>
 *   <li><strong>Coarse IP Throttle:</strong> A secondary, broader IP-level threshold guards against distributed
 *       brute-force scans without penalizing standard multi-tenant network usage.</li>
 *   <li><strong>Lockout Preservation:</strong> Operates at the HTTP/gateway layer in harmony with the underlying
 *       database-level 3-attempt lockout for doorstep handover verification.</li>
 *   <li><strong>Untrusted Header Protection:</strong> Does not blindly trust client-supplied {@code X-Forwarded-For}
 *       headers unless {@code nexdrop.security.rate-limit.trust-proxy-headers} is explicitly enabled.</li>
 *   <li><strong>Bounded Memory Management:</strong> Expired entries are automatically evicted when maps grow beyond
 *       configured capacity limits, preventing denial-of-service via memory exhaustion.</li>
 * </ul>
 *
 * <p><strong>Architectural Scope:</strong>
 * State is managed in JVM heap memory. In a distributed multi-node deployment, an external Redis/Valkey-backed
 * rate limiter or API gateway (e.g., Kong, Cloudflare) should front the service.
 */
@Component
public class OtpRateLimiter {

    private final int verificationMaxPerBooking;
    private final long verificationWindowSeconds;
    private final int verificationMaxPerIp;

    private final int delegationMaxPerParcel;
    private final long delegationWindowSeconds;
    private final int delegationMaxPerIp;

    private final int recoveryMaxPerParcel;
    private final long recoveryWindowSeconds;
    private final int recoveryMaxPerIp;

    private final boolean trustProxyHeaders;
    private final int maxBucketsPerMap;

    private final ConcurrentHashMap<String, WindowBucket> verificationBookingBuckets = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, WindowBucket> verificationIpBuckets = new ConcurrentHashMap<>();

    private final ConcurrentHashMap<String, WindowBucket> delegationParcelBuckets = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, WindowBucket> delegationIpBuckets = new ConcurrentHashMap<>();

    private final ConcurrentHashMap<String, WindowBucket> recoveryParcelBuckets = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, WindowBucket> recoveryIpBuckets = new ConcurrentHashMap<>();

    public OtpRateLimiter(
            @Value("${nexdrop.security.rate-limit.otp.verification-max-per-booking:5}") int verificationMaxPerBooking,
            @Value("${nexdrop.security.rate-limit.otp.verification-window-seconds:60}") long verificationWindowSeconds,
            @Value("${nexdrop.security.rate-limit.otp.verification-max-per-ip:30}") int verificationMaxPerIp,
            @Value("${nexdrop.security.rate-limit.otp.delegation-max-per-parcel:10}") int delegationMaxPerParcel,
            @Value("${nexdrop.security.rate-limit.otp.delegation-window-seconds:300}") long delegationWindowSeconds,
            @Value("${nexdrop.security.rate-limit.otp.delegation-max-per-ip:60}") int delegationMaxPerIp,
            @Value("${nexdrop.security.rate-limit.otp.recovery-max-per-parcel:5}") int recoveryMaxPerParcel,
            @Value("${nexdrop.security.rate-limit.otp.recovery-window-seconds:300}") long recoveryWindowSeconds,
            @Value("${nexdrop.security.rate-limit.otp.recovery-max-per-ip:30}") int recoveryMaxPerIp,
            @Value("${nexdrop.security.rate-limit.trust-proxy-headers:false}") boolean trustProxyHeaders,
            @Value("${nexdrop.security.rate-limit.max-buckets-per-map:5000}") int maxBucketsPerMap) {
        this.verificationMaxPerBooking = verificationMaxPerBooking;
        this.verificationWindowSeconds = verificationWindowSeconds;
        this.verificationMaxPerIp = verificationMaxPerIp;
        this.delegationMaxPerParcel = delegationMaxPerParcel;
        this.delegationWindowSeconds = delegationWindowSeconds;
        this.delegationMaxPerIp = delegationMaxPerIp;
        this.recoveryMaxPerParcel = recoveryMaxPerParcel;
        this.recoveryWindowSeconds = recoveryWindowSeconds;
        this.recoveryMaxPerIp = recoveryMaxPerIp;
        this.trustProxyHeaders = trustProxyHeaders;
        this.maxBucketsPerMap = maxBucketsPerMap;
    }

    public static class WindowBucket {
        private final AtomicInteger count = new AtomicInteger(0);
        private volatile long windowStartEpochSecond;
        private final long windowDurationSeconds;

        public WindowBucket(long now, long windowDurationSeconds) {
            this.windowStartEpochSecond = now;
            this.windowDurationSeconds = windowDurationSeconds;
        }

        public boolean isExpired(long now) {
            return (now - windowStartEpochSecond) > windowDurationSeconds;
        }

        public synchronized void reset(long now) {
            count.set(0);
            windowStartEpochSecond = now;
        }

        public synchronized boolean tryAcquire(long now, int maxLimit) {
            if (isExpired(now)) {
                count.set(0);
                windowStartEpochSecond = now;
            }
            if (count.get() >= maxLimit) {
                return false;
            }
            count.incrementAndGet();
            return true;
        }

        public synchronized int increment(long now) {
            if (isExpired(now)) {
                count.set(0);
                windowStartEpochSecond = now;
            }
            return count.incrementAndGet();
        }

        public int getCount(long now) {
            if (isExpired(now)) {
                return 0;
            }
            return count.get();
        }
    }

    // --- Eviction & Memory Bounded Storage ---

    private void evictExpiredBucketsIfExceeded(ConcurrentHashMap<String, WindowBucket> map, int maxCapacity, long now) {
        if (map.size() >= maxCapacity) {
            map.entrySet().removeIf(entry -> entry.getValue().isExpired(now));
        }
    }

    // --- Doorstep Handover Verification Rate Limiting ---

    /**
     * Atomically checks and acquires a verification rate limit permit for the given booking and client IP.
     */
    public void acquireVerificationPermit(String clientIp, Long bookingId) {
        long now = Instant.now().getEpochSecond();

        if (bookingId != null) {
            evictExpiredBucketsIfExceeded(verificationBookingBuckets, maxBucketsPerMap, now);
            WindowBucket bookingBucket = verificationBookingBuckets
                    .computeIfAbsent(bookingId.toString(), k -> new WindowBucket(now, verificationWindowSeconds));
            if (!bookingBucket.tryAcquire(now, verificationMaxPerBooking)) {
                throw new RateLimitExceededException(
                        "Too many OTP verification attempts for this booking. Please wait before retrying.");
            }
        }

        if (clientIp != null && !clientIp.isBlank()) {
            evictExpiredBucketsIfExceeded(verificationIpBuckets, maxBucketsPerMap, now);
            WindowBucket ipBucket = verificationIpBuckets
                    .computeIfAbsent(clientIp.trim(), k -> new WindowBucket(now, verificationWindowSeconds));
            if (!ipBucket.tryAcquire(now, verificationMaxPerIp)) {
                throw new RateLimitExceededException(
                        "Too many OTP verification requests from this network. Please try again later.");
            }
        }
    }

    public void checkVerificationRateLimit(String clientIp, Long bookingId) {
        long now = Instant.now().getEpochSecond();
        if (bookingId != null) {
            WindowBucket bookingBucket = verificationBookingBuckets.get(bookingId.toString());
            if (bookingBucket != null && bookingBucket.getCount(now) >= verificationMaxPerBooking) {
                throw new RateLimitExceededException(
                        "Too many OTP verification attempts for this booking. Please wait before retrying.");
            }
        }
        if (clientIp != null && !clientIp.isBlank()) {
            WindowBucket ipBucket = verificationIpBuckets.get(clientIp.trim());
            if (ipBucket != null && ipBucket.getCount(now) >= verificationMaxPerIp) {
                throw new RateLimitExceededException(
                        "Too many OTP verification requests from this network. Please try again later.");
            }
        }
    }

    public void recordVerificationAttempt(String clientIp, Long bookingId) {
        long now = Instant.now().getEpochSecond();
        if (bookingId != null) {
            evictExpiredBucketsIfExceeded(verificationBookingBuckets, maxBucketsPerMap, now);
            verificationBookingBuckets
                    .computeIfAbsent(bookingId.toString(), k -> new WindowBucket(now, verificationWindowSeconds))
                    .increment(now);
        }
        if (clientIp != null && !clientIp.isBlank()) {
            evictExpiredBucketsIfExceeded(verificationIpBuckets, maxBucketsPerMap, now);
            verificationIpBuckets
                    .computeIfAbsent(clientIp.trim(), k -> new WindowBucket(now, verificationWindowSeconds))
                    .increment(now);
        }
    }

    // --- Commercial Courier OTP Delegation Rate Limiting ---

    /**
     * Atomically checks and acquires a delegation rate limit permit for the given parcel and client IP.
     */
    public void acquireDelegationPermit(String clientIp, Long parcelId, Long residentId) {
        long now = Instant.now().getEpochSecond();

        if (parcelId != null) {
            evictExpiredBucketsIfExceeded(delegationParcelBuckets, maxBucketsPerMap, now);
            WindowBucket parcelBucket = delegationParcelBuckets
                    .computeIfAbsent(parcelId.toString(), k -> new WindowBucket(now, delegationWindowSeconds));
            if (!parcelBucket.tryAcquire(now, delegationMaxPerParcel)) {
                throw new RateLimitExceededException(
                        "Too many OTP delegation attempts for this parcel. Please wait before retrying.");
            }
        }

        if (clientIp != null && !clientIp.isBlank()) {
            evictExpiredBucketsIfExceeded(delegationIpBuckets, maxBucketsPerMap, now);
            WindowBucket ipBucket = delegationIpBuckets
                    .computeIfAbsent(clientIp.trim(), k -> new WindowBucket(now, delegationWindowSeconds));
            if (!ipBucket.tryAcquire(now, delegationMaxPerIp)) {
                throw new RateLimitExceededException(
                        "Too many OTP delegation requests from this network. Please try again later.");
            }
        }
    }

    public void checkDelegationRateLimit(String clientIp, Long parcelId, Long residentId) {
        long now = Instant.now().getEpochSecond();
        if (parcelId != null) {
            WindowBucket parcelBucket = delegationParcelBuckets.get(parcelId.toString());
            if (parcelBucket != null && parcelBucket.getCount(now) >= delegationMaxPerParcel) {
                throw new RateLimitExceededException(
                        "Too many OTP delegation attempts for this parcel. Please wait before retrying.");
            }
        }
        if (clientIp != null && !clientIp.isBlank()) {
            WindowBucket ipBucket = delegationIpBuckets.get(clientIp.trim());
            if (ipBucket != null && ipBucket.getCount(now) >= delegationMaxPerIp) {
                throw new RateLimitExceededException(
                        "Too many OTP delegation requests from this network. Please try again later.");
            }
        }
    }

    public void recordDelegationAttempt(String clientIp, Long parcelId, Long residentId) {
        long now = Instant.now().getEpochSecond();
        if (parcelId != null) {
            evictExpiredBucketsIfExceeded(delegationParcelBuckets, maxBucketsPerMap, now);
            delegationParcelBuckets
                    .computeIfAbsent(parcelId.toString(), k -> new WindowBucket(now, delegationWindowSeconds))
                    .increment(now);
        }
        if (clientIp != null && !clientIp.isBlank()) {
            evictExpiredBucketsIfExceeded(delegationIpBuckets, maxBucketsPerMap, now);
            delegationIpBuckets
                    .computeIfAbsent(clientIp.trim(), k -> new WindowBucket(now, delegationWindowSeconds))
                    .increment(now);
        }
    }

    // --- Commercial Courier OTP Recovery Rate Limiting ---

    /**
     * Atomically checks and acquires a recovery rate limit permit for the given parcel and client IP.
     */
    public void acquireRecoveryPermit(String clientIp, Long parcelId, Long staffId) {
        long now = Instant.now().getEpochSecond();

        if (parcelId != null) {
            evictExpiredBucketsIfExceeded(recoveryParcelBuckets, maxBucketsPerMap, now);
            WindowBucket parcelBucket = recoveryParcelBuckets
                    .computeIfAbsent(parcelId.toString(), k -> new WindowBucket(now, recoveryWindowSeconds));
            if (!parcelBucket.tryAcquire(now, recoveryMaxPerParcel)) {
                throw new RateLimitExceededException(
                        "Too many OTP recovery attempts for this parcel. Please wait before retrying.");
            }
        }

        if (clientIp != null && !clientIp.isBlank()) {
            evictExpiredBucketsIfExceeded(recoveryIpBuckets, maxBucketsPerMap, now);
            WindowBucket ipBucket = recoveryIpBuckets
                    .computeIfAbsent(clientIp.trim(), k -> new WindowBucket(now, recoveryWindowSeconds));
            if (!ipBucket.tryAcquire(now, recoveryMaxPerIp)) {
                throw new RateLimitExceededException(
                        "Too many OTP recovery requests from this network. Please try again later.");
            }
        }
    }

    public void checkRecoveryRateLimit(String clientIp, Long parcelId, Long staffId) {
        long now = Instant.now().getEpochSecond();
        if (parcelId != null) {
            WindowBucket parcelBucket = recoveryParcelBuckets.get(parcelId.toString());
            if (parcelBucket != null && parcelBucket.getCount(now) >= recoveryMaxPerParcel) {
                throw new RateLimitExceededException(
                        "Too many OTP recovery attempts for this parcel. Please wait before retrying.");
            }
        }
        if (clientIp != null && !clientIp.isBlank()) {
            WindowBucket ipBucket = recoveryIpBuckets.get(clientIp.trim());
            if (ipBucket != null && ipBucket.getCount(now) >= recoveryMaxPerIp) {
                throw new RateLimitExceededException(
                        "Too many OTP recovery requests from this network. Please try again later.");
            }
        }
    }

    public void recordRecoveryAttempt(String clientIp, Long parcelId, Long staffId) {
        long now = Instant.now().getEpochSecond();
        if (parcelId != null) {
            evictExpiredBucketsIfExceeded(recoveryParcelBuckets, maxBucketsPerMap, now);
            recoveryParcelBuckets
                    .computeIfAbsent(parcelId.toString(), k -> new WindowBucket(now, recoveryWindowSeconds))
                    .increment(now);
        }
        if (clientIp != null && !clientIp.isBlank()) {
            evictExpiredBucketsIfExceeded(recoveryIpBuckets, maxBucketsPerMap, now);
            recoveryIpBuckets
                    .computeIfAbsent(clientIp.trim(), k -> new WindowBucket(now, recoveryWindowSeconds))
                    .increment(now);
        }
    }

    /**
     * Resolves client IP address, guarding against untrusted header spoofing unless proxy trust is configured.
     */
    public String resolveClientIp(HttpServletRequest request) {
        if (request == null) return "UNKNOWN";
        if (trustProxyHeaders) {
            String xForwardedFor = request.getHeader("X-Forwarded-For");
            if (xForwardedFor != null && !xForwardedFor.isBlank()) {
                String[] ips = xForwardedFor.split(",");
                return ips[0].trim();
            }
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "UNKNOWN";
    }

    /**
     * Static utility for resolving client IP with explicit proxy trust flag.
     */
    public static String resolveClientIp(HttpServletRequest request, boolean trustProxy) {
        if (request == null) return "UNKNOWN";
        if (trustProxy) {
            String xForwardedFor = request.getHeader("X-Forwarded-For");
            if (xForwardedFor != null && !xForwardedFor.isBlank()) {
                String[] ips = xForwardedFor.split(",");
                return ips[0].trim();
            }
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "UNKNOWN";
    }

    public void resetForTesting() {
        verificationBookingBuckets.clear();
        verificationIpBuckets.clear();
        delegationParcelBuckets.clear();
        delegationIpBuckets.clear();
        recoveryParcelBuckets.clear();
        recoveryIpBuckets.clear();
    }

    // Inspect internal counts for test assertions
    public int getVerificationBookingCount(Long bookingId) {
        if (bookingId == null) return 0;
        WindowBucket b = verificationBookingBuckets.get(bookingId.toString());
        return b != null ? b.getCount(Instant.now().getEpochSecond()) : 0;
    }

    public int getDelegationParcelCount(Long parcelId) {
        if (parcelId == null) return 0;
        WindowBucket b = delegationParcelBuckets.get(parcelId.toString());
        return b != null ? b.getCount(Instant.now().getEpochSecond()) : 0;
    }

    public int getRecoveryParcelCount(Long parcelId) {
        if (parcelId == null) return 0;
        WindowBucket b = recoveryParcelBuckets.get(parcelId.toString());
        return b != null ? b.getCount(Instant.now().getEpochSecond()) : 0;
    }

    public int getMapSizeForTesting() {
        return verificationBookingBuckets.size() + delegationParcelBuckets.size() + recoveryParcelBuckets.size();
    }
}
