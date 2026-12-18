package com.setabite.backend.audit.controller;

import com.setabite.backend.audit.service.AuditService;
import com.setabite.backend.audit.service.AuditService.AuditLogResponse;
import com.setabite.backend.common.dto.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/admin/audit-logs")
@RequiredArgsConstructor
public class AdminAuditController {

    private final AuditService service;

    @GetMapping
    public PageResponse<AuditLogResponse> list(@RequestParam(required = false) String entityType,
                                               @RequestParam(required = false) UUID entityId,
                                               @RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "50") int size) {
        return service.list(entityType, entityId, page, size);
    }
}