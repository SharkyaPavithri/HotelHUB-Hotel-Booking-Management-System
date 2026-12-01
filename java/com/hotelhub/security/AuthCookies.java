package com.hotelhub.security;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
public class AuthCookies {

    public static final String NAME = "hotelhub.access";

    private final String path;
    private final long accessMinutes;

    public AuthCookies(
            @Value("${server.servlet.context-path:}") String contextPath,
            @Value("${hotelhub.jwt.access-minutes:480}") long accessMinutes) {
        this.path = contextPath == null || contextPath.isBlank() ? "/" : contextPath;
        this.accessMinutes = accessMinutes;
    }

    public void put(HttpServletResponse response, String token) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(token, Duration.ofMinutes(accessMinutes)).toString());
    }

    public void clear(HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO).toString());
    }

    private ResponseCookie cookie(String token, Duration maxAge) {
        return ResponseCookie.from(NAME, token == null ? "" : token)
                .httpOnly(true)
                .secure(false)
                .sameSite("Lax")
                .path(path)
                .maxAge(maxAge)
                .build();
    }
}
