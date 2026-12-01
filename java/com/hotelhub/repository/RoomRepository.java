package com.hotelhub.repository;

import com.hotelhub.model.Room;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface RoomRepository extends JpaRepository<Room, Long> {
    boolean existsByRoomNumber(String roomNumber);

    @Query("""
            select distinct r from Room r
            join fetch r.roomType
            left join fetch r.facilities
            where (:status is null or r.status = :status)
              and (:roomTypeId is null or r.roomType.roomTypeId = :roomTypeId)
              and (:guests is null or r.capacity >= :guests)
              and (:minPrice is null or r.pricePerNight >= :minPrice)
              and (:maxPrice is null or r.pricePerNight <= :maxPrice)
            order by r.pricePerNight, r.roomNumber
            """)
    List<Room> search(
            @Param("status") String status,
            @Param("roomTypeId") Long roomTypeId,
            @Param("guests") Integer guests,
            @Param("minPrice") BigDecimal minPrice,
            @Param("maxPrice") BigDecimal maxPrice);

    @Query(value = """
            SELECT r.RoomID
            FROM Room r
            WHERE r.Status IN ('Available', 'Occupied')
              AND (:guests IS NULL OR r.Capacity >= :guests)
              AND (:roomTypeId IS NULL OR r.RoomTypeID = :roomTypeId)
              AND (:minPrice IS NULL OR r.PricePerNight >= :minPrice)
              AND (:maxPrice IS NULL OR r.PricePerNight <= :maxPrice)
              AND NOT EXISTS (
                SELECT 1 FROM ConfirmedRoomStay s
                WHERE s.RoomID = r.RoomID
                  AND s.CheckInDate < :checkOut
                  AND s.CheckOutDate > :checkIn
              )
            ORDER BY r.PricePerNight, r.RoomNumber
            """, nativeQuery = true)
    List<Long> searchAvailableIds(
            @Param("checkIn") LocalDate checkIn,
            @Param("checkOut") LocalDate checkOut,
            @Param("guests") Integer guests,
            @Param("roomTypeId") Long roomTypeId,
            @Param("minPrice") BigDecimal minPrice,
            @Param("maxPrice") BigDecimal maxPrice);

    @Query(value = """
            SELECT COUNT(*) FROM ConfirmedRoomStay
            WHERE RoomID = :roomId
              AND BookingID <> :bookingId
              AND CheckInDate < :checkOut
              AND CheckOutDate > :checkIn
            """, nativeQuery = true)
    long countOverlaps(
            @Param("roomId") Long roomId,
            @Param("bookingId") Long bookingId,
            @Param("checkIn") LocalDate checkIn,
            @Param("checkOut") LocalDate checkOut);
}
