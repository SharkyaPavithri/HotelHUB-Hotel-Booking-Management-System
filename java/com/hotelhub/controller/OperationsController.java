package com.hotelhub.controller;

import com.hotelhub.common.ApiResponse;
import com.hotelhub.dto.Requests;
import com.hotelhub.service.CatalogService;
import com.hotelhub.service.EventService;
import com.hotelhub.service.PaymentService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class OperationsController {

    private final EventService events;
    private final CatalogService catalog;
    private final PaymentService payments;

    public OperationsController(EventService events, CatalogService catalog, PaymentService payments) {
        this.events = events;
        this.catalog = catalog;
        this.payments = payments;
    }

    @GetMapping("/events/venues")
    public ApiResponse<?> venues() {
        return ApiResponse.ok(events.venues());
    }

    @GetMapping("/events/packages")
    public ApiResponse<?> packages() {
        return ApiResponse.ok(events.packages());
    }

    @GetMapping("/events")
    public ApiResponse<?> events() {
        return ApiResponse.ok(events.list());
    }

    @GetMapping("/events/{id}")
    public ApiResponse<Map<String, Object>> event(@PathVariable Long id) {
        return ApiResponse.ok(events.get(id));
    }

    @PostMapping("/events")
    public ApiResponse<Map<String, Object>> createEvent(@RequestBody Requests.EventWrite request) {
        return ApiResponse.ok("Event request submitted.", events.create(request));
    }

    @PutMapping("/events/{id}")
    public ApiResponse<Map<String, Object>> updateEvent(@PathVariable Long id, @RequestBody Requests.EventUpdate request) {
        return ApiResponse.ok("Event updated.", events.update(id, request));
    }

    @GetMapping("/services")
    public ApiResponse<?> services(@RequestParam(defaultValue = "false") boolean all) {
        return ApiResponse.ok(catalog.list(all));
    }

    @PostMapping("/services")
    public ApiResponse<Map<String, Object>> createService(@RequestBody Requests.ServiceWrite request) {
        return ApiResponse.ok("Service saved.", catalog.create(request));
    }

    @PutMapping("/services/{id}")
    public ApiResponse<Map<String, Object>> updateService(@PathVariable Long id, @RequestBody Requests.ServiceWrite request) {
        return ApiResponse.ok("Service updated.", catalog.update(id, request));
    }

    @GetMapping("/service-requests")
    public ApiResponse<?> serviceRequests() {
        return ApiResponse.ok(catalog.requests());
    }

    @PostMapping("/service-requests")
    public ApiResponse<Map<String, Object>> requestService(@RequestBody Requests.ServiceRequestWrite request) {
        return ApiResponse.ok("Service request submitted.", catalog.request(request));
    }

    @PutMapping("/service-requests/{id}")
    public ApiResponse<Map<String, Object>> updateRequest(@PathVariable Long id, @RequestBody Requests.ServiceRequestStatus request) {
        return ApiResponse.ok("Service request updated.", catalog.updateRequest(id, request.status()));
    }

    @PostMapping("/payments")
    public ApiResponse<Map<String, Object>> pay(@RequestBody Requests.PaymentWrite request) {
        return ApiResponse.ok("Payment recorded.", payments.record(request));
    }

    @GetMapping("/payments")
    public ApiResponse<?> payments() {
        return ApiResponse.ok(payments.list());
    }

    @GetMapping("/payments/balances")
    public ApiResponse<?> balances() {
        return ApiResponse.ok(payments.balances());
    }

    @GetMapping("/invoices")
    public ApiResponse<?> invoices() {
        return ApiResponse.ok(payments.listInvoices());
    }

    @PostMapping("/invoices")
    public ApiResponse<Map<String, Object>> invoice(@RequestBody Requests.InvoiceWrite request) {
        return ApiResponse.ok("Invoice issued.", payments.invoice(request));
    }

    @GetMapping("/invoices/{id}")
    public ApiResponse<Map<String, Object>> invoice(@PathVariable Long id) {
        return ApiResponse.ok(payments.invoice(id));
    }
}
