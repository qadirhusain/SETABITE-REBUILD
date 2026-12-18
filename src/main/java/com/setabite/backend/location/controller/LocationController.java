package com.setabite.backend.location.controller;

import com.setabite.backend.location.dto.LocationDtos.CityResponse;
import com.setabite.backend.location.service.CityService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/public")
@RequiredArgsConstructor
public class LocationController {

    private final CityService cityService;

    @GetMapping("/states")
    public List<String> states() {
        return cityService.states();
    }

    @GetMapping("/cities")
    public List<CityResponse> cities(@RequestParam String state) {
        return cityService.cities(state).stream().map(CityResponse::of).toList();
    }
}