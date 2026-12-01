package com.hotelhub.service;

import com.hotelhub.common.Roles;
import com.hotelhub.dto.Requests;
import com.hotelhub.exception.ForbiddenException;
import com.hotelhub.exception.ResourceNotFoundException;
import com.hotelhub.exception.ValidationException;
import com.hotelhub.model.Booking;
import com.hotelhub.model.EventBooking;
import com.hotelhub.model.HotelService;
import com.hotelhub.model.ServiceRequest;
import com.hotelhub.repository.BookingRepository;
import com.hotelhub.repository.EventBookingRepository;
import com.hotelhub.repository.HotelServiceRepository;
import com.hotelhub.repository.ServiceRequestRepository;
import com.hotelhub.security.CurrentUser;
import com.hotelhub.util.SriLankaRules;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class CatalogService {

    private static final Set<String> REQUEST_STATUS = Set.of("Pending", "In Progress", "Completed", "Cancelled");

    private final HotelServiceRepository services;
    private final ServiceRequestRepository requests;
    private final BookingRepository bookings;
    private final EventBookingRepository events;
    private final CurrentUser current;
    private final NotificationService notifications;
    private final AuditService audit;

    public CatalogService(
            HotelServiceRepository services,
            ServiceRequestRepository requests,
            BookingRepository bookings,
            EventBookingRepository events,
            CurrentUser current,
            NotificationService notifications,
            AuditService audit) {
        this.services = services;
        this.requests = requests;
        this.bookings = bookings;
        this.events = events;
        this.current = current;
        this.notifications = notifications;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> list(boolean includeHidden) {
        List<HotelService> rows = includeHidden && current.hasAny(Roles.ADMINISTRATOR, Roles.MANAGER)
                ? services.findAll()
                : services.findByAvailableTrueOrderByServiceNameAsc();
        return rows.stream().map(this::serviceView).toList();
    }

    @Transactional
    public Map<String, Object> create(Requests.ServiceWrite request) {
        current.requireAny(Roles.ADMINISTRATOR);
        return serviceView(save(new HotelService(), request));
    }

    @Transactional
    public Map<String, Object> update(Long id, Requests.ServiceWrite request) {
        current.requireAny(Roles.ADMINISTRATOR);
        HotelService service = services.findById(id).orElseThrow(() -> new ResourceNotFoundException("That service was not found."));
        return serviceView(save(service, request));
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> requests() {
        if (current.hasAny(Roles.RECEPTION, Roles.EVENT_COORDINATOR, Roles.MANAGER, Roles.ADMINISTRATOR)) {
            return requests.findAllDetailed().stream().map(this::requestView).toList();
        }
        return requests.findMine(current.customer().getCustomerId()).stream().map(this::requestView).toList();
    }

    @Transactional
    public Map<String, Object> request(Requests.ServiceRequestWrite body) {
        if (body.serviceId() == null) {
            throw new ValidationException("Choose a service.", Map.of("serviceId", "Choose a service."));
        }
        boolean hasBooking = body.bookingId() != null;
        boolean hasEvent = body.eventBookingId() != null;
        if (hasBooking == hasEvent) {
            throw new ValidationException("Attach the request to one booking or one event.",
                    Map.of("bookingId", "Attach the request to one booking or one event."));
        }
        int quantity = body.quantity() == null ? 1 : body.quantity();
        if (quantity < 1 || quantity > 20) {
            throw new ValidationException("Quantity must be from 1 to 20.", Map.of("quantity", "Quantity must be from 1 to 20."));
        }
        HotelService service = services.findById(body.serviceId())
                .orElseThrow(() -> new ResourceNotFoundException("That service was not found."));
        if (!service.isAvailable()) {
            throw new ValidationException("That service is not available.", Map.of("serviceId", "That service is not available."));
        }
        ServiceRequest row = new ServiceRequest();
        row.setService(service);
        row.setQuantity(quantity);
        row.setUnitPrice(service.getPrice());
        row.setRequestNotes(body.requestNotes());
        row.setStatus("Pending");
        if (hasBooking) {
            Booking booking = bookings.findById(body.bookingId())
                    .orElseThrow(() -> new ResourceNotFoundException("That booking was not found."));
            assertOwns(booking.getCustomer().getUser().getUserId());
            row.setBooking(booking);
        } else {
            EventBooking event = events.findById(body.eventBookingId())
                    .orElseThrow(() -> new ResourceNotFoundException("That event booking was not found."));
            assertOwns(event.getCustomer().getUser().getUserId());
            row.setEventBooking(event);
        }
        requests.save(row);
        notifications.notifyDesk("ServiceUpdate", "New service request",
                service.getServiceName() + " x" + quantity);
        audit.record(current.account(), "CREATE", "ServiceRequest", row.getServiceRequestId(), service.getServiceName());
        return requestView(row);
    }

    @Transactional
    public Map<String, Object> updateRequest(Long id, String status) {
        current.requireAny(Roles.RECEPTION, Roles.EVENT_COORDINATOR, Roles.MANAGER, Roles.ADMINISTRATOR);
        if (status == null || !REQUEST_STATUS.contains(status)) {
            throw new ValidationException("Choose a request status.", Map.of("status", "Choose Pending, In Progress, Completed, or Cancelled."));
        }
        ServiceRequest row = requests.findById(id).orElseThrow(() -> new ResourceNotFoundException("That service request was not found."));
        row.setStatus(status);
        requests.save(row);
        var owner = row.getBooking() != null ? row.getBooking().getCustomer().getUser() : row.getEventBooking().getCustomer().getUser();
        notifications.notify(owner, "ServiceUpdate", "Service request updated", row.getService().getServiceName() + " is " + status + ".");
        audit.record(current.account(), "STATUS", "ServiceRequest", row.getServiceRequestId(), status);
        return requestView(row);
    }

    private void assertOwns(Long userId) {
        if (current.hasAny(Roles.RECEPTION, Roles.EVENT_COORDINATOR, Roles.MANAGER, Roles.ADMINISTRATOR)) {
            return;
        }
        if (!current.account().getUserId().equals(userId)) {
            throw new ForbiddenException("You can only add services to your own booking.");
        }
    }

    private HotelService save(HotelService service, Requests.ServiceWrite request) {
        Map<String, String> errors = SriLankaRules.errors();
        if (request.serviceName() == null || request.serviceName().isBlank()) {
            errors.put("serviceName", "Enter the service name.");
        }
        String money = SriLankaRules.moneyError(request.price(), false);
        if (!money.isEmpty()) {
            errors.put("price", money);
        }
        SriLankaRules.reject(errors);
        service.setServiceName(request.serviceName().trim());
        service.setDescription(request.description());
        service.setPrice(request.price());
        service.setAvailable(request.available() == null || request.available());
        services.save(service);
        audit.record(current.account(), "SAVE", "Service", service.getServiceId(), service.getServiceName());
        return service;
    }

    private Map<String, Object> serviceView(HotelService service) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("serviceId", service.getServiceId());
        view.put("serviceName", service.getServiceName());
        view.put("description", service.getDescription());
        view.put("price", service.getPrice());
        view.put("available", service.isAvailable());
        view.put("currency", "LKR");
        return view;
    }

    private Map<String, Object> requestView(ServiceRequest row) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("serviceRequestId", row.getServiceRequestId());
        view.put("serviceId", row.getService().getServiceId());
        view.put("serviceName", row.getService().getServiceName());
        view.put("bookingId", row.getBooking() == null ? null : row.getBooking().getBookingId());
        view.put("eventBookingId", row.getEventBooking() == null ? null : row.getEventBooking().getEventBookingId());
        view.put("quantity", row.getQuantity());
        view.put("unitPrice", row.getUnitPrice());
        view.put("lineTotal", row.getLineTotal() == null ? row.getUnitPrice().multiply(java.math.BigDecimal.valueOf(row.getQuantity())) : row.getLineTotal());
        view.put("requestNotes", row.getRequestNotes());
        view.put("status", row.getStatus());
        view.put("currency", "LKR");
        return view;
    }
}
