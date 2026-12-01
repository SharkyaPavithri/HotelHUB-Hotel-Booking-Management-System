package com.hotelhub.service;

import com.hotelhub.common.Roles;
import com.hotelhub.dto.Requests;
import com.hotelhub.exception.BookingConflictException;
import com.hotelhub.exception.ForbiddenException;
import com.hotelhub.exception.PaymentException;
import com.hotelhub.exception.ResourceNotFoundException;
import com.hotelhub.exception.ValidationException;
import com.hotelhub.model.Booking;
import com.hotelhub.model.Customer;
import com.hotelhub.model.Payment;
import com.hotelhub.model.Room;
import com.hotelhub.model.UserAccount;
import com.hotelhub.repository.BookingRepository;
import com.hotelhub.repository.CustomerRepository;
import com.hotelhub.repository.PaymentRepository;
import com.hotelhub.security.CurrentUser;
import com.hotelhub.util.SriLankaRules;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class BookingService {

    private static final Set<String> OPEN = Set.of("Pending", "Confirmed");
    private static final Set<String> STAFF_STATUS = Set.of("Confirmed", "Checked-in", "Checked-out", "Cancelled", "No-show");

    private final BookingRepository bookings;
    private final CustomerRepository customers;
    private final PaymentRepository payments;
    private final RoomService rooms;
    private final PolicyService policies;
    private final CurrentUser current;
    private final NotificationService notifications;
    private final AuditService audit;

    public BookingService(
            BookingRepository bookings,
            CustomerRepository customers,
            PaymentRepository payments,
            RoomService rooms,
            PolicyService policies,
            CurrentUser current,
            NotificationService notifications,
            AuditService audit) {
        this.bookings = bookings;
        this.customers = customers;
        this.payments = payments;
        this.rooms = rooms;
        this.policies = policies;
        this.current = current;
        this.notifications = notifications;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> quote(Long roomId, LocalDate checkIn, LocalDate checkOut, Integer guests) {
        String stay = SriLankaRules.stayError(checkIn, checkOut, policies.advanceDays());
        if (!stay.isEmpty()) {
            throw new ValidationException(stay, Map.of("checkIn", stay));
        }
        Room room = rooms.require(roomId);
        if (guests == null || guests < 1) {
            throw new ValidationException("Enter the number of guests.", Map.of("guestCount", "Enter the number of guests."));
        }
        rooms.ensureBookable(room, checkIn, checkOut, guests, null);
        return Map.of(
                "roomId", room.getRoomId(),
                "roomNumber", room.getRoomNumber(),
                "nights", SriLankaRules.nights(checkIn, checkOut),
                "pricePerNight", room.getPricePerNight(),
                "total", SriLankaRules.roomTotal(room.getPricePerNight(), checkIn, checkOut),
                "currency", "LKR");
    }

    @Transactional
    public Map<String, Object> create(Requests.BookingWrite request) {
        Customer customer = resolveCustomer(request.customerId(), request.customerEmail());
        String stay = SriLankaRules.stayError(request.checkIn(), request.checkOut(), policies.advanceDays());
        if (!stay.isEmpty()) {
            throw new ValidationException(stay, Map.of("checkIn", stay));
        }
        if (request.guestCount() == null || request.guestCount() < 1) {
            throw new ValidationException("Enter the number of guests.", Map.of("guestCount", "Enter the number of guests."));
        }
        if (request.roomId() == null) {
            throw new ValidationException("Choose a room.", Map.of("roomId", "Choose a room."));
        }
        Room room = rooms.require(request.roomId());
        rooms.ensureBookable(room, request.checkIn(), request.checkOut(), request.guestCount(), null);
        if (bookings.existsByCustomerCustomerIdAndRoomRoomIdAndCheckInDateAndCheckOutDateAndStatus(
                customer.getCustomerId(), room.getRoomId(), request.checkIn(), request.checkOut(), "Pending")) {
            throw new BookingConflictException("You already have a pending request for this room and these dates.");
        }

        Booking booking = new Booking();
        booking.setCustomer(customer);
        booking.setRoom(room);
        booking.setCheckInDate(request.checkIn());
        booking.setCheckOutDate(request.checkOut());
        booking.setGuestCount(request.guestCount());
        booking.setSpecialRequests(blank(request.specialRequests()));
        booking.setTotalAmount(SriLankaRules.roomTotal(room.getPricePerNight(), request.checkIn(), request.checkOut()));
        booking.setStatus("Pending");
        if (current.hasAny(Roles.RECEPTION, Roles.MANAGER, Roles.ADMINISTRATOR)) {
            booking.setCreatedBy(current.account());
        }
        bookings.save(booking);
        String message = "Room " + room.getRoomNumber() + " is requested for " + request.checkIn() + " to " + request.checkOut() + ".";
        notifications.notify(customer.getUser(), "BookingSubmitted", "Booking request received", message);
        notifications.notifyDesk("BookingSubmitted", "New booking request", customer.getUser().getFullName() + ": " + message);
        audit.record(current.account(), "CREATE", "Booking", booking.getBookingId(), booking.getStatus());
        return toView(booking);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> mine() {
        Customer customer = current.customer();
        return bookings.findMine(customer.getCustomerId()).stream().map(this::toView).toList();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> all() {
        current.requireAny(Roles.RECEPTION, Roles.MANAGER, Roles.ADMINISTRATOR, Roles.FINANCE);
        return bookings.findAllDetailed().stream().map(this::toView).toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> get(Long id) {
        return toView(readable(id));
    }

    @Transactional
    public Map<String, Object> update(Long id, Requests.BookingUpdate request) {
        Booking booking = manageable(id);
        if (!OPEN.contains(booking.getStatus())) {
            throw new BookingConflictException("This booking can no longer be changed.");
        }
        LocalDate checkIn = request.checkIn() == null ? booking.getCheckInDate() : request.checkIn();
        LocalDate checkOut = request.checkOut() == null ? booking.getCheckOutDate() : request.checkOut();
        int guests = request.guestCount() == null ? booking.getGuestCount() : request.guestCount();
        String stay = SriLankaRules.stayError(checkIn, checkOut, policies.advanceDays());
        if (!stay.isEmpty()) {
            throw new ValidationException(stay, Map.of("checkIn", stay));
        }
        rooms.ensureBookable(booking.getRoom(), checkIn, checkOut, guests, booking.getBookingId());
        booking.setCheckInDate(checkIn);
        booking.setCheckOutDate(checkOut);
        booking.setGuestCount(guests);
        if (request.specialRequests() != null) {
            booking.setSpecialRequests(blank(request.specialRequests()));
        }
        booking.setTotalAmount(SriLankaRules.roomTotal(booking.getRoom().getPricePerNight(), checkIn, checkOut));
        if (request.status() != null && !request.status().isBlank()) {
            applyStatus(booking, request.status(), null);
        }
        bookings.save(booking);
        notifications.notify(booking.getCustomer().getUser(), "StatusChange", "Booking updated",
                "Room " + booking.getRoom().getRoomNumber() + " is now " + booking.getStatus() + ".");
        audit.record(current.account(), "UPDATE", "Booking", booking.getBookingId(), booking.getStatus());
        return toView(booking);
    }

    @Transactional
    public Map<String, Object> cancel(Long id, String reason) {
        Booking booking = manageable(id);
        if (reason == null || reason.trim().length() < 10) {
            throw new ValidationException("Tell us why in at least 10 characters.",
                    Map.of("reason", "Tell us why in at least 10 characters."));
        }
        if ("Checked-out".equals(booking.getStatus()) || "Cancelled".equals(booking.getStatus()) || "No-show".equals(booking.getStatus())) {
            throw new BookingConflictException("This booking can no longer be cancelled.");
        }
        if ("Checked-in".equals(booking.getStatus()) && !current.hasAny(Roles.RECEPTION, Roles.MANAGER, Roles.ADMINISTRATOR)) {
            throw new ForbiddenException("A stay that has started can only be closed by the desk.");
        }
        BigDecimal refund = refundAmount(booking);
        booking.setStatus("Cancelled");
        booking.setCancellationReason(reason.trim());
        booking.setCancelledAt(SriLankaRules.now());
        bookings.save(booking);
        if (refund.signum() > 0) {
            Payment payment = new Payment();
            payment.setBooking(booking);
            payment.setAmount(refund);
            payment.setMethod("Cash");
            payment.setStatus("Refunded");
            payment.setReferenceNumber("CANCEL-" + booking.getBookingId());
            payment.setNotes("Cancellation refund at " + policies.refundPercent() + "%");
            payment.setRecordedBy(current.account());
            payments.save(payment);
        }
        notifications.notify(booking.getCustomer().getUser(), "BookingCancelled", "Booking cancelled",
                "Room " + booking.getRoom().getRoomNumber() + " was cancelled. Refund LKR " + refund + ".");
        notifications.notifyDesk("BookingCancelled", "Booking cancelled",
                booking.getCustomer().getUser().getFullName() + " cancelled room " + booking.getRoom().getRoomNumber() + ".");
        audit.record(current.account(), "CANCEL", "Booking", booking.getBookingId(), reason.trim());
        Map<String, Object> view = toView(booking);
        view.put("refund", refund);
        return view;
    }

    @Transactional
    public Map<String, Object> checkIn(Long id) {
        current.requireAny(Roles.RECEPTION, Roles.MANAGER, Roles.ADMINISTRATOR);
        Booking booking = bookings.findById(id).orElseThrow(() -> new ResourceNotFoundException("That booking was not found."));
        if (!"Confirmed".equals(booking.getStatus())) {
            throw new BookingConflictException("Only a confirmed booking can be checked in.");
        }
        if (booking.getCheckInDate().isAfter(SriLankaRules.today())) {
            throw new BookingConflictException("Check-in is not open before the arrival date.");
        }
        booking.setStatus("Checked-in");
        bookings.save(booking);
        notifications.notify(booking.getCustomer().getUser(), "StatusChange", "Checked in",
                "You are checked in to room " + booking.getRoom().getRoomNumber() + ".");
        audit.record(current.account(), "CHECK_IN", "Booking", booking.getBookingId(), null);
        return toView(booking);
    }

    @Transactional
    public Map<String, Object> checkOut(Long id) {
        current.requireAny(Roles.RECEPTION, Roles.MANAGER, Roles.ADMINISTRATOR);
        Booking booking = bookings.findById(id).orElseThrow(() -> new ResourceNotFoundException("That booking was not found."));
        if (!"Checked-in".equals(booking.getStatus())) {
            throw new BookingConflictException("Only a checked-in stay can be checked out.");
        }
        booking.setStatus("Checked-out");
        bookings.save(booking);
        notifications.notify(booking.getCustomer().getUser(), "StatusChange", "Checked out",
                "Room " + booking.getRoom().getRoomNumber() + " is checked out.");
        audit.record(current.account(), "CHECK_OUT", "Booking", booking.getBookingId(), null);
        return toView(booking);
    }

    private void applyStatus(Booking booking, String status, String reason) {
        if (!current.hasAny(Roles.RECEPTION, Roles.MANAGER, Roles.ADMINISTRATOR)) {
            throw new ForbiddenException("Only the desk can change a booking status.");
        }
        if (!STAFF_STATUS.contains(status)) {
            throw new ValidationException("That status is not used for room bookings.", Map.of("status", "That status is not used for room bookings."));
        }
        if ("Confirmed".equals(status)) {
            if (policies.requirePaymentToConfirm() && outstanding(booking).signum() > 0) {
                throw new PaymentException("This booking stays pending until a payment is recorded.");
            }
            rooms.ensureBookable(booking.getRoom(), booking.getCheckInDate(), booking.getCheckOutDate(), booking.getGuestCount(), booking.getBookingId());
        }
        if ("No-show".equals(status) && booking.getCheckInDate().isAfter(SriLankaRules.today())) {
            throw new BookingConflictException("A no-show can be recorded on or after the arrival date.");
        }
        booking.setStatus(status);
        if ("Cancelled".equals(status)) {
            booking.setCancellationReason(reason);
            booking.setCancelledAt(SriLankaRules.now());
        }
    }

    private BigDecimal refundAmount(Booking booking) {
        if (!"Confirmed".equals(booking.getStatus()) && !"Pending".equals(booking.getStatus())) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal paid = payments.bookingPaid(booking.getBookingId());
        if (paid == null || paid.signum() <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        long hours = Duration.between(SriLankaRules.now(), booking.getCheckInDate().atStartOfDay()).toHours();
        if (hours < policies.cancellationHours()) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return paid.multiply(BigDecimal.valueOf(policies.refundPercent()))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }

    public BigDecimal outstanding(Booking booking) {
        BigDecimal paid = payments.bookingPaid(booking.getBookingId());
        if (paid == null) {
            paid = BigDecimal.ZERO;
        }
        return booking.getTotalAmount().subtract(paid).setScale(2, RoundingMode.HALF_UP);
    }

    private Customer resolveCustomer(Long customerId, String email) {
        if (current.hasAny(Roles.RECEPTION, Roles.MANAGER, Roles.ADMINISTRATOR)) {
            if (customerId != null) {
                return customers.findById(customerId).orElseThrow(() -> new ResourceNotFoundException("That guest was not found."));
            }
            if (email != null && !email.isBlank()) {
                return customers.findByUserEmailIgnoreCase(email.trim())
                        .orElseThrow(() -> new ResourceNotFoundException("That guest was not found."));
            }
            throw new ValidationException("Choose the guest for this booking.", Map.of("customerId", "Choose the guest for this booking."));
        }
        return current.customer();
    }

    private Booking readable(Long id) {
        Booking booking = bookings.findById(id).orElseThrow(() -> new ResourceNotFoundException("That booking was not found."));
        if (current.hasAny(Roles.RECEPTION, Roles.FINANCE, Roles.MANAGER, Roles.ADMINISTRATOR)) {
            return booking;
        }
        if (!booking.getCustomer().getUser().getUserId().equals(current.account().getUserId())) {
            throw new ForbiddenException("You can only open your own bookings.");
        }
        return booking;
    }

    private Booking manageable(Long id) {
        Booking booking = readable(id);
        if (!current.hasAny(Roles.RECEPTION, Roles.MANAGER, Roles.ADMINISTRATOR)
                && !booking.getCustomer().getUser().getUserId().equals(current.account().getUserId())) {
            throw new ForbiddenException("You can only change your own bookings.");
        }
        return booking;
    }

    private Map<String, Object> toView(Booking booking) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("bookingId", booking.getBookingId());
        view.put("customerId", booking.getCustomer().getCustomerId());
        view.put("customerName", booking.getCustomer().getUser().getFullName());
        view.put("roomId", booking.getRoom().getRoomId());
        view.put("roomNumber", booking.getRoom().getRoomNumber());
        view.put("roomType", booking.getRoom().getRoomType().getTypeName());
        view.put("checkIn", booking.getCheckInDate());
        view.put("checkOut", booking.getCheckOutDate());
        view.put("nights", SriLankaRules.nights(booking.getCheckInDate(), booking.getCheckOutDate()));
        view.put("guestCount", booking.getGuestCount());
        view.put("totalAmount", booking.getTotalAmount());
        view.put("amountPaid", payments.bookingPaid(booking.getBookingId()));
        view.put("outstanding", outstanding(booking));
        view.put("currency", "LKR");
        view.put("status", booking.getStatus());
        view.put("specialRequests", booking.getSpecialRequests());
        view.put("cancellationReason", booking.getCancellationReason());
        view.put("bookingDate", booking.getBookingDate());
        return view;
    }

    private static String blank(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
