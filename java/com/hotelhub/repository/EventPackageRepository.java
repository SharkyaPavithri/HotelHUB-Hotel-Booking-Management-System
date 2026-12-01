package com.hotelhub.repository;

import com.hotelhub.model.EventPackage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EventPackageRepository extends JpaRepository<EventPackage, Long> {
    List<EventPackage> findByActiveTrueOrderByPackageNameAsc();
}
