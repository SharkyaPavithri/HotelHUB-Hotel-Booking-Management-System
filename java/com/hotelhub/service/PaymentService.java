package com.hotelhub.service;

import com.hotelhub.common.Roles;
import com.hotelhub.dto.Requests;
import com.hotelhub.exception.PaymentException;
import com.hotelhub.exception.ResourceNotFoundException;
import com.hotelhub.exception.ValidationException;
import com.hotelhub.model.Booking;
import com.hotelhub.model.EventBooking;
import com.hotelhub.model.Invoice;
import com.hotelhub.model.Payment;
import com.hotelhub.repository.BookingRepository;
import com.hotelhub.repository.EventBookingRepository;
import com.hotelhub.repository.InvoiceRepository;
import com.hotelhub.repository.PaymentRepository;
import com.hotelhub.security.CurrentUser;
import com.hotelhub.util.SriLankaRules;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class PaymentService {

    private static final Set<String> METHODS = Set.of("Cash", "Card", "Bank Transfer", "Online");
    private static final Set<String> STATUSES = Set.of("Pending", "Completed", "Failed", "Refunded");

    private final PaymentRepository payments;
    private final BookingRepository bookings;
    private final EventBookingRepository events;
    private final InvoiceRepository invoices;
    private final BookingService bookingService;
    private final PolicyService policies;
    private final CurrentUser current;
    private final NotificationService notifications;
    private final AuditService audit;

    public PaymentService(
            PaymentRepository payments,
            BookingRepository bookings,
            EventBookingRepository events,
            InvoiceRepository invoices,
            BookingService bookingService,
            PolicyService policies,
            CurrentUser current,
            NotificationService notifications,
            AuditService audit) {
        this.payments = payments;
        this.bookings = bookings;
        this.events = events;
        this.invoices = invoices;
        this.bookingService = bookingService;
        this.policies = policies;
        this.current = current;
        this.notifications = notifications;
        this.audit = audit;
    }

    @Transactional
    public Map<String, Object> record(Requests.PaymentWrite request) {
        current.requireAny(Roles.FINANCE, Roles.MANAGER, Roles.ADMINISTRATOR);
        boolean hasBooking = request.bookingId() != null;
        boolean hasEvent = request.eventBookingId() != null;
        if (hasBooking == hasEvent) {
            throw new PaymentException("A payment belongs to one room booking or one event booking.");
        }
        String money = SriLankaRules.moneyError(request.amount(), false);
        if (!money.isEmpty()) {
            throw new ValidationException(money, Map.of("amount", money));
        }
        String method = request.method();
        if (method == null || !METHODS.contains(method)) {
            throw new ValidationException("Choose Cash, Card, Bank Transfer, or Online.", Map.of("method", "Choose Cash, Card, Bank Transfer, or Online."));
        }
        String status = request.status() == null || request.status().isBlank() ? "Completed" : request.status();
        if (!STATUSES.contains(status)) {
            throw new ValidationException("That payment status is not used.", Map.of("status", "That payment status is not used."));
        }
        if (!"Cash".equals(method)) {
            if (request.referenceNumber() == null || request.referenceNumber().isBlank()) {
                throw new ValidationException("Enter the payment reference.", Map.of("referenceNumber", "Enter the payment reference."));
            }
            if (SriLankaRules.looksLikeCardNumber(request.referenceNumber())) {
                throw new ValidationException("Do not enter the full card number. Use a payment reference.",
                        Map.of("referenceNumber", "Do not enter the full card number. Use a payment reference."));
            }
        }
        Payment payment = new Payment();
        payment.setAmount(request.amount().setScale(2, RoundingMode.HALF_UP));
        payment.setMethod(method);
        payment.setStatus(status);
        payment.setReferenceNumber(blank(request.referenceNumber()));
        payment.setNotes(blank(request.notes()));
        payment.setRecordedBy(current.account());
        if (hasBooking) {
            Booking booking = bookings.findById(request.bookingId())
                    .orElseThrow(() -> new ResourceNotFoundException("That booking was not found."));
            checkAmount(status, request.amount(), bookingService.outstanding(booking), payments.bookingPaid(booking.getBookingId()));
            payment.setBooking(booking);
            payments.save(payment);
            markInvoice(invoices.findByBookingBookingId(booking.getBookingId()).orElse(null), bookingService.outstanding(booking));
            notifications.notify(booking.getCustomer().getUser(), "Payment", "Payment recorded",
                    "LKR " + payment.getAmount() + " was recorded for room " + booking.getRoom().getRoomNumber() + ".");
            notifications.notifyDesk("Payment", "Payment recorded",
                    "LKR " + payment.getAmount() + " for room " + booking.getRoom().getRoomNumber() + ".");
        } else {
            EventBooking event = events.findById(request.eventBookingId())
                    .orElseThrow(() -> new ResourceNotFoundException("That event booking was not found."));
            BigDecimal paid = payments.eventPaid(event.getEventBookingId());
            BigDecimal outstanding = event.getEstimatedAmount().subtract(paid == null ? BigDecimal.ZERO : paid);
            checkAmount(status, request.amount(), outstanding, paid);
            payment.setEventBooking(event);
            payments.save(payment);
            BigDecimal still = event.getEstimatedAmount().subtract(payments.eventPaid(event.getEventBookingId()));
            markInvoice(invoices.findByEventBookingEventBookingId(event.getEventBookingId()).orElse(null), still);
            notifications.notify(event.getCustomer().getUser(), "Payment", "Payment recorded",
                    "LKR " + payment.getAmount() + " was recorded for " + event.getVenue().getVenueName() + ".");
            notifications.notifyDesk("Payment", "Payment recorded",
                    "LKR " + payment.getAmount() + " for " + event.getVenue().getVenueName() + ".");
        }
        audit.record(current.account(), "PAYMENT", "Payment", payment.getPaymentId(), payment.getStatus());
        return view(payment);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> list() {
        if (current.hasAny(Roles.FINANCE, Roles.MANAGER, Roles.ADMINISTRATOR)) {
            return payments.findAllByOrderByPaymentDateDesc().stream().map(this::view).toList();
        }
        Long id = current.customer().getCustomerId();
        return payments.findByBookingCustomerCustomerIdOrEventBookingCustomerCustomerIdOrderByPaymentDateDesc(id, id)
                .stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> balances() {
        current.requireAny(Roles.FINANCE, Roles.MANAGER, Roles.ADMINISTRATOR);
        return bookings.findAllDetailed().stream()
                .map(booking -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("bookingId", booking.getBookingId());
                    row.put("customerName", booking.getCustomer().getUser().getFullName());
                    row.put("roomNumber", booking.getRoom().getRoomNumber());
                    row.put("status", booking.getStatus());
                    row.put("totalAmount", booking.getTotalAmount());
                    row.put("outstanding", bookingService.outstanding(booking));
                    row.put("currency", "LKR");
                    return row;
                })
                .filter(row -> ((BigDecimal) row.get("outstanding")).signum() > 0)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listInvoices() {
        if (current.hasAny(Roles.FINANCE, Roles.MANAGER, Roles.ADMINISTRATOR)) {
            return invoices.findAllByOrderByIssueDateDesc().stream().map(this::invoiceView).toList();
        }
        current.requireAny(Roles.CUSTOMER);
        Long customerId = current.customer().getCustomerId();
        List<Map<String, Object>> mine = new java.util.ArrayList<>();
        invoices.findByBookingCustomerCustomerIdOrderByIssueDateDesc(customerId).forEach(row -> mine.add(invoiceView(row)));
        invoices.findByEventBookingCustomerCustomerIdOrderByIssueDateDesc(customerId).forEach(row -> mine.add(invoiceView(row)));
        mine.sort((a, b) -> String.valueOf(b.get("issueDate")).compareTo(String.valueOf(a.get("issueDate"))));
        return mine;
    }

    @Transactional
    public Map<String, Object> invoice(Requests.InvoiceWrite request) {
        current.requireAny(Roles.FINANCE, Roles.MANAGER, Roles.ADMINISTRATOR);
        boolean hasBooking = request.bookingId() != null;
        boolean hasEvent = request.eventBookingId() != null;
        if (hasBooking == hasEvent) {
            throw new PaymentException("An invoice belongs to one room booking or one event booking.");
        }
        BigDecimal other = request.otherCharges() == null ? BigDecimal.ZERO : request.otherCharges();
        BigDecimal discount = request.discount() == null ? BigDecimal.ZERO : request.discount();
        String otherError = SriLankaRules.moneyError(other, true);
        String discountError = SriLankaRules.moneyError(discount, true);
        if (!otherError.isEmpty() || !discountError.isEmpty()) {
            throw new ValidationException("Charges and discounts cannot be negative.",
                    Map.of("otherCharges", otherError.isEmpty() ? discountError : otherError));
        }
        BigDecimal subtotal;
        Booking booking = null;
        EventBooking event = null;
        if (hasBooking) {
            if (invoices.findByBookingBookingId(request.bookingId()).isPresent()) {
                throw new PaymentException("This booking already has an invoice.");
            }
            booking = bookings.findById(request.bookingId()).orElseThrow(() -> new ResourceNotFoundException("That booking was not found."));
            subtotal = booking.getTotalAmount();
        } else {
            if (invoices.findByEventBookingEventBookingId(request.eventBookingId()).isPresent()) {
                throw new PaymentException("This event already has an invoice.");
            }
            event = events.findById(request.eventBookingId()).orElseThrow(() -> new ResourceNotFoundException("That event booking was not found."));
            subtotal = event.getEstimatedAmount();
        }
        BigDecimal tax = subtotal.multiply(BigDecimal.valueOf(policies.taxPercent()))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        BigDecimal total = subtotal.add(tax).add(other).subtract(discount).setScale(2, RoundingMode.HALF_UP);
        if (total.signum() < 0) {
            throw new PaymentException("The invoice total cannot be negative.");
        }
        Invoice invoice = new Invoice();
        invoice.setInvoiceNumber(nextNumber());
        invoice.setBooking(booking);
        invoice.setEventBooking(event);
        invoice.setIssueDate(LocalDate.now(SriLankaRules.COLOMBO));
        invoice.setSubtotal(subtotal.setScale(2, RoundingMode.HALF_UP));
        invoice.setTaxAmount(tax);
        invoice.setOtherCharges(other.setScale(2, RoundingMode.HALF_UP));
        invoice.setDiscount(discount.setScale(2, RoundingMode.HALF_UP));
        invoice.setTotal(total);
        invoice.setStatus("Issued");
        invoices.save(invoice);
        BigDecimal outstanding = booking != null
                ? bookingService.outstanding(booking)
                : event.getEstimatedAmount().subtract(zero(payments.eventPaid(event.getEventBookingId())));
        markInvoice(invoice, outstanding);
        var owner = booking != null ? booking.getCustomer().getUser() : event.getCustomer().getUser();
        notifications.notify(owner, "Payment", "Invoice issued", "Invoice " + invoice.getInvoiceNumber() + " is ready.");
        audit.record(current.account(), "INVOICE", "Invoice", invoice.getInvoiceId(), invoice.getInvoiceNumber());
        return invoiceView(invoice);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> invoice(Long id) {
        Invoice invoice = invoices.findById(id).orElseThrow(() -> new ResourceNotFoundException("That invoice was not found."));
        if (!current.hasAny(Roles.FINANCE, Roles.MANAGER, Roles.ADMINISTRATOR)) {
            Long ownerId = invoice.getBooking() != null
                    ? invoice.getBooking().getCustomer().getUser().getUserId()
                    : invoice.getEventBooking().getCustomer().getUser().getUserId();
            if (!ownerId.equals(current.account().getUserId())) {
                throw new com.hotelhub.exception.ForbiddenException("You can only open your own invoices.");
            }
        }
        return invoiceView(invoice);
    }

    private void checkAmount(String status, BigDecimal amount, BigDecimal outstanding, BigDecimal paid) {
        if ("Completed".equals(status) && amount.compareTo(outstanding) > 0) {
            throw new PaymentException("The payment is higher than the outstanding balance.");
        }
        if ("Refunded".equals(status) && amount.compareTo(zero(paid)) > 0) {
            throw new PaymentException("The refund is higher than the amount already paid.");
        }
    }

    private void markInvoice(Invoice invoice, BigDecimal outstanding) {
        if (invoice != null && outstanding.signum() <= 0 && "Issued".equals(invoice.getStatus())) {
            invoice.setStatus("Paid");
            invoices.save(invoice);
        }
    }

    private String nextNumber() {
        String prefix = "INV-" + SriLankaRules.today().getYear() + "-";
        String last = invoices.findTopByInvoiceNumberStartingWithOrderByInvoiceNumberDesc(prefix)
                .map(Invoice::getInvoiceNumber).orElse(prefix + "0000");
        int sequence = Integer.parseInt(last.substring(prefix.length())) + 1;
        return prefix + String.format("%04d", sequence);
    }

    private Map<String, Object> view(Payment payment) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("paymentId", payment.getPaymentId());
        row.put("bookingId", payment.getBooking() == null ? null : payment.getBooking().getBookingId());
        row.put("eventBookingId", payment.getEventBooking() == null ? null : payment.getEventBooking().getEventBookingId());
        row.put("amount", payment.getAmount());
        row.put("method", payment.getMethod());
        row.put("referenceNumber", payment.getReferenceNumber());
        row.put("status", payment.getStatus());
        row.put("paymentDate", payment.getPaymentDate());
        row.put("currency", "LKR");
        return row;
    }

    private Map<String, Object> invoiceView(Invoice invoice) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("invoiceId", invoice.getInvoiceId());
        row.put("invoiceNumber", invoice.getInvoiceNumber());
        row.put("bookingId", invoice.getBooking() == null ? null : invoice.getBooking().getBookingId());
        row.put("eventBookingId", invoice.getEventBooking() == null ? null : invoice.getEventBooking().getEventBookingId());
        row.put("issueDate", invoice.getIssueDate());
        row.put("subtotal", invoice.getSubtotal());
        row.put("taxAmount", invoice.getTaxAmount());
        row.put("otherCharges", invoice.getOtherCharges());
        row.put("discount", invoice.getDiscount());
        row.put("total", invoice.getTotal());
        row.put("status", invoice.getStatus());
        row.put("currency", "LKR");
        if (invoice.getBooking() != null) {
            row.put("customerName", invoice.getBooking().getCustomer().getUser().getFullName());
            row.put("customerEmail", invoice.getBooking().getCustomer().getUser().getEmail());
            row.put("description", "Room " + invoice.getBooking().getRoom().getRoomNumber()
                    + " · " + invoice.getBooking().getRoom().getRoomType().getTypeName());
            row.put("stay", invoice.getBooking().getCheckInDate() + " to " + invoice.getBooking().getCheckOutDate());
        } else if (invoice.getEventBooking() != null) {
            row.put("customerName", invoice.getEventBooking().getCustomer().getUser().getFullName());
            row.put("customerEmail", invoice.getEventBooking().getCustomer().getUser().getEmail());
            row.put("description", invoice.getEventBooking().getEventType() + " · " + invoice.getEventBooking().getVenue().getVenueName());
            row.put("stay", String.valueOf(invoice.getEventBooking().getEventStart()));
        }
        return row;
    }

    private static BigDecimal zero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static String blank(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
