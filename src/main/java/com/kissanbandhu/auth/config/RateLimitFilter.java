package com.kissanbandhu.auth.config;

import io.github.bucket4j.Bucket;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory, per-IP rate limiting. Deliberately placed BEFORE JwtAuthFilter
 * so unauthenticated/garbage requests get rejected before we spend any
 * effort on JWT parsing or hitting Google's token verification.
 *
 * Bucket state is per-instance (not shared via Redis) — fine for Render's
 * free-tier single instance. If this service ever scales to multiple
 * replicas, swap the bucket store for Redis (same pattern as
 * kb-weather-service's Upstash usage) so limits are enforced globally
 * instead of per-instance.
 *  */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    // Keyed by "ip|bucketType" so each client gets independent buckets
    // per endpoint category rather than one shared bucket across all of them.
    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        String path = request.getRequestURI();
        BucketType type = classify(path);

        if (type == BucketType.UNRESTRICTED) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientIp = resolveClientIp(request);
        String key = clientIp + "|" + type;
        Bucket bucket = buckets.computeIfAbsent(key, k -> newBucket(type));

        if (bucket.tryConsume(1)) {
            filterChain.doFilter(request, response);
        } else {
            response.setStatus(429); // 429 Too Many Requests
            response.setHeader("Retry-After", "60");
            response.setContentType("application/json");
            response.getWriter().write(
                    "{\"error\":\"Too many requests, please try again later.\"}"
            );
        }
    }

    private BucketType classify(String path) {
        if (path.equals("/auth/refresh")) return BucketType.REFRESH;
        if (path.equals("/auth/google")) return BucketType.GOOGLE_SIGNIN;
        if (path.equals("/auth/logout")) return BucketType.LOGOUT;
        if (path.equals("/auth/me")) return BucketType.PROFILE;
        return BucketType.UNRESTRICTED;
    }

    private Bucket newBucket(BucketType type) {
        return switch (type) {
            // Refresh is the highest-value target: a leaked refresh token
            // is reused repeatedly, so keep this the tightest.
            case REFRESH -> Bucket.builder()
                    .addLimit(limit -> limit.capacity(8).refillGreedy(8, Duration.ofMinutes(1)))
                    .build();
            // Hits Google's verification endpoint — keep it modest.
            case GOOGLE_SIGNIN -> Bucket.builder()
                    .addLimit(limit -> limit.capacity(15).refillGreedy(15, Duration.ofMinutes(1)))
                    .build();
            case LOGOUT -> Bucket.builder()
                    .addLimit(limit -> limit.capacity(20).refillGreedy(20, Duration.ofMinutes(1)))
                    .build();
            case PROFILE -> Bucket.builder()
                    .addLimit(limit -> limit.capacity(30).refillGreedy(30, Duration.ofMinutes(1)))
                    .build();
            case UNRESTRICTED -> Bucket.builder()
                    .addLimit(limit -> limit.capacity(1000).refillGreedy(1000, Duration.ofMinutes(1)))
                    .build();
        };
    }

    /**
     * Render sits behind a proxy, so the real client IP is in
     * X-Forwarded-For (first entry), not request.getRemoteAddr().
     */
    private String resolveClientIp(HttpServletRequest request) {
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return forwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private enum BucketType {
        REFRESH, GOOGLE_SIGNIN, LOGOUT, PROFILE, UNRESTRICTED
    }
}