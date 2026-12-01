package com.hotelhub.repository;

import com.hotelhub.model.LoginAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;

public interface LoginAttemptRepository extends JpaRepository<LoginAttempt, Long> {
    long countByIdentityKeyAndSuccessFalseAndCreatedAtAfter(String identityKey, LocalDateTime after);
}
