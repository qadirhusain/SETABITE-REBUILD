package com.setabite.backend.location.dto;

import com.setabite.backend.location.entity.City;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public final class LocationDtos {

    private LocationDtos() {
    }

    public record CityResponse(UUID id, String state, String name, boolean active) {
        public static CityResponse of(City c) {
            return new CityResponse(c.getId(), c.getState(), c.getName(), c.isActive());
        }
    }

    public record AddCityRequest(@NotBlank @Size(max = 100) String state,
                                 @NotBlank @Size(max = 100) String name) {
    }

    public record ActiveRequest(@NotNull Boolean active) {
    }
}