package com.hotelhub.security;

import com.hotelhub.common.ApiResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtService jwt;
    private final HotelUserDetailsService users;
    private final TokenRevocationService revoked;
    private final ObjectMapper json;

    public JwtAuthFilter(JwtService jwt, HotelUserDetailsService users, TokenRevocationService revoked, ObjectMapper json) {
        this.jwt = jwt;
        this.users = users;
        this.revoked = revoked;
        this.json = json;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String token = bearerOrCookie(request);
        if (token == null) {
            chain.doFilter(request, response);
            return;
        }
        boolean api = request.getServletPath().startsWith("/api/");
        try {
            Claims claims = jwt.parse(token);
            Long userId = Long.valueOf(claims.getSubject());
            java.time.Instant issued = claims.getIssuedAt() == null ? null : claims.getIssuedAt().toInstant();
            if (!"access".equals(claims.get("purpose")) || revoked.isRevoked(claims.getId())
                    || revoked.isUserRevoked(userId, issued)) {
                if (api) {
                    reject(response, "That sign-in is no longer valid.");
                    return;
                }
                chain.doFilter(request, response);
                return;
            }
            HotelUserDetails details = users.loadById(userId);
            if (!details.isEnabled() || !details.isAccountNonLocked()) {
                if (api) {
                    reject(response, "This account cannot sign in.");
                    return;
                }
                chain.doFilter(request, response);
                return;
            }
            UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                    details, null, details.getAuthorities());
            SecurityContextHolder.getContext().setAuthentication(auth);
            chain.doFilter(request, response);
        } catch (RuntimeException ex) {
            if (api) {
                reject(response, "That sign-in is no longer valid.");
                return;
            }
            chain.doFilter(request, response);
        }
    }

    private static String bearerOrCookie(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ") && header.length() > 7) {
            return header.substring(7);
        }
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (AuthCookies.NAME.equals(cookie.getName()) && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private void reject(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        json.writeValue(response.getOutputStream(), ApiResponse.fail(message));
    }
}
