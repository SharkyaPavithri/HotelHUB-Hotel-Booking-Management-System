package com.hotelhub.controller;

import com.hotelhub.common.ApiResponse;
import com.hotelhub.dto.Requests;
import com.hotelhub.security.IdempotencyStore;
import com.hotelhub.service.BookingService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.Map;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final BookingService bookings;
    private final IdempotencyStore idempotency;

    public BookingController(BookingService bookings, IdempotencyStore idempotency) {
        this.bookings = bookings;
        this.idempotency = idempotency;
    }

    @GetMapping("/quote")
    public ApiResponse<Map<String, Object>> quote(
            @RequestParam Long roomId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut,
            @RequestParam Integer guests) {
        return ApiResponse.ok(bookings.quote(roomId, checkIn, checkOut, guests));
    }

    @PostMapping
    @SuppressWarnings("unchecked")
    public ApiResponse<Map<String, Object>> create(
            @RequestBody Requests.BookingWrite request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return idempotency.get(idempotencyKey)
                .map(saved -> (ApiResponse<Map<String, Object>>) saved)
                .orElseGet(() -> {
                    ApiResponse<Map<String, Object>> response = ApiResponse.ok("Booking submitted.", bookings.create(request));
                    idempotency.put(idempotencyKey, response);
                    return response;
                });
    }

    @GetMapping("/my")
    public ApiResponse<?> mine() {
        return ApiResponse.ok(bookings.mine());
    }

    @GetMapping
    public ApiResponse<?> all() {
        return ApiResponse.ok(bookings.all());
    }

    @GetMapping("/{id}")
    public ApiResponse<Map<String, Object>> get(@PathVariable Long id) {
        return ApiResponse.ok(bookings.get(id));
    }

    @PutMapping("/{id}")
    public ApiResponse<Map<String, Object>> update(@PathVariable Long id, @RequestBody Requests.BookingUpdate request) {
        return ApiResponse.ok("Booking updated.", bookings.update(id, request));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Map<String, Object>> cancel(@PathVariable Long id, @RequestBody(required = false) Requests.Cancel request) {
        String reason = request == null ? null : request.reason();
        return ApiResponse.ok("Cancellation recorded.", bookings.cancel(id, reason));
    }

    @PutMapping("/{id}/check-in")
    public ApiResponse<Map<String, Object>> checkIn(@PathVariable Long id) {
        return ApiResponse.ok("Guest checked in.", bookings.checkIn(id));
    }

    @PutMapping("/{id}/check-out")
    public ApiResponse<Map<String, Object>> checkOut(@PathVariable Long id) {
        return ApiResponse.ok("Guest checked out.", bookings.checkOut(id));
    }
}
