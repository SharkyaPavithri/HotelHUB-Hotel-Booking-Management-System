package com.hotelhub.service;

import com.hotelhub.common.Roles;
import com.hotelhub.dto.Requests;
import com.hotelhub.exception.ResourceNotFoundException;
import com.hotelhub.exception.ValidationException;
import com.hotelhub.model.Customer;
import com.hotelhub.model.HotelPolicy;
import com.hotelhub.model.Role;
import com.hotelhub.model.UserAccount;
import com.hotelhub.model.AuditLog;
import com.hotelhub.repository.AuditLogRepository;
import com.hotelhub.repository.BookingRepository;
import com.hotelhub.repository.ContactMessageRepository;
import com.hotelhub.repository.CustomerRepository;
import com.hotelhub.repository.EventBookingRepository;
import com.hotelhub.repository.HotelPolicyRepository;
import com.hotelhub.repository.PaymentRepository;
import com.hotelhub.repository.RoleRepository;
import com.hotelhub.repository.RoomRepository;
import com.hotelhub.repository.ServiceRequestRepository;
import com.hotelhub.repository.UserAccountRepository;
import com.hotelhub.security.CurrentUser;
import com.hotelhub.util.SriLankaRules;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class AdminService {

    private static final Set<String> STAFF_ROLES = Set.of(
            Roles.RECEPTION, Roles.EVENT_COORDINATOR, Roles.FINANCE, Roles.MANAGER, Roles.ADMINISTRATOR);
    private static final Set<String> ACCOUNT_STATUS = Set.of("Active", "Inactive", "Locked");

    private final UserAccountRepository users;
    private final CustomerRepository customers;
    private final RoleRepository roles;
    private final HotelPolicyRepository policies;
    private final BookingRepository bookings;
    private final EventBookingRepository events;
    private final RoomRepository rooms;
    private final PaymentRepository payments;
    private final ContactMessageRepository contacts;
    private final ServiceRequestRepository serviceRequests;
    private final AuditLogRepository logs;
    private final PolicyService policyService;
    private final BookingService bookingService;
    private final PasswordEncoder passwords;
    private final CurrentUser current;
    private final AuditService audit;
    private final EntityManager entityManager;

    public AdminService(
            UserAccountRepository users,
            CustomerRepository customers,
            RoleRepository roles,
            HotelPolicyRepository policies,
            BookingRepository bookings,
            EventBookingRepository events,
            RoomRepository rooms,
            PaymentRepository payments,
            ContactMessageRepository contacts,
            ServiceRequestRepository serviceRequests,
            AuditLogRepository logs,
            PolicyService policyService,
            BookingService bookingService,
            PasswordEncoder passwords,
            CurrentUser current,
            AuditService audit,
            EntityManager entityManager) {
        this.users = users;
        this.customers = customers;
        this.roles = roles;
        this.policies = policies;
        this.bookings = bookings;
        this.events = events;
        this.rooms = rooms;
        this.payments = payments;
        this.contacts = contacts;
        this.serviceRequests = serviceRequests;
        this.logs = logs;
        this.policyService = policyService;
        this.bookingService = bookingService;
        this.passwords = passwords;
        this.current = current;
        this.audit = audit;
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> customers(String query) {
        current.requireAny(Roles.ADMINISTRATOR, Roles.MANAGER, Roles.RECEPTION);
        String needle = query == null ? "" : query.trim().toLowerCase();
        return customers.findAll().stream()
                .filter(customer -> needle.isEmpty()
                        || contains(customer.getUser().getFullName(), needle)
                        || contains(customer.getUser().getEmail(), needle)
                        || contains(customer.getUser().getPhone(), needle))
                .map(this::customerView)
                .toList();
    }

    @Transactional
    public Map<String, Object> setCustomerStatus(Long customerId, String status) {
        current.requireAny(Roles.ADMINISTRATOR);
        if (status == null || !ACCOUNT_STATUS.contains(status)) {
            throw new ValidationException("Choose Active, Inactive, or Locked.", Map.of("accountStatus", "Choose Active, Inactive, or Locked."));
        }
        Customer customer = customers.findById(customerId).orElseThrow(() -> new ResourceNotFoundException("That guest was not found."));
        customer.getUser().setAccountStatus(status);
        users.save(customer.getUser());
        audit.record(current.account(), "STATUS", "Customer", customerId, status);
        return customerView(customer);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> users() {
        current.requireAny(Roles.ADMINISTRATOR);
        return users.findByRoleRoleNameNotOrderByFullNameAsc(Roles.CUSTOMER).stream().map(this::userView).toList();
    }

    @Transactional
    public Map<String, Object> createUser(Requests.StaffUser request) {
        current.requireAny(Roles.ADMINISTRATOR);
        return userView(writeUser(new UserAccount(), request, true));
    }

    @Transactional
    public Map<String, Object> updateUser(Long id, Requests.StaffUser request) {
        current.requireAny(Roles.ADMINISTRATOR);
        UserAccount user = users.findById(id).orElseThrow(() -> new ResourceNotFoundException("That user was not found."));
        return userView(writeUser(user, request, false));
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> policies() {
        current.requireAny(Roles.MANAGER, Roles.ADMINISTRATOR);
        return policies.findAll().stream().map(policy -> {
            Map<String, Object> view = new LinkedHashMap<>();
            view.put("policyKey", policy.getPolicyKey());
            view.put("policyValue", policy.getPolicyValue());
            view.put("description", policy.getDescription());
            view.put("updatedAt", policy.getUpdatedAt());
            return view;
        }).toList();
    }

    @Transactional
    public Map<String, Object> updatePolicy(String key, String value) {
        current.requireAny(Roles.MANAGER, Roles.ADMINISTRATOR);
        policyService.update(key, value, current.account());
        audit.record(current.account(), "POLICY", "HotelPolicy", null, key + "=" + value);
        HotelPolicy policy = policyService.require(key);
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("policyKey", policy.getPolicyKey());
        view.put("policyValue", policy.getPolicyValue());
        view.put("description", policy.getDescription());
        return view;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> report(String type, LocalDate from, LocalDate to) {
        current.requireAny(Roles.MANAGER, Roles.ADMINISTRATOR, Roles.FINANCE);
        LocalDate start = from == null ? SriLankaRules.today().withDayOfMonth(1) : from;
        LocalDate end = to == null ? SriLankaRules.today().plusDays(1) : to;
        if (!end.isAfter(start)) {
            throw new ValidationException("The report end date must be after the start date.", Map.of("to", "The report end date must be after the start date."));
        }
        String kind = type == null ? "dashboard" : type;
        return switch (kind) {
            case "occupancy" -> occupancy(start, end);
            case "revenue" -> revenue(start, end);
            case "events" -> eventReport(start, end);
            default -> dashboard();
        };
    }

    @Transactional(readOnly = true)
    public Map<String, Object> deskQueue() {
        current.requireAny(Roles.RECEPTION, Roles.MANAGER, Roles.ADMINISTRATOR);
        return queue();
    }

    private Map<String, Object> dashboard() {
        LocalDate today = SriLankaRules.today();
        long roomsCount = rooms.count();
        long inHouse = bookings.countByStatus("Checked-in");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("arrivalsToday", bookings.countByStatusAndCheckInDate("Confirmed", today)
                + bookings.countByStatusAndCheckInDate("Pending", today));
        body.put("inHouse", inHouse);
        body.put("occupancyPercent", roomsCount == 0 ? 0 : Math.round(inHouse * 1000.0 / roomsCount) / 10.0);
        body.put("pendingBookings", bookings.countByStatus("Pending"));
        body.put("pendingEvents", events.countByStatus("Pending"));
        body.put("newMessages", contacts.countByStatus("New"));
        body.put("openRequests", serviceRequests.countByStatus("Pending") + serviceRequests.countByStatus("In Progress"));
        body.put("guestCount", customers.count());
        BigDecimal outstanding = bookings.findAll().stream()
                .map(bookingService::outstanding)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        body.put("outstanding", outstanding);
        body.put("collectedToday", payments.collectedBetween(today.atStartOfDay(), today.plusDays(1).atStartOfDay()));
        body.put("currency", "LKR");
        body.put("updatedAt", LocalDateTime.now());
        body.put("activity", recentActivity());
        body.putAll(queue());
        return body;
    }

    private Map<String, Object> queue() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("messages", contacts.findAllByOrderByCreatedAtDesc().stream().limit(12).map(row -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("messageId", row.getMessageId());
            item.put("fullName", row.getFullName());
            item.put("email", row.getEmail());
            item.put("topic", row.getTopic());
            item.put("message", row.getBody());
            item.put("status", row.getStatus());
            item.put("createdAt", row.getCreatedAt());
            return item;
        }).toList());
        body.put("requests", serviceRequests.findAllDetailed().stream()
                .filter(row -> "Pending".equals(row.getStatus()) || "In Progress".equals(row.getStatus()))
                .limit(12)
                .map(row -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("serviceRequestId", row.getServiceRequestId());
                    item.put("serviceName", row.getService().getServiceName());
                    item.put("status", row.getStatus());
                    item.put("quantity", row.getQuantity());
                    item.put("notes", row.getRequestNotes());
                    item.put("bookingId", row.getBooking() == null ? null : row.getBooking().getBookingId());
                    item.put("guestName", row.getBooking() != null
                            ? row.getBooking().getCustomer().getUser().getFullName()
                            : row.getEventBooking().getCustomer().getUser().getFullName());
                    return item;
                }).toList());
        body.put("bookings", bookings.findAllDetailed().stream()
                .filter(row -> "Pending".equals(row.getStatus()) || "Confirmed".equals(row.getStatus()))
                .limit(12)
                .map(row -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("bookingId", row.getBookingId());
                    item.put("guestName", row.getCustomer().getUser().getFullName());
                    item.put("roomNumber", row.getRoom().getRoomNumber());
                    item.put("status", row.getStatus());
                    item.put("checkIn", row.getCheckInDate());
                    item.put("checkOut", row.getCheckOutDate());
                    item.put("specialRequests", row.getSpecialRequests());
                    return item;
                }).toList());
        body.put("needs", bookings.findAllDetailed().stream()
                .filter(row -> row.getSpecialRequests() != null && !row.getSpecialRequests().isBlank())
                .filter(row -> !"Cancelled".equals(row.getStatus()) && !"Checked-out".equals(row.getStatus()) && !"No-show".equals(row.getStatus()))
                .limit(12)
                .map(row -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("bookingId", row.getBookingId());
                    item.put("guestName", row.getCustomer().getUser().getFullName());
                    item.put("roomNumber", row.getRoom().getRoomNumber());
                    item.put("status", row.getStatus());
                    item.put("specialRequests", row.getSpecialRequests());
                    return item;
                }).toList());
        return body;
    }

    private List<Map<String, Object>> recentActivity() {
        Set<String> skip = Set.of("LOGIN", "LOGOUT_ALL");
        return logs.findAll(PageRequest.of(0, 80, Sort.by(Sort.Direction.DESC, "createdAt"))).stream()
                .filter(row -> !skip.contains(row.getAction()))
                .filter(row -> !("STATUS".equals(row.getAction()) && "Room".equals(row.getEntityName())))
                .limit(20)
                .map(this::activityView)
                .toList();
    }

    private Map<String, Object> activityView(AuditLog row) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("action", row.getAction());
        item.put("entity", row.getEntityName());
        item.put("entityId", row.getEntityId());
        item.put("details", row.getDetails());
        item.put("createdAt", row.getCreatedAt());
        item.put("actor", row.getUser() == null ? "Guest" : row.getUser().getFullName());
        return item;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> occupancy(LocalDate from, LocalDate to) {
        List<Object[]> rows = entityManager.createNativeQuery("""
                SELECT r.RoomNumber,
                       COALESCE(SUM(GREATEST(DATEDIFF(LEAST(s.CheckOutDate, :to), GREATEST(s.CheckInDate, :from)), 0)), 0)
                FROM Room r
                LEFT JOIN ConfirmedRoomStay s
                  ON s.RoomID = r.RoomID
                 AND s.CheckInDate < :to
                 AND s.CheckOutDate > :from
                GROUP BY r.RoomID, r.RoomNumber
                ORDER BY r.RoomNumber
                """).setParameter("from", from).setParameter("to", to).getResultList();
        long nights = SriLankaRules.nights(from, to);
        List<Map<String, Object>> rooms = new ArrayList<>();
        long booked = 0;
        for (Object[] row : rows) {
            long roomNights = ((Number) row[1]).longValue();
            booked += roomNights;
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("roomNumber", row[0]);
            item.put("nightsBooked", roomNights);
            item.put("nightsInRange", nights);
            rooms.add(item);
        }
        long available = nights * Math.max(rooms.size(), 1);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("from", from);
        body.put("to", to);
        body.put("rooms", rooms);
        body.put("occupancyPercent", available == 0 ? 0 : Math.round(booked * 1000.0 / available) / 10.0);
        return body;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> revenue(LocalDate from, LocalDate to) {
        List<Object[]> rows = entityManager.createNativeQuery("""
                SELECT DATE_FORMAT(PaymentDate, '%Y-%m'), Method,
                       SUM(CASE WHEN Status = 'Completed' THEN Amount WHEN Status = 'Refunded' THEN -Amount ELSE 0 END)
                FROM Payment
                WHERE PaymentDate >= :from AND PaymentDate < :to
                GROUP BY DATE_FORMAT(PaymentDate, '%Y-%m'), Method
                ORDER BY 1, 2
                """).setParameter("from", from.atStartOfDay()).setParameter("to", to.atStartOfDay()).getResultList();
        List<Map<String, Object>> lines = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (Object[] row : rows) {
            BigDecimal amount = row[2] == null ? BigDecimal.ZERO : new BigDecimal(row[2].toString());
            total = total.add(amount);
            lines.add(Map.of("month", row[0], "method", row[1], "amount", amount, "currency", "LKR"));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("from", from);
        body.put("to", to);
        body.put("lines", lines);
        body.put("total", total);
        body.put("currency", "LKR");
        return body;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> eventReport(LocalDate from, LocalDate to) {
        LocalDateTime start = from.atStartOfDay();
        LocalDateTime end = to.atStartOfDay();
        List<Object[]> rows = entityManager.createNativeQuery("""
                SELECT Status, COUNT(*)
                FROM EventBooking
                WHERE EventStart >= :from AND EventStart < :to
                GROUP BY Status
                """).setParameter("from", start).setParameter("to", end).getResultList();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("from", from);
        body.put("to", to);
        body.put("byStatus", rows.stream().map(row -> Map.of("status", row[0], "count", ((Number) row[1]).longValue())).toList());
        return body;
    }

    private UserAccount writeUser(UserAccount user, Requests.StaffUser request, boolean creating) {
        Map<String, String> errors = SriLankaRules.errors();
        put(errors, "fullName", SriLankaRules.nameError(request.fullName()));
        put(errors, "email", SriLankaRules.emailError(request.email()));
        if (request.phone() != null && !request.phone().isBlank()) {
            put(errors, "phone", SriLankaRules.phoneError(request.phone(), false));
        }
        put(errors, "username", SriLankaRules.usernameError(request.username()));
        if (creating || (request.password() != null && !request.password().isBlank())) {
            put(errors, "password", SriLankaRules.passwordError(request.password()));
        }
        if (request.role() == null || !STAFF_ROLES.contains(request.role())) {
            errors.put("role", "Choose a staff role.");
        }
        String status = request.accountStatus() == null || request.accountStatus().isBlank() ? "Active" : request.accountStatus();
        if (!ACCOUNT_STATUS.contains(status)) {
            errors.put("accountStatus", "Choose Active, Inactive, or Locked.");
        }
        String email = request.email() == null ? "" : request.email().trim().toLowerCase();
        String username = request.username() == null ? "" : request.username().trim();
        if (!email.isEmpty() && users.findByEmailIgnoreCase(email).filter(found -> !found.getUserId().equals(user.getUserId())).isPresent()) {
            errors.put("email", "That email is already registered.");
        }
        if (!username.isEmpty() && users.findByUsernameIgnoreCase(username).filter(found -> !found.getUserId().equals(user.getUserId())).isPresent()) {
            errors.put("username", "That username is already taken.");
        }
        SriLankaRules.reject(errors);
        Role role = roles.findByRoleName(request.role()).orElseThrow(() -> new ResourceNotFoundException("That role was not found."));
        user.setRole(role);
        user.setFullName(request.fullName().trim().replaceAll("\\s+", " "));
        user.setEmail(email);
        user.setUsername(username);
        user.setPhone(request.phone() == null || request.phone().isBlank() ? null : SriLankaRules.canonicalPhone(request.phone()));
        user.setAccountStatus(status);
        if (request.password() != null && !request.password().isBlank()) {
            user.setPasswordHash(passwords.encode(request.password()));
        }
        users.save(user);
        audit.record(current.account(), creating ? "CREATE" : "UPDATE", "UserAccount", user.getUserId(), user.getUsername());
        return user;
    }

    private Map<String, Object> customerView(Customer customer) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("customerId", customer.getCustomerId());
        view.put("userId", customer.getUser().getUserId());
        view.put("fullName", customer.getUser().getFullName());
        view.put("email", customer.getUser().getEmail());
        view.put("phone", customer.getUser().getPhone());
        view.put("address", customer.getAddress());
        view.put("accountStatus", customer.getUser().getAccountStatus());
        return view;
    }

    private Map<String, Object> userView(UserAccount user) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("userId", user.getUserId());
        view.put("fullName", user.getFullName());
        view.put("email", user.getEmail());
        view.put("username", user.getUsername());
        view.put("phone", user.getPhone());
        view.put("role", user.getRole().getRoleName());
        view.put("accountStatus", user.getAccountStatus());
        return view;
    }

    private static boolean contains(String value, String needle) {
        return value != null && value.toLowerCase().contains(needle);
    }

    private static void put(Map<String, String> errors, String field, String message) {
        if (message != null && !message.isEmpty()) {
            errors.put(field, message);
        }
    }
}
