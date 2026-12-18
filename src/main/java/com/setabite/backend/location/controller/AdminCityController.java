package com.setabite.backend.location.controller;

import com.setabite.backend.location.dto.LocationDtos.ActiveRequest;
import com.setabite.backend.location.dto.LocationDtos.AddCityRequest;
import com.setabite.backend.location.dto.LocationDtos.CityResponse;
import com.setabite.backend.location.service.CityService;
import com.setabite.backend.security.AuthUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/admin/cities")
@RequiredArgsConstructor
public class AdminCityController {

    private final CityService cityService;

    @PostMapping
    public ResponseEntity<CityResponse> add(@AuthenticationPrincipal AuthUser admin,
                                            @Valid @RequestBody AddCityRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(CityResponse.of(cityService.add(admin.id(), request.state(), request.name())));
    }

    @PatchMapping("/{id}/active")
    public CityResponse setActive(@AuthenticationPrincipal AuthUser admin, @PathVariable UUID id,
                                  @Valid @RequestBody ActiveRequest request) {
        return CityResponse.of(cityService.setActive(admin.id(), id, request.active()));
    }
}