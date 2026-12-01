package com.hotelhub.service;

import com.hotelhub.common.Roles;
import com.hotelhub.dto.Requests;
import com.hotelhub.exception.ResourceNotFoundException;
import com.hotelhub.exception.ValidationException;
import com.hotelhub.model.Customer;
import com.hotelhub.model.LoginAttempt;
import com.hotelhub.model.PasswordResetToken;
import com.hotelhub.model.Role;
import com.hotelhub.model.UserAccount;
import com.hotelhub.repository.BookingRepository;
import com.hotelhub.repository.CustomerRepository;
import com.hotelhub.repository.EventBookingRepository;
import com.hotelhub.repository.LoginAttemptRepository;
import com.hotelhub.repository.NotificationRepository;
import com.hotelhub.repository.PasswordResetTokenRepository;
import com.hotelhub.repository.PaymentRepository;
import com.hotelhub.repository.RoleRepository;
import com.hotelhub.repository.ServiceRequestRepository;
import com.hotelhub.repository.UserAccountRepository;
import com.hotelhub.exception.ForbiddenException;
import com.hotelhub.security.CurrentUser;
import com.hotelhub.security.HotelUserDetails;
import com.hotelhub.security.JwtService;
import com.hotelhub.security.TokenHash;
import com.hotelhub.security.TokenRevocationService;
import com.hotelhub.util.SriLankaRules;
import io.jsonwebtoken.Claims;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AuthService {

    private static final int LOGIN_WINDOW_MINUTES = 15;
    private static final int LOGIN_FAIL_LIMIT = 8;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserAccountRepository users;
    private final CustomerRepository customers;
    private final RoleRepository roles;
    private final PasswordEncoder passwords;
    private final JwtService jwt;
    private final TokenRevocationService revoked;
    private final CurrentUser current;
    private final AuditService audit;
    private final FileStorage files;
    private final PasswordResetTokenRepository resetTokens;
    private final LoginAttemptRepository attempts;
    private final BookingRepository bookings;
    private final EventBookingRepository events;
    private final PaymentRepository payments;
    private final ServiceRequestRepository serviceRequests;
    private final NotificationRepository notifications;
    private final NotificationService notice;
    private final MailService mail;

    public AuthService(
            UserAccountRepository users,
            CustomerRepository customers,
            RoleRepository roles,
            PasswordEncoder passwords,
            JwtService jwt,
            TokenRevocationService revoked,
            CurrentUser current,
            AuditService audit,
            FileStorage files,
            PasswordResetTokenRepository resetTokens,
            LoginAttemptRepository attempts,
            BookingRepository bookings,
            EventBookingRepository events,
            PaymentRepository payments,
            ServiceRequestRepository serviceRequests,
            NotificationRepository notifications,
            NotificationService notice,
            MailService mail) {
        this.users = users;
        this.customers = customers;
        this.roles = roles;
        this.passwords = passwords;
        this.jwt = jwt;
        this.revoked = revoked;
        this.current = current;
        this.audit = audit;
        this.files = files;
        this.resetTokens = resetTokens;
        this.attempts = attempts;
        this.bookings = bookings;
        this.events = events;
        this.payments = payments;
        this.serviceRequests = serviceRequests;
        this.notifications = notifications;
        this.notice = notice;
        this.mail = mail;
    }

    @Transactional
    public Map<String, Object> register(Requests.Register request) {
        Map<String, String> errors = SriLankaRules.errors();
        SriLankaRules.put(errors, "fullName", SriLankaRules.nameError(request.fullName()));
        SriLankaRules.put(errors, "email", SriLankaRules.emailError(request.email()));
        SriLankaRules.put(errors, "phone", SriLankaRules.phoneError(request.phone(), true));
        SriLankaRules.put(errors, "username", SriLankaRules.usernameError(request.username()));
        SriLankaRules.put(errors, "password", SriLankaRules.passwordError(request.password()));
        if (request.password() != null && request.confirmPassword() != null && !request.password().equals(request.confirmPassword())) {
            errors.put("confirmPassword", "The passwords do not match.");
        }
        if (request.password() != null) {
            String lowered = request.password().toLowerCase();
            if (request.username() != null && lowered.equals(request.username().trim().toLowerCase())) {
                errors.put("password", "Do not use your username as the password.");
            }
            if (request.email() != null && lowered.equals(request.email().trim().toLowerCase())) {
                errors.put("password", "Do not use your username or email as the password.");
            }
        }
        String email = request.email() == null ? "" : request.email().trim().toLowerCase();
        String username = request.username() == null ? "" : request.username().trim();
        if (!email.isEmpty() && users.existsByEmailIgnoreCase(email)) {
            errors.put("email", "That email is already registered.");
        }
        if (!username.isEmpty() && users.existsByUsernameIgnoreCase(username)) {
            errors.put("username", "That username is already taken.");
        }
        SriLankaRules.reject(errors);

        Role customerRole = roles.findByRoleName(Roles.CUSTOMER)
                .orElseThrow(() -> new IllegalStateException("Customer role is missing"));
        UserAccount user = new UserAccount();
        user.setRole(customerRole);
        user.setFullName(request.fullName().trim().replaceAll("\\s+", " "));
        user.setEmail(email);
        user.setUsername(username);
        user.setPhone(SriLankaRules.canonicalPhone(request.phone()));
        user.setPasswordHash(passwords.encode(request.password()));
        user.setAccountStatus("Active");
        users.save(user);

        Customer customer = new Customer();
        customer.setUser(user);
        customer.setAddress(blankToNull(request.address()));
        customers.save(customer);
        audit.record(user, "REGISTER", "UserAccount", user.getUserId(), user.getEmail());
        notice.notifyDesk("Register", "New guest account", user.getFullName() + " registered (" + user.getEmail() + ").");
        return session(user, customer.getCustomerId());
    }

    @Transactional
    public Map<String, Object> login(Requests.Login request, String ipAddress) {
        if (request.username() == null || request.username().isBlank() || request.password() == null || request.password().isBlank()) {
            throw new BadCredentialsException("The email, username, or password is not correct.");
        }
        String key = request.username().trim().toLowerCase();
        LocalDateTime window = LocalDateTime.now().minusMinutes(LOGIN_WINDOW_MINUTES);
        if (attempts.countByIdentityKeyAndSuccessFalseAndCreatedAtAfter(key, window) >= LOGIN_FAIL_LIMIT) {
            throw new BadCredentialsException("Too many failed sign-ins. Wait 15 minutes and try again.");
        }
        UserAccount user = users.findByUsernameIgnoreCase(request.username().trim())
                .or(() -> users.findByEmailIgnoreCase(request.username().trim()))
                .orElse(null);
        if (user == null || !passwords.matches(request.password(), user.getPasswordHash())) {
            recordAttempt(key, ipAddress, false);
            throw new BadCredentialsException("The email, username, or password is not correct.");
        }
        if (!"Active".equals(user.getAccountStatus())) {
            recordAttempt(key, ipAddress, false);
            throw new BadCredentialsException("This account cannot sign in.");
        }
        recordAttempt(key, ipAddress, true);
        Long customerId = customers.findByUserUserId(user.getUserId()).map(Customer::getCustomerId).orElse(null);
        audit.record(user, "LOGIN", "UserAccount", user.getUserId(), null);
        return session(user, customerId);
    }

    public void logout(String bearer, String cookieToken) {
        String raw = rawToken(bearer, cookieToken);
        if (raw == null) {
            return;
        }
        try {
            Claims claims = jwt.parse(raw);
            revoked.revoke(claims.getId(), claims.getExpiration().toInstant());
        } catch (RuntimeException ignored) {
            // Already signed out or token expired.
        }
    }

    public void logoutEverywhere() {
        UserAccount user = current.account();
        revoked.revokeUser(user.getUserId());
        audit.record(user, "LOGOUT_ALL", "UserAccount", user.getUserId(), null);
    }

    @Transactional
    public void closeAccount() {
        UserAccount user = users.findById(current.account().getUserId()).orElseThrow();
        if (!Roles.CUSTOMER.equals(user.getRole().getRoleName())) {
            throw new ForbiddenException("Staff accounts are closed by an administrator.");
        }
        customers.findByUserUserId(user.getUserId()).ifPresent(customer -> {
            bookings.findByCustomerCustomerIdOrderByBookingDateDesc(customer.getCustomerId()).forEach(booking -> {
                if ("Pending".equals(booking.getStatus())) {
                    booking.setStatus("Cancelled");
                    booking.setCancellationReason("Account closed by the guest.");
                    booking.setCancelledAt(SriLankaRules.now());
                    bookings.save(booking);
                }
            });
            events.findByCustomerCustomerIdOrderByEventStartDesc(customer.getCustomerId()).forEach(event -> {
                if ("Pending".equals(event.getStatus())) {
                    event.setStatus("Cancelled");
                    event.setCancellationReason("Account closed by the guest.");
                    event.setCancelledAt(SriLankaRules.now());
                    events.save(event);
                }
            });
            customer.setAddress(null);
            customer.setImagePath(null);
            customers.save(customer);
        });
        user.setFullName("Closed account");
        user.setEmail("closed-" + user.getUserId() + "@closed.hotelhub.local");
        user.setUsername("closed" + user.getUserId());
        user.setPhone(null);
        user.setPasswordHash(passwords.encode(TokenHash.randomToken()));
        user.setAccountStatus("Inactive");
        users.save(user);
        revoked.revokeUser(user.getUserId());
        audit.record(user, "CLOSE_ACCOUNT", "UserAccount", user.getUserId(), null);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> me() {
        UserAccount user = current.account();
        Long customerId = customers.findByUserUserId(user.getUserId()).map(Customer::getCustomerId).orElse(null);
        return profile(user, customerId);
    }

    @Transactional
    public Map<String, Object> forgot(Requests.ForgotPassword request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("message", "If that email is on a HotelHUB account, a six-digit code is on its way.");
        if (request.email() == null || !SriLankaRules.emailError(request.email()).isEmpty()) {
            return body;
        }
        String email = request.email().trim();
        UserAccount user = users.findByEmailIgnoreCase(email).orElse(null);
        if (user == null || !"Active".equals(user.getAccountStatus())) {
            return body;
        }
        resetTokens.findByUserUserIdAndUsedAtIsNull(user.getUserId()).forEach(resetTokens::delete);
        String code = String.format("%06d", RANDOM.nextInt(1_000_000));
        PasswordResetToken row = new PasswordResetToken();
        row.setUser(user);
        row.setTokenHash(TokenHash.sha256("code|" + user.getUserId() + "|" + code));
        row.setExpiresAt(LocalDateTime.now().plusMinutes(10));
        resetTokens.save(row);
        mail.send(
                user.getEmail(),
                "Hotel De Plaza verification code",
                "Hello " + user.getFullName() + ",\n\n"
                        + "Your HotelHUB password reset code is " + code + ".\n"
                        + "It expires in 10 minutes. If you did not ask for this, ignore the message.\n\n"
                        + "Hotel De Plaza\n149/1, Kuda Payagala, Payagala\n+94741152614");
        return body;
    }

    @Transactional
    public Map<String, Object> verifyReset(Requests.VerifyReset request) {
        Map<String, String> errors = SriLankaRules.errors();
        SriLankaRules.put(errors, "email", SriLankaRules.emailError(request.email()));
        if (request.code() == null || !request.code().trim().matches("\\d{6}")) {
            errors.put("code", "Enter the six-digit code from your email.");
        }
        SriLankaRules.reject(errors);
        UserAccount user = users.findByEmailIgnoreCase(request.email().trim())
                .orElseThrow(() -> new ValidationException("That code is not correct.", Map.of("code", "That code is not correct.")));
        PasswordResetToken row = resetTokens
                .findByTokenHashAndUsedAtIsNull(TokenHash.sha256("code|" + user.getUserId() + "|" + request.code().trim()))
                .orElseThrow(() -> new ValidationException("That code is not correct.", Map.of("code", "That code is not correct.")));
        if (row.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new ValidationException("That code has expired. Request a new one.", Map.of("code", "That code has expired. Request a new one."));
        }
        String ticket = TokenHash.randomToken();
        row.setTokenHash(TokenHash.sha256("ticket|" + ticket));
        row.setExpiresAt(LocalDateTime.now().plusMinutes(15));
        resetTokens.save(row);
        return Map.of("ticket", ticket);
    }

    @Transactional
    public Map<String, Object> reset(Requests.ResetPassword request) {
        Map<String, String> errors = SriLankaRules.errors();
        SriLankaRules.put(errors, "password", SriLankaRules.passwordError(request.password()));
        if (request.password() != null && !request.password().equals(request.confirmPassword())) {
            errors.put("confirmPassword", "The passwords do not match.");
        }
        if (request.token() == null || request.token().isBlank()) {
            errors.put("token", "Verify the email code before choosing a new password.");
        }
        SriLankaRules.reject(errors);
        PasswordResetToken row = resetTokens.findByTokenHashAndUsedAtIsNull(TokenHash.sha256("ticket|" + request.token().trim()))
                .orElseThrow(() -> new ValidationException("That reset step is not valid. Start again from forgot password.",
                        Map.of("token", "That reset step is not valid. Start again from forgot password.")));
        if (row.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new ValidationException("That reset step has expired. Start again from forgot password.",
                    Map.of("token", "That reset step has expired. Start again from forgot password."));
        }
        UserAccount user = row.getUser();
        if (request.password().equalsIgnoreCase(user.getUsername()) || request.password().equalsIgnoreCase(user.getEmail())) {
            throw new ValidationException("Do not use your username or email as the password.",
                    Map.of("password", "Do not use your username or email as the password."));
        }
        user.setPasswordHash(passwords.encode(request.password()));
        users.save(user);
        row.setUsedAt(LocalDateTime.now());
        resetTokens.save(row);
        revoked.revokeUser(user.getUserId());
        audit.record(user, "RESET_PASSWORD", "UserAccount", user.getUserId(), null);
        Long customerId = customers.findByUserUserId(user.getUserId()).map(Customer::getCustomerId).orElse(null);
        return session(user, customerId);
    }

    @Transactional
    public Map<String, Object> updateProfile(Requests.ProfileUpdate request) {
        UserAccount user = users.findById(current.account().getUserId()).orElseThrow();
        Map<String, String> errors = SriLankaRules.errors();
        SriLankaRules.put(errors, "fullName", SriLankaRules.nameError(request.fullName()));
        SriLankaRules.put(errors, "phone", SriLankaRules.phoneError(request.phone(), true));
        SriLankaRules.reject(errors);
        user.setFullName(request.fullName().trim().replaceAll("\\s+", " "));
        user.setPhone(SriLankaRules.canonicalPhone(request.phone()));
        Customer customer = customers.findByUserUserId(user.getUserId()).orElse(null);
        if (customer != null) {
            customer.setAddress(blankToNull(request.address()));
            customers.save(customer);
        }
        users.save(user);
        audit.record(user, "UPDATE_PROFILE", "UserAccount", user.getUserId(), null);
        return profile(user, customer == null ? null : customer.getCustomerId());
    }

    @Transactional
    public Map<String, Object> updatePhoto(MultipartFile file) {
        UserAccount user = current.account();
        Customer customer = customers.findByUserUserId(user.getUserId())
                .orElseThrow(() -> new com.hotelhub.exception.ForbiddenException("Only a guest profile has a photo."));
        customer.setImagePath(files.store(file, "guest-" + customer.getCustomerId()));
        customers.save(customer);
        return profile(user, customer.getCustomerId());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> exportMine() {
        UserAccount user = current.account();
        Customer customer = customers.findByUserUserId(user.getUserId()).orElse(null);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("exportedAt", SriLankaRules.now());
        body.put("profile", profile(user, customer == null ? null : customer.getCustomerId()));
        if (customer != null) {
            Long customerId = customer.getCustomerId();
            body.put("bookings", bookings.findByCustomerCustomerIdOrderByBookingDateDesc(customerId).stream().map(booking -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("bookingId", booking.getBookingId());
                row.put("roomNumber", booking.getRoom() == null ? null : booking.getRoom().getRoomNumber());
                row.put("checkIn", booking.getCheckInDate());
                row.put("checkOut", booking.getCheckOutDate());
                row.put("guestCount", booking.getGuestCount());
                row.put("totalAmount", booking.getTotalAmount());
                row.put("status", booking.getStatus());
                row.put("specialRequests", booking.getSpecialRequests());
                row.put("bookingDate", booking.getBookingDate());
                return row;
            }).toList());
            body.put("events", events.findByCustomerCustomerIdOrderByEventStartDesc(customerId).stream().map(event -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("eventBookingId", event.getEventBookingId());
                row.put("eventType", event.getEventType());
                row.put("eventStart", event.getEventStart());
                row.put("eventEnd", event.getEventEnd());
                row.put("guestCount", event.getGuestCount());
                row.put("status", event.getStatus());
                row.put("estimatedAmount", event.getEstimatedAmount());
                row.put("requestedServices", event.getRequestedServices());
                return row;
            }).toList());
            body.put("payments", payments
                    .findByBookingCustomerCustomerIdOrEventBookingCustomerCustomerIdOrderByPaymentDateDesc(customerId, customerId)
                    .stream()
                    .map(payment -> {
                        Map<String, Object> row = new LinkedHashMap<>();
                        row.put("paymentId", payment.getPaymentId());
                        row.put("amount", payment.getAmount());
                        row.put("method", payment.getMethod());
                        row.put("status", payment.getStatus());
                        row.put("paymentDate", payment.getPaymentDate());
                        row.put("bookingId", payment.getBooking() == null ? null : payment.getBooking().getBookingId());
                        row.put("eventBookingId", payment.getEventBooking() == null ? null : payment.getEventBooking().getEventBookingId());
                        return row;
                    }).toList());
            body.put("serviceRequests", serviceRequests.findMine(customerId).stream().map(item -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("serviceRequestId", item.getServiceRequestId());
                row.put("serviceName", item.getService().getServiceName());
                row.put("quantity", item.getQuantity());
                row.put("unitPrice", item.getUnitPrice());
                row.put("status", item.getStatus());
                row.put("requestedAt", item.getRequestedAt());
                return row;
            }).toList());
        } else {
            body.put("bookings", List.of());
            body.put("events", List.of());
            body.put("payments", List.of());
            body.put("serviceRequests", List.of());
        }
        body.put("notifications", notifications.findByUserUserIdOrderByCreatedAtDesc(user.getUserId()).stream().map(note -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("title", note.getTitle());
            row.put("message", note.getMessage());
            row.put("type", note.getNotificationType());
            row.put("read", note.isRead());
            row.put("createdAt", note.getCreatedAt());
            return row;
        }).toList());
        return body;
    }

    private Map<String, Object> session(UserAccount user, Long customerId) {
        Map<String, Object> body = profile(user, customerId);
        body.put("token", jwt.accessToken(user.getUserId(), user.getUsername(), user.getRole().getRoleName()));
        return body;
    }

    private Map<String, Object> profile(UserAccount user, Long customerId) {
        Customer customer = customerId == null ? null : customers.findById(customerId).orElse(null);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("userId", user.getUserId());
        body.put("customerId", customerId);
        body.put("fullName", user.getFullName());
        body.put("email", user.getEmail());
        body.put("username", user.getUsername());
        body.put("phone", user.getPhone());
        body.put("address", customer == null ? null : customer.getAddress());
        body.put("imagePath", customer == null ? null : customer.getImagePath());
        body.put("role", user.getRole().getRoleName());
        body.put("accountStatus", user.getAccountStatus());
        return body;
    }

    private void recordAttempt(String identity, String ip, boolean success) {
        LoginAttempt row = new LoginAttempt();
        row.setIdentityKey(identity);
        row.setIpAddress(ip);
        row.setSuccess(success);
        attempts.save(row);
    }

    private static String rawToken(String bearer, String cookieToken) {
        if (bearer != null && bearer.startsWith("Bearer ")) {
            return bearer.substring(7);
        }
        if (cookieToken != null && !cookieToken.isBlank()) {
            return cookieToken;
        }
        return null;
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    public HotelUserDetails details() {
        return new HotelUserDetails(current.account());
    }
}
