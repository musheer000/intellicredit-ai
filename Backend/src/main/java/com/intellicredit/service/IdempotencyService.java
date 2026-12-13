package com.intellicredit.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.intellicredit.dto.LoanDtos.LoanResponse;
import java.time.Duration;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Redis-backed Idempotency Store so high-traffic client retries on POST /api/loans
 * never create duplicate loan applications.
 */
@Service
public class IdempotencyService {

    private static final Logger log = LoggerFactory.getLogger(IdempotencyService.class);
    private static final Duration TTL = Duration.ofHours(24);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public IdempotencyService(ObjectProvider<StringRedisTemplate> redisTemplateProvider, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplateProvider.getIfAvailable();
        this.objectMapper = objectMapper;
    }

    public Optional<LoanResponse> getCachedResponse(String idempotencyKey, String userEmail) {
        if (redisTemplate == null || idempotencyKey == null || idempotencyKey.isBlank()) {
            return Optional.empty();
        }
        try {
            String raw = redisTemplate.opsForValue().get(buildKey(idempotencyKey, userEmail));
            if (raw != null) {
                return Optional.of(objectMapper.readValue(raw, LoanResponse.class));
            }
        } catch (Exception ex) {
            log.debug("Idempotency lookup skipped: {}", ex.getMessage());
        }
        return Optional.empty();
    }

    public void saveResponse(String idempotencyKey, String userEmail, LoanResponse response) {
        if (redisTemplate == null || idempotencyKey == null || idempotencyKey.isBlank()) {
            return;
        }
        try {
            String json = objectMapper.writeValueAsString(response);
            redisTemplate.opsForValue().set(buildKey(idempotencyKey, userEmail), json, TTL);
        } catch (Exception ex) {
            log.debug("Idempotency save skipped: {}", ex.getMessage());
        }
    }

    private String buildKey(String idempotencyKey, String userEmail) {
        return "idempotency:" + userEmail + ":" + idempotencyKey;
    }
}
