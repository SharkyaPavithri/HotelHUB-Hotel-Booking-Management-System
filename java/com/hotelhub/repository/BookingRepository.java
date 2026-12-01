package com.hotelhub.repository;

import com.hotelhub.model.Booking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface BookingRepository extends JpaRepository<Booking, Long> {
    List<Booking> findByCustomerCustomerIdOrderByBookingDateDesc(Long customerId);

    @Query("""
            select b from Booking b
            join fetch b.customer c
            join fetch c.user
            join fetch b.room r
            join fetch r.roomType
            where b.customer.customerId = :customerId
            order by b.bookingDate desc
            """)
    List<Booking> findMine(@Param("customerId") Long customerId);

    @Query("""
            select b from Booking b
            join fetch b.customer c
            join fetch c.user
            join fetch b.room r
            join fetch r.roomType
            order by b.bookingDate desc
            """)
    List<Booking> findAllDetailed();

    long countByStatusAndCheckInDate(String status, LocalDate checkInDate);

    long countByStatus(String status);

    boolean existsByCustomerCustomerIdAndRoomRoomIdAndCheckInDateAndCheckOutDateAndStatus(
            Long customerId, Long roomId, LocalDate checkInDate, LocalDate checkOutDate, String status);
}
