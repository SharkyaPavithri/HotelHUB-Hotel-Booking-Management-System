package com.hotelhub.repository;

import com.hotelhub.model.HotelPolicy;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface HotelPolicyRepository extends JpaRepository<HotelPolicy, Long> {
    Optional<HotelPolicy> findByPolicyKey(String policyKey);
}
