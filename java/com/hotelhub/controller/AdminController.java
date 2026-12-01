package com.hotelhub.controller;

import com.hotelhub.common.ApiResponse;
import com.hotelhub.dto.Requests;
import com.hotelhub.model.Notification;
import com.hotelhub.security.CurrentUser;
import com.hotelhub.service.AdminService;
import com.hotelhub.service.NotificationService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class AdminController {

    private final AdminService admin;
    private final NotificationService notifications;
    private final CurrentUser current;

    public AdminController(AdminService admin, NotificationService notifications, CurrentUser current) {
        this.admin = admin;
        this.notifications = notifications;
        this.current = current;
    }

    @GetMapping("/admin/customers")
    public ApiResponse<?> customers(@RequestParam(required = false) String q) {
        return ApiResponse.ok(admin.customers(q));
    }

    @PutMapping("/admin/customers/{id}/status")
    public ApiResponse<?> customerStatus(@PathVariable Long id, @RequestBody Requests.StaffUser request) {
        return ApiResponse.ok("Guest account updated.", admin.setCustomerStatus(id, request.accountStatus()));
    }

    @GetMapping("/admin/users")
    public ApiResponse<?> users() {
        return ApiResponse.ok(admin.users());
    }

    @PostMapping("/admin/users")
    public ApiResponse<?> createUser(@RequestBody Requests.StaffUser request) {
        return ApiResponse.ok("Staff user created.", admin.createUser(request));
    }

    @PutMapping("/admin/users/{id}")
    public ApiResponse<?> updateUser(@PathVariable Long id, @RequestBody Requests.StaffUser request) {
        return ApiResponse.ok("Staff user updated.", admin.updateUser(id, request));
    }

    @GetMapping("/admin/policies")
    public ApiResponse<?> policies() {
        return ApiResponse.ok(admin.policies());
    }

    @PutMapping("/admin/policies/{key}")
    public ApiResponse<?> policy(@PathVariable String key, @RequestBody Requests.PolicyUpdate request) {
        return ApiResponse.ok("Policy updated.", admin.updatePolicy(key, request.policyValue()));
    }

    @GetMapping("/admin/reports")
    public ApiResponse<?> reports(
            @RequestParam(defaultValue = "dashboard") String type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.ok(admin.report(type, from, to));
    }

    @GetMapping("/desk/queue")
    public ApiResponse<?> deskQueue() {
        return ApiResponse.ok(admin.deskQueue());
    }

    @GetMapping("/notifications")
    public ApiResponse<?> notifications() {
        return ApiResponse.ok(notifications.mine(current.account().getUserId()).stream().map(this::note).toList());
    }

    @PutMapping("/notifications/{id}/read")
    public ApiResponse<?> read(@PathVariable Long id) {
        return ApiResponse.ok("Notification marked read.", note(notifications.markRead(id, current.account().getUserId())));
    }

    private Map<String, Object> note(Notification note) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("notificationId", note.getNotificationId());
        view.put("title", note.getTitle());
        view.put("message", note.getMessage());
        view.put("type", note.getNotificationType());
        view.put("read", note.isRead());
        view.put("createdAt", note.getCreatedAt());
        return view;
    }
}
