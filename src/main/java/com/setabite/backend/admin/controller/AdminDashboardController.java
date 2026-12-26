package com.setabite.backend.admin.controller;

import com.setabite.backend.admin.dto.AdminUserDtos.DashboardView;
import com.setabite.backend.admin.service.AdminDashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/dashboard")
@RequiredArgsConstructor
public class AdminDashboardController {

    private final AdminDashboardService service;

    @GetMapping
    public DashboardView get() {
        return service.get();
    }
}