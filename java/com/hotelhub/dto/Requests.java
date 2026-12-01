package com.hotelhub.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public final class Requests {

    private Requests() {
    }

    public record Register(String fullName, String email, String phone, String username, String password, String confirmPassword, String address) {
    }

    public record Login(String username, String password) {
    }

    public record ForgotPassword(String email) {
    }

    public record VerifyReset(String email, String code) {
    }

    public record ResetPassword(String token, String password, String confirmPassword) {
    }

    public record ProfileUpdate(String fullName, String phone, String address) {
    }

    public record ContactWrite(String name, String email, String topic, String message) {
    }

    public record RoomWrite(
            Long roomTypeId,
            String roomNumber,
            String description,
            Integer capacity,
            BigDecimal pricePerNight,
            String status,
            java.util.List<Long> facilityIds) {
    }

    public record RoomStatus(String status) {
    }

    public record BookingWrite(
            Long roomId,
            Long customerId,
            String customerEmail,
            LocalDate checkIn,
            LocalDate checkOut,
            Integer guestCount,
            String specialRequests) {
    }

    public record BookingUpdate(LocalDate checkIn, LocalDate checkOut, Integer guestCount, String specialRequests, String status) {
    }

    public record Cancel(String reason) {
    }

    public record EventWrite(
            Long eventVenueId,
            Long eventPackageId,
            String eventType,
            LocalDateTime eventStart,
            LocalDateTime eventEnd,
            Integer guestCount,
            String requestedServices,
            Long customerId) {
    }

    public record EventUpdate(
            String status,
            LocalDateTime eventStart,
            LocalDateTime eventEnd,
            Integer guestCount,
            String requestedServices,
            String notes,
            BigDecimal estimatedAmount,
            String cancellationReason) {
    }

    public record ServiceWrite(String serviceName, String description, BigDecimal price, Boolean available) {
    }

    public record ServiceRequestWrite(Long serviceId, Long bookingId, Long eventBookingId, Integer quantity, String requestNotes) {
    }

    public record ServiceRequestStatus(String status) {
    }

    public record PaymentWrite(
            Long bookingId,
            Long eventBookingId,
            BigDecimal amount,
            String method,
            String referenceNumber,
            String status,
            String notes) {
    }

    public record InvoiceWrite(Long bookingId, Long eventBookingId, BigDecimal otherCharges, BigDecimal discount) {
    }

    public record StaffUser(String fullName, String email, String phone, String username, String password, String role, String accountStatus) {
    }

    public record PolicyUpdate(String policyValue) {
    }
}
