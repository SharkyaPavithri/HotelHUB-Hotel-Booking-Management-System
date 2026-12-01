package com.hotelhub.service;

import com.hotelhub.model.AuditLog;
import com.hotelhub.model.UserAccount;
import com.hotelhub.repository.AuditLogRepository;
import com.hotelhub.repository.UserAccountRepository;
import org.springframework.stereotype.Service;

@Service
public class AuditService {

    private final AuditLogRepository logs;
    private final UserAccountRepository users;

    public AuditService(AuditLogRepository logs, UserAccountRepository users) {
        this.logs = logs;
        this.users = users;
    }

    public void record(UserAccount actor, String action, String entity, Long entityId, String details) {
        AuditLog log = new AuditLog();
        if (actor != null && actor.getUserId() != null) {
            log.setUser(users.getReferenceById(actor.getUserId()));
        }
        log.setAction(action);
        log.setEntityName(entity);
        log.setEntityId(entityId);
        log.setDetails(details);
        logs.save(log);
    }
}
