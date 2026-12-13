package com.intellicredit.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Adds distributed correlation IDs (X-Request-Id + MDC traceId) and
 * native API version headers (X-API-Version: 1.0) for observability.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ObservabilityAndVersionFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        String reqId = request.getHeader("X-Request-Id");
        if (reqId == null || reqId.isBlank()) {
            reqId = UUID.randomUUID().toString().substring(0, 12);
        }
        MDC.put("traceId", reqId);
        response.setHeader("X-Request-Id", reqId);
        response.setHeader("X-API-Version", "1.0");
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove("traceId");
        }
    }
}
