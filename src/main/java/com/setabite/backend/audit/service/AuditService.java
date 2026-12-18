package com.setabite.backend.audit.service;

import com.setabite.backend.audit.entity.AuditLog;
import com.setabite.backend.audit.repository.AuditLogRepository;
import com.setabite.backend.common.dto.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuditService {

    public record AuditLogResponse(UUID id, UUID adminId, String action, String entityType, UUID entityId,
                                   String oldValue, String newValue, Instant createdAt) {
    }

    private final AuditLogRepository repository;

    /** Admin ke asli kaam ke SAATH usi transaction mein: kaam rollback ho toh log bhi nahi bachta. */
    @Transactional
    public void log(UUID adminId, String action, String entityType, UUID entityId,
                    String oldValue, String newValue) {
        AuditLog log = new AuditLog();
        log.setAdminId(adminId);
        log.setAction(action);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        log.setOldValue(cut(oldValue));
        log.setNewValue(cut(newValue));
        repository.save(log);
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> list(String entityType, UUID entityId, int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100),
                Sort.by("createdAt").descending());
        Page<AuditLog> result;
        if (entityType != null && !entityType.isBlank() && entityId != null) {
            result = repository.findByEntityTypeAndEntityId(entityType.trim().toUpperCase(), entityId, pageable);
        } else if (entityType != null && !entityType.isBlank()) {
            result = repository.findByEntityType(entityType.trim().toUpperCase(), pageable);
        } else {
            result = repository.findAll(pageable);
        }
        return PageResponse.of(result, result.getContent().stream()
                .map(a -> new AuditLogResponse(a.getId(), a.getAdminId(), a.getAction(), a.getEntityType(),
                        a.getEntityId(), a.getOldValue(), a.getNewValue(), a.getCreatedAt())).toList());
    }

    private String cut(String s) {
        return s != null && s.length() > 2000 ? s.substring(0, 2000) : s;
    }
}