package com.hotelhub.repository;

import com.hotelhub.model.Invoice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {
    Optional<Invoice> findByBookingBookingId(Long bookingId);
    Optional<Invoice> findByEventBookingEventBookingId(Long eventBookingId);
    Optional<Invoice> findTopByInvoiceNumberStartingWithOrderByInvoiceNumberDesc(String prefix);

    List<Invoice> findByBookingCustomerCustomerIdOrderByIssueDateDesc(Long customerId);

    List<Invoice> findByEventBookingCustomerCustomerIdOrderByIssueDateDesc(Long customerId);

    List<Invoice> findAllByOrderByIssueDateDesc();
}
