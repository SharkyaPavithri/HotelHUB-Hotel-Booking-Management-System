package com.hotelhub.repository;

import com.hotelhub.model.Notification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    List<Notification> findByUserUserIdOrderByCreatedAtDesc(Long userId);

    boolean existsByUserUserIdAndTitleAndMessageAndCreatedAtAfter(
            Long userId, String title, String message, LocalDateTime after);
}
