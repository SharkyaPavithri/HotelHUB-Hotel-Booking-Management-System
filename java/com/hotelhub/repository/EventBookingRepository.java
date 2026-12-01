package com.hotelhub.repository;

import com.hotelhub.model.EventBooking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface EventBookingRepository extends JpaRepository<EventBooking, Long> {
    List<EventBooking> findByCustomerCustomerIdOrderByEventStartDesc(Long customerId);

    @Query("""
            select e from EventBooking e
            join fetch e.customer c
            join fetch c.user
            join fetch e.venue
            left join fetch e.eventPackage
            order by e.eventStart desc
            """)
    List<EventBooking> findAllDetailed();

    long countByStatus(String status);

    @Query(value = """
            SELECT COUNT(*) FROM ConfirmedEventSlot
            WHERE EventVenueID = :venueId
              AND EventBookingID <> :eventId
              AND EventStart < :eventEnd
              AND EventEnd > :eventStart
            """, nativeQuery = true)
    long countOverlaps(
            @Param("venueId") Long venueId,
            @Param("eventId") Long eventId,
            @Param("eventStart") LocalDateTime eventStart,
            @Param("eventEnd") LocalDateTime eventEnd);
}
