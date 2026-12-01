package com.hotelhub.controller;

import com.hotelhub.common.ApiResponse;
import com.hotelhub.dto.Requests;
import com.hotelhub.security.AuthCookies;
import com.hotelhub.service.AuthService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService auth;
    private final AuthCookies cookies;

    public AuthController(AuthService auth, AuthCookies cookies) {
        this.auth = auth;
        this.cookies = cookies;
    }

    @PostMapping("/register")
    public ApiResponse<Map<String, Object>> register(@RequestBody Requests.Register request, HttpServletResponse response) {
        Map<String, Object> session = auth.register(request);
        cookies.put(response, String.valueOf(session.get("token")));
        return ApiResponse.ok("Account created.", session);
    }

    @PostMapping("/login")
    public ApiResponse<Map<String, Object>> login(
            @RequestBody Requests.Login request,
            HttpServletRequest http,
            HttpServletResponse response) {
        Map<String, Object> session = auth.login(request, clientIp(http));
        cookies.put(response, String.valueOf(session.get("token")));
        return ApiResponse.ok(session);
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(HttpServletRequest request, HttpServletResponse response) {
        auth.logout(request.getHeader("Authorization"), cookieToken(request));
        cookies.clear(response);
        return ApiResponse.ok("Signed out.", null);
    }

    @PostMapping("/logout-all")
    public ApiResponse<Void> logoutAll(HttpServletResponse response) {
        auth.logoutEverywhere();
        cookies.clear(response);
        return ApiResponse.ok("Signed out on every device.", null);
    }

    @DeleteMapping("/account")
    public ApiResponse<Void> closeAccount(HttpServletResponse response) {
        auth.closeAccount();
        cookies.clear(response);
        return ApiResponse.ok("Your account is closed. Booking history stays with the hotel.", null);
    }

    @GetMapping("/me")
    public ApiResponse<Map<String, Object>> me() {
        return ApiResponse.ok(auth.me());
    }

    @GetMapping("/export")
    public ApiResponse<Map<String, Object>> export() {
        return ApiResponse.ok(auth.exportMine());
    }

    @PostMapping("/forgot-password")
    public ApiResponse<Map<String, Object>> forgot(@RequestBody Requests.ForgotPassword request) {
        return ApiResponse.ok(auth.forgot(request));
    }

    @PostMapping("/verify-reset-code")
    public ApiResponse<Map<String, Object>> verifyReset(@RequestBody Requests.VerifyReset request) {
        return ApiResponse.ok("Code accepted.", auth.verifyReset(request));
    }

    @PostMapping("/reset-password")
    public ApiResponse<Map<String, Object>> reset(@RequestBody Requests.ResetPassword request, HttpServletResponse response) {
        Map<String, Object> session = auth.reset(request);
        cookies.put(response, String.valueOf(session.get("token")));
        return ApiResponse.ok("Password updated. You are signed in.", session);
    }

    @PutMapping("/profile")
    public ApiResponse<Map<String, Object>> profile(@RequestBody Requests.ProfileUpdate request) {
        return ApiResponse.ok("Profile updated.", auth.updateProfile(request));
    }

    @PostMapping("/profile/photo")
    public ApiResponse<Map<String, Object>> photo(@RequestPart("image") MultipartFile image) {
        return ApiResponse.ok("Photo updated.", auth.updatePhoto(image));
    }

    private static String cookieToken(HttpServletRequest request) {
        Cookie[] values = request.getCookies();
        if (values == null) {
            return null;
        }
        for (Cookie cookie : values) {
            if (AuthCookies.NAME.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
