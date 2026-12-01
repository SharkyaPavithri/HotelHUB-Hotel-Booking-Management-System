package com.hotelhub.service;

import com.hotelhub.common.Roles;
import com.hotelhub.dto.Requests;
import com.hotelhub.exception.BookingConflictException;
import com.hotelhub.exception.ForbiddenException;
import com.hotelhub.exception.ResourceNotFoundException;
import com.hotelhub.exception.ValidationException;
import com.hotelhub.model.Customer;
import com.hotelhub.model.EventBooking;
import com.hotelhub.model.EventPackage;
import com.hotelhub.model.EventVenue;
import com.hotelhub.repository.CustomerRepository;
import com.hotelhub.repository.EventBookingRepository;
import com.hotelhub.repository.EventPackageRepository;
import com.hotelhub.repository.EventVenueRepository;
import com.hotelhub.security.CurrentUser;
import com.hotelhub.util.SriLankaRules;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class EventService {

    private static final Set<String> TYPES = Set.of("Wedding", "Banquet", "Meeting", "Other");
    private static final Set<String> STATUSES = Set.of("Pending", "Approved", "Confirmed", "Completed", "Cancelled", "Rejected");
    private static final Set<String> HOLDING = Set.of("Approved", "Confirmed", "Completed");

    private final EventVenueRepository venues;
    private final EventPackageRepository packages;
    private final EventBookingRepository events;
    private final CustomerRepository customers;
    private final CurrentUser current;
    private final NotificationService notifications;
    private final AuditService audit;

    public EventService(
            EventVenueRepository venues,
            EventPackageRepository packages,
            EventBookingRepository events,
            CustomerRepository customers,
            CurrentUser current,
            NotificationService notifications,
            AuditService audit) {
        this.venues = venues;
        this.packages = packages;
        this.events = events;
        this.customers = customers;
        this.current = current;
        this.notifications = notifications;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> venues() {
        return venues.findAll().stream().map(this::venueView).toList();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> packages() {
        return packages.findByActiveTrueOrderByPackageNameAsc().stream().map(this::packageView).toList();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> list() {
        if (current.hasAny(Roles.EVENT_COORDINATOR, Roles.MANAGER, Roles.ADMINISTRATOR, Roles.FINANCE)) {
            return events.findAllDetailed().stream().map(this::toView).toList();
        }
        return events.findByCustomerCustomerIdOrderByEventStartDesc(current.customer().getCustomerId())
                .stream().map(this::toView).toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> get(Long id) {
        return toView(readable(id));
    }

    @Transactional
    public Map<String, Object> create(Requests.EventWrite request) {
        Customer customer = resolveCustomer(request.customerId());
        EventVenue venue = venues.findById(request.eventVenueId() == null ? -1 : request.eventVenueId())
                .orElseThrow(() -> new ResourceNotFoundException("That venue was not found."));
        EventPackage pack = request.eventPackageId() == null ? null : packages.findById(request.eventPackageId())
                .orElseThrow(() -> new ResourceNotFoundException("That package was not found."));
        validate(request.eventType(), request.eventStart(), request.eventEnd(), request.guestCount(), venue, pack, null, "Pending");
        EventBooking event = new EventBooking();
        event.setCustomer(customer);
        event.setVenue(venue);
        event.setEventPackage(pack);
        event.setEventType(request.eventType());
        event.setEventStart(request.eventStart());
        event.setEventEnd(request.eventEnd());
        event.setGuestCount(request.guestCount());
        event.setRequestedServices(blank(request.requestedServices()));
        event.setEstimatedAmount(pack == null ? venue.getBasePrice() : pack.getPrice());
        event.setStatus("Pending");
        events.save(event);
        notifications.notify(customer.getUser(), "EventUpdate", "Event request received",
                venue.getVenueName() + " is requested for " + request.eventStart() + ".");
        notifications.notifyRole(Roles.EVENT_COORDINATOR, "EventUpdate", "New event request",
                customer.getUser().getFullName() + " requested " + venue.getVenueName() + ".");
        notifications.notifyDesk("EventUpdate", "New event request",
                customer.getUser().getFullName() + " requested " + venue.getVenueName() + ".");
        audit.record(current.account(), "CREATE", "EventBooking", event.getEventBookingId(), event.getStatus());
        return toView(event);
    }

    @Transactional
    public Map<String, Object> update(Long id, Requests.EventUpdate request) {
        EventBooking event = readable(id);
        boolean staff = current.hasAny(Roles.EVENT_COORDINATOR, Roles.MANAGER, Roles.ADMINISTRATOR);
        if (!staff && !event.getCustomer().getUser().getUserId().equals(current.account().getUserId())) {
            throw new ForbiddenException("You can only change your own event requests.");
        }
        if (!staff && !"Pending".equals(event.getStatus())) {
            throw new BookingConflictException("This event request can no longer be changed.");
        }
        if (request.eventStart() != null) {
            event.setEventStart(request.eventStart());
        }
        if (request.eventEnd() != null) {
            event.setEventEnd(request.eventEnd());
        }
        if (request.guestCount() != null) {
            event.setGuestCount(request.guestCount());
        }
        if (request.requestedServices() != null) {
            event.setRequestedServices(blank(request.requestedServices()));
        }
        if (request.notes() != null && staff) {
            event.setNotes(blank(request.notes()));
        }
        if (request.estimatedAmount() != null && staff) {
            String money = SriLankaRules.moneyError(request.estimatedAmount(), true);
            if (!money.isEmpty()) {
                throw new ValidationException(money, Map.of("estimatedAmount", money));
            }
            event.setEstimatedAmount(request.estimatedAmount());
        }
        String next = request.status() == null || request.status().isBlank() ? event.getStatus() : request.status();
        if (!staff && request.status() != null && !"Cancelled".equals(request.status()) && !"Pending".equals(request.status())) {
            throw new ForbiddenException("Only the event desk can change that status.");
        }
        validate(event.getEventType(), event.getEventStart(), event.getEventEnd(), event.getGuestCount(),
                event.getVenue(), event.getEventPackage(), event.getEventBookingId(), next);
        if ("Cancelled".equals(next) || "Rejected".equals(next)) {
            event.setCancellationReason(blank(request.cancellationReason()));
            event.setCancelledAt(SriLankaRules.now());
        }
        event.setStatus(next);
        events.save(event);
        notifications.notify(event.getCustomer().getUser(), "EventUpdate", "Event update",
                event.getVenue().getVenueName() + " is now " + event.getStatus() + ".");
        audit.record(current.account(), "UPDATE", "EventBooking", event.getEventBookingId(), event.getStatus());
        return toView(event);
    }

    private void validate(
            String type, java.time.LocalDateTime start, java.time.LocalDateTime end, Integer guests,
            EventVenue venue, EventPackage pack, Long eventId, String status) {
        Map<String, String> errors = SriLankaRules.errors();
        if (type == null || !TYPES.contains(type)) {
            errors.put("eventType", "Choose Wedding, Banquet, Meeting, or Other.");
        }
        if (start == null || end == null) {
            errors.put("eventStart", "Choose a start and an end.");
        } else if (!end.isAfter(start)) {
            errors.put("eventEnd", "The event must end after it starts.");
        } else if (!start.isAfter(SriLankaRules.now()) && "Pending".equals(status)) {
            errors.put("eventStart", "The event must start after the current time in Sri Lanka.");
        }
        if (guests == null || guests < 1) {
            errors.put("guestCount", "Enter the number of guests.");
        } else if (guests > venue.getCapacity()) {
            errors.put("guestCount", "This venue holds " + venue.getCapacity() + " guests.");
        }
        if (!STATUSES.contains(status)) {
            errors.put("status", "That event status is not used.");
        }
        if (pack != null && pack.getVenue() != null && !pack.getVenue().getEventVenueId().equals(venue.getEventVenueId())) {
            errors.put("eventPackageId", "That package belongs to a different venue.");
        }
        if (("Pending".equals(status) || "Approved".equals(status) || "Confirmed".equals(status))
                && ("Maintenance".equals(venue.getStatus()) || "Unavailable".equals(venue.getStatus()))) {
            errors.put("eventVenueId", "Venue is not available for events");
        }
        SriLankaRules.reject(errors);
        if (HOLDING.contains(status)) {
            long ignore = eventId == null ? -1L : eventId;
            if (events.countOverlaps(venue.getEventVenueId(), ignore, start, end) > 0) {
                throw new BookingConflictException("Venue has an overlapping confirmed event");
            }
        }
    }

    private Customer resolveCustomer(Long customerId) {
        if (current.hasAny(Roles.EVENT_COORDINATOR, Roles.RECEPTION, Roles.MANAGER, Roles.ADMINISTRATOR)) {
            if (customerId == null) {
                if (current.hasAny(Roles.CUSTOMER)) {
                    return current.customer();
                }
                throw new ValidationException("Choose the guest for this event.", Map.of("customerId", "Choose the guest for this event."));
            }
            return customers.findById(customerId).orElseThrow(() -> new ResourceNotFoundException("That guest was not found."));
        }
        return current.customer();
    }

    private EventBooking readable(Long id) {
        EventBooking event = events.findById(id).orElseThrow(() -> new ResourceNotFoundException("That event booking was not found."));
        if (current.hasAny(Roles.EVENT_COORDINATOR, Roles.FINANCE, Roles.MANAGER, Roles.ADMINISTRATOR)) {
            return event;
        }
        if (!event.getCustomer().getUser().getUserId().equals(current.account().getUserId())) {
            throw new ForbiddenException("You can only open your own event requests.");
        }
        return event;
    }

    private Map<String, Object> venueView(EventVenue venue) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("eventVenueId", venue.getEventVenueId());
        view.put("venueName", venue.getVenueName());
        view.put("description", venue.getDescription());
        view.put("capacity", venue.getCapacity());
        view.put("location", venue.getLocation());
        view.put("basePrice", venue.getBasePrice());
        view.put("status", venue.getStatus());
        view.put("imageUrl", venue.getImagePath() == null ? CatalogImages.venue(venue.getVenueName()) : venue.getImagePath());
        view.put("currency", "LKR");
        return view;
    }

    private Map<String, Object> packageView(EventPackage pack) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("eventPackageId", pack.getEventPackageId());
        view.put("eventVenueId", pack.getVenue() == null ? null : pack.getVenue().getEventVenueId());
        view.put("packageName", pack.getPackageName());
        view.put("description", pack.getDescription());
        view.put("price", pack.getPrice());
        view.put("currency", "LKR");
        return view;
    }

    private Map<String, Object> toView(EventBooking event) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("eventBookingId", event.getEventBookingId());
        view.put("customerId", event.getCustomer().getCustomerId());
        view.put("customerName", event.getCustomer().getUser().getFullName());
        view.put("eventVenueId", event.getVenue().getEventVenueId());
        view.put("venueName", event.getVenue().getVenueName());
        view.put("eventPackageId", event.getEventPackage() == null ? null : event.getEventPackage().getEventPackageId());
        view.put("packageName", event.getEventPackage() == null ? null : event.getEventPackage().getPackageName());
        view.put("eventType", event.getEventType());
        view.put("eventStart", event.getEventStart());
        view.put("eventEnd", event.getEventEnd());
        view.put("guestCount", event.getGuestCount());
        view.put("requestedServices", event.getRequestedServices());
        view.put("estimatedAmount", event.getEstimatedAmount());
        view.put("currency", "LKR");
        view.put("status", event.getStatus());
        if (current.hasAny(Roles.EVENT_COORDINATOR, Roles.RECEPTION, Roles.MANAGER, Roles.ADMINISTRATOR)) {
            view.put("notes", event.getNotes());
        }
        return view;
    }

    private static String blank(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
