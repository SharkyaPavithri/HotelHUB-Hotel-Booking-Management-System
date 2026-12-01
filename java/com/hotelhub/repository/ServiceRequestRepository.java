package com.hotelhub.repository;

import com.hotelhub.model.ServiceRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ServiceRequestRepository extends JpaRepository<ServiceRequest, Long> {

    @Query("""
            select r from ServiceRequest r
            join fetch r.service
            left join fetch r.booking b
            left join fetch r.eventBooking e
            where b.customer.customerId = :customerId or e.customer.customerId = :customerId
            order by r.requestedAt desc
            """)
    List<ServiceRequest> findMine(@Param("customerId") Long customerId);

    @Query("""
            select r from ServiceRequest r
            join fetch r.service
            left join fetch r.booking
            left join fetch r.eventBooking
            order by r.requestedAt desc
            """)
    List<ServiceRequest> findAllDetailed();

    long countByStatus(String status);
}
