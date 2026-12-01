package com.hotelhub.controller;

import com.hotelhub.common.ApiResponse;
import com.hotelhub.dto.Requests;
import com.hotelhub.service.RoomService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class RoomController {

    private final RoomService rooms;

    public RoomController(RoomService rooms) {
        this.rooms = rooms;
    }

    @GetMapping("/rooms")
    public ApiResponse<?> list(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut,
            @RequestParam(required = false) Integer guests,
            @RequestParam(required = false) Long roomTypeId,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(rooms.search(checkIn, checkOut, guests, roomTypeId, minPrice, maxPrice, status));
    }

    @GetMapping("/rooms/{id}")
    public ApiResponse<Map<String, Object>> get(
            @PathVariable Long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut) {
        return ApiResponse.ok(rooms.get(id, checkIn, checkOut));
    }

    @PostMapping("/rooms")
    public ApiResponse<Map<String, Object>> create(@RequestBody Requests.RoomWrite request) {
        return ApiResponse.ok("Room saved.", rooms.create(request));
    }

    @PutMapping("/rooms/{id}")
    public ApiResponse<Map<String, Object>> update(@PathVariable Long id, @RequestBody Requests.RoomWrite request) {
        return ApiResponse.ok("Room updated.", rooms.update(id, request));
    }

    @PutMapping("/rooms/{id}/status")
    public ApiResponse<Map<String, Object>> status(@PathVariable Long id, @RequestBody Requests.RoomStatus request) {
        return ApiResponse.ok("Room status updated.", rooms.updateStatus(id, request.status()));
    }

    @PostMapping("/rooms/{id}/images")
    public ApiResponse<Map<String, Object>> image(@PathVariable Long id, @RequestPart("image") MultipartFile image) {
        return ApiResponse.ok("Image saved.", rooms.addImage(id, image));
    }

    @GetMapping("/room-types")
    public ApiResponse<?> types() {
        return ApiResponse.ok(rooms.types());
    }

    @GetMapping("/facilities")
    public ApiResponse<?> facilities() {
        return ApiResponse.ok(rooms.facilities());
    }
}
