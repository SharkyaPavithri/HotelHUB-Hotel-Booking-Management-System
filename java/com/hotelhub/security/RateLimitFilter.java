package com.hotelhub.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hotelhub.common.ApiResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
@Order(20)
public class RateLimitFilter extends OncePerRequestFilter {

    private static final int WINDOW_SECONDS = 60;
    private static final int AUTH_LIMIT = 12;
    private static final int CONTACT_LIMIT = 8;

    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();
    private final ObjectMapper json;

    public RateLimitFilter(ObjectMapper json) {
        this.json = json;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!"POST".equalsIgnoreCase(request.getMethod())) {
            chain.doFilter(request, response);
            return;
        }
        String path = request.getServletPath();
        int limit = 0;
        if (path.endsWith("/api/auth/login") || path.endsWith("/api/auth/register")
                || path.endsWith("/api/auth/forgot-password") || path.endsWith("/api/auth/verify-reset-code")
                || path.endsWith("/api/auth/reset-password")) {
            limit = AUTH_LIMIT;
        } else if (path.endsWith("/api/contact")) {
            limit = CONTACT_LIMIT;
        }
        if (limit > 0 && overLimit(client(request) + ":" + path, limit)) {
            response.setStatus(429);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            json.writeValue(response.getOutputStream(), ApiResponse.fail("Too many attempts. Wait a minute and try again."));
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean overLimit(String key, int limit) {
        long now = Instant.now().getEpochSecond();
        Deque<Long> times = hits.computeIfAbsent(key, ignored -> new ArrayDeque<>());
        synchronized (times) {
            while (!times.isEmpty() && times.peekFirst() < now - WINDOW_SECONDS) {
                times.removeFirst();
            }
            if (times.size() >= limit) {
                return true;
            }
            times.addLast(now);
        }
        return false;
    }

    private static String client(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr() == null ? "unknown" : request.getRemoteAddr();
    }
}
