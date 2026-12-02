package com.seniorlabs.studylab.ai;

import com.seniorlabs.studylab.common.ApiException;
import com.seniorlabs.studylab.config.AppProperties;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Rate Limiting por IP (Bucket4j Token Bucket) nos endpoints de IA.
 * Prioriza X-Real-IP (definido pelo proxy reverso Nginx com $remote_addr, mitigando spoofing de X-Forwarded-For)
 * e impoe teto maximo de entradas em memoria para proteger deploy publico em VPS.
 */
@Component
public class AiRateLimiter {

    private static final int MAX_TRACKED_CLIENTS = 5_000;

    private final AppProperties properties;
    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

    public AiRateLimiter(AppProperties properties) {
        this.properties = properties;
    }

    public void checkAndConsume(HttpServletRequest request, HttpServletResponse response) {
        String clientKey = extractClientIp(request);
        if (buckets.size() >= MAX_TRACKED_CLIENTS && !buckets.containsKey(clientKey)) {
            buckets.clear();
        }
        Bucket bucket = buckets.computeIfAbsent(clientKey, k -> createBucket());
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);

        if (probe.isConsumed()) {
            response.setHeader("X-Rate-Limit-Remaining", String.valueOf(probe.getRemainingTokens()));
            return;
        }

        long waitSeconds = Math.max(1, TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill()));
        response.setHeader("X-Rate-Limit-Remaining", "0");
        response.setHeader("Retry-After", String.valueOf(waitSeconds));
        throw ApiException.rateLimited(
                "Limite temporário de gerações com IA atingido. Tente novamente em " + waitSeconds + " segundos."
        );
    }

    private Bucket createBucket() {
        int capacity = Math.max(1, properties.ai().rateLimitCapacity());
        int refillMinutes = Math.max(1, properties.ai().rateLimitRefillMinutes());
        Bandwidth limit = Bandwidth.builder()
                .capacity(capacity)
                .refillGreedy(capacity, Duration.ofMinutes(refillMinutes))
                .build();
        return Bucket.builder().addLimit(limit).build();
    }

    String extractClientIp(HttpServletRequest request) {
        // Prioriza X-Real-IP sobrescrito pelo Nginx ($remote_addr) para evitar spoofing de X-Forwarded-For
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        String remoteAddr = request.getRemoteAddr();
        return (remoteAddr != null && !remoteAddr.isBlank()) ? remoteAddr.trim() : "unknown";
    }
}
