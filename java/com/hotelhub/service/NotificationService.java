package com.hotelhub.service;

import com.hotelhub.common.Roles;
import com.hotelhub.model.Notification;
import com.hotelhub.model.UserAccount;
import com.hotelhub.repository.NotificationRepository;
import com.hotelhub.repository.UserAccountRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class NotificationService {

    private final NotificationRepository notifications;
    private final UserAccountRepository users;

    public NotificationService(NotificationRepository notifications, UserAccountRepository users) {
        this.notifications = notifications;
        this.users = users;
    }

    public void notify(UserAccount user, String type, String title, String message) {
        if (user == null) {
            return;
        }
        if (notifications.existsByUserUserIdAndTitleAndMessageAndCreatedAtAfter(
                user.getUserId(), title, message, java.time.LocalDateTime.now().minusMinutes(5))) {
            return;
        }
        Notification note = new Notification();
        note.setUser(users.getReferenceById(user.getUserId()));
        note.setNotificationType(type);
        note.setTitle(title);
        note.setMessage(message);
        notifications.save(note);
    }

    public void notifyRole(String roleName, String type, String title, String message) {
        for (UserAccount user : users.findByRoleRoleNameOrderByFullNameAsc(roleName)) {
            if ("Active".equals(user.getAccountStatus())) {
                notify(user, type, title, message);
            }
        }
    }

    public void notifyDesk(String type, String title, String message) {
        notifyRole(Roles.RECEPTION, type, title, message);
        notifyRole(Roles.ADMINISTRATOR, type, title, message);
    }

    @Transactional(readOnly = true)
    public List<Notification> mine(Long userId) {
        return notifications.findByUserUserIdOrderByCreatedAtDesc(userId);
    }

    @Transactional
    public Notification markRead(Long id, Long userId) {
        Notification note = require(id, userId);
        note.setRead(true);
        return notifications.save(note);
    }

    @Transactional(readOnly = true)
    public Notification require(Long id, Long userId) {
        Notification note = notifications.findById(id).orElseThrow(() ->
                new com.hotelhub.exception.ResourceNotFoundException("That notification was not found."));
        if (!note.getUser().getUserId().equals(userId)) {
            throw new com.hotelhub.exception.ForbiddenException("You can only open your own notifications.");
        }
        return note;
    }
}
