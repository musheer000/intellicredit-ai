package com.intellicredit.security;

import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Enforces real-time JWT revocation on logout or password change via Redis jti blacklist.
 */
@Component
public class JwtRevocationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final StringRedisTemplate redisTemplate;

    public JwtRevocationFilter(JwtService jwtService, ObjectProvider<StringRedisTemplate> redisProvider) {
        this.jwtService = jwtService;
        this.redisTemplate = redisProvider.getIfAvailable();
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (redisTemplate != null && header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7);
            try {
                Claims claims = jwtService.parseClaims(token);
                String jti = claims.getId();
                if (jti != null && Boolean.TRUE.equals(redisTemplate.hasKey("auth:revoked:" + jti))) {
                    response.setStatus(HttpStatus.UNAUTHORIZED.value());
                    response.setContentType("application/json");
                    response.getWriter().write("{\"status\":401,\"error\":\"Session revoked. Please sign in again.\"}");
                    return;
                }
            } catch (Exception ignored) {
                // Invalid/expired tokens will be rejected by Spring Security JwtDecoder
            }
        }
        filterChain.doFilter(request, response);
    }
}
