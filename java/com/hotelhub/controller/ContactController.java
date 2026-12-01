package com.hotelhub.controller;

import com.hotelhub.common.ApiResponse;
import com.hotelhub.dto.Requests;
import com.hotelhub.security.IdempotencyStore;
import com.hotelhub.service.ContactService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/contact")
public class ContactController {

    private final ContactService contact;
    private final IdempotencyStore idempotency;

    public ContactController(ContactService contact, IdempotencyStore idempotency) {
        this.contact = contact;
        this.idempotency = idempotency;
    }

    @PostMapping
    @SuppressWarnings("unchecked")
    public ApiResponse<Map<String, Object>> submit(
            @RequestBody Requests.ContactWrite request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return idempotency.get(idempotencyKey)
                .map(saved -> (ApiResponse<Map<String, Object>>) saved)
                .orElseGet(() -> {
                    ApiResponse<Map<String, Object>> response = ApiResponse.ok(
                            "The front desk has your message.",
                            contact.submit(request.name(), request.email(), request.topic(), request.message()));
                    idempotency.put(idempotencyKey, response);
                    return response;
                });
    }

    @GetMapping
    public ApiResponse<?> list() {
        return ApiResponse.ok(contact.list());
    }

    @PutMapping("/{id}/read")
    public ApiResponse<Map<String, Object>> read(@PathVariable Long id) {
        return ApiResponse.ok(contact.markRead(id));
    }
}
