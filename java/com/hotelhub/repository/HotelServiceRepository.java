package com.hotelhub.repository;

import com.hotelhub.model.HotelService;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HotelServiceRepository extends JpaRepository<HotelService, Long> {
    List<HotelService> findByAvailableTrueOrderByServiceNameAsc();
}
