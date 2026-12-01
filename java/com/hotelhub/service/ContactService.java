package com.hotelhub.service;

import com.hotelhub.common.Roles;
import com.hotelhub.exception.ResourceNotFoundException;
import com.hotelhub.model.ContactMessage;
import com.hotelhub.model.UserAccount;
import com.hotelhub.repository.ContactMessageRepository;
import com.hotelhub.security.CurrentUser;
import com.hotelhub.util.SriLankaRules;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class ContactService {

    private static final Set<String> TOPICS = Set.of(
            "Room reservation", "Event or wedding", "Payment or invoice", "Something else");

    private final ContactMessageRepository messages;
    private final CurrentUser current;
    private final NotificationService notifications;
    private final AuditService audit;

    public ContactService(
            ContactMessageRepository messages,
            CurrentUser current,
            NotificationService notifications,
            AuditService audit) {
        this.messages = messages;
        this.current = current;
        this.notifications = notifications;
        this.audit = audit;
    }

    @Transactional
    public Map<String, Object> submit(String name, String email, String topic, String body) {
        Map<String, String> errors = SriLankaRules.errors();
        SriLankaRules.put(errors, "name", SriLankaRules.nameError(name));
        SriLankaRules.put(errors, "email", SriLankaRules.emailError(email));
        if (topic == null || !TOPICS.contains(topic.trim())) {
            errors.put("topic", "Choose a topic.");
        }
        String text = SriLankaRules.plainText(body, 2000);
        if (text.length() < 10) {
            errors.put("message", "Write a message of at least 10 characters.");
        }
        SriLankaRules.reject(errors);

        ContactMessage row = new ContactMessage();
        row.setFullName(name.trim().replaceAll("\\s+", " "));
        row.setEmail(email.trim().toLowerCase());
        row.setTopic(topic.trim());
        row.setBody(text);
        row.setStatus("New");
        UserAccount signedIn = current.optionalAccount();
        if (signedIn != null) {
            row.setUser(signedIn);
        }
        ContactMessage saved = messages.save(row);
        notifications.notifyDesk("Contact", "Desk message",
                saved.getFullName() + " wrote about " + saved.getTopic() + ".");
        audit.record(saved.getUser(), "CREATE", "ContactMessage", saved.getMessageId(), saved.getTopic());
        return view(saved);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> list() {
        current.requireAny(Roles.RECEPTION, Roles.MANAGER, Roles.ADMINISTRATOR);
        return messages.findAllByOrderByCreatedAtDesc().stream().map(this::view).toList();
    }

    @Transactional
    public Map<String, Object> markRead(Long id) {
        current.requireAny(Roles.RECEPTION, Roles.MANAGER, Roles.ADMINISTRATOR);
        ContactMessage row = messages.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("That message was not found."));
        if ("New".equals(row.getStatus())) {
            row.setStatus("Read");
            messages.save(row);
        }
        return view(row);
    }

    private Map<String, Object> view(ContactMessage row) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("messageId", row.getMessageId());
        body.put("fullName", row.getFullName());
        body.put("email", row.getEmail());
        body.put("topic", row.getTopic());
        body.put("message", row.getBody());
        body.put("status", row.getStatus());
        body.put("createdAt", row.getCreatedAt());
        return body;
    }
}
