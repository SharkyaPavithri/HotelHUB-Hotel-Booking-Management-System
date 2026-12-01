package com.hotelhub.repository;

import com.hotelhub.model.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    @Query("""
            select coalesce(sum(case
                when p.status = 'Completed' then p.amount
                when p.status = 'Refunded' then -p.amount
                else 0 end), 0)
            from Payment p
            where p.booking.bookingId = :bookingId
            """)
    BigDecimal bookingPaid(@Param("bookingId") Long bookingId);

    @Query("""
            select coalesce(sum(case
                when p.status = 'Completed' then p.amount
                when p.status = 'Refunded' then -p.amount
                else 0 end), 0)
            from Payment p
            where p.eventBooking.eventBookingId = :eventId
            """)
    BigDecimal eventPaid(@Param("eventId") Long eventId);

    List<Payment> findByBookingCustomerCustomerIdOrEventBookingCustomerCustomerIdOrderByPaymentDateDesc(
            Long customerId, Long sameCustomerId);

    List<Payment> findAllByOrderByPaymentDateDesc();

    @Query("""
            select coalesce(sum(case
                when p.status = 'Completed' then p.amount
                when p.status = 'Refunded' then -p.amount
                else 0 end), 0)
            from Payment p
            where p.paymentDate >= :from and p.paymentDate < :to
            """)
    BigDecimal collectedBetween(@Param("from") java.time.LocalDateTime from, @Param("to") java.time.LocalDateTime to);
}
