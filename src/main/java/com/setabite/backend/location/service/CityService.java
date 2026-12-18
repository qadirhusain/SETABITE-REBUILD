package com.setabite.backend.location.service;

import com.setabite.backend.audit.service.AuditService;
import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.location.entity.City;
import com.setabite.backend.location.repository.CityRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CityService {

    private final CityRepository cityRepository;
    private final AuditService audit;

    /** State + city server ki list mein (active) honi chahiye. Canonical spelling wala City wapas aata hai. */
    @Transactional(readOnly = true)
    public City requireActive(String state, String city) {
        return cityRepository.findByStateIgnoreCaseAndNameIgnoreCase(state.trim(), city.trim())
                .filter(City::isActive)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CITY",
                        "State aur city list se chuno"));
    }

    @Transactional(readOnly = true)
    public List<String> states() {
        return cityRepository.findActiveStates();
    }

    @Transactional(readOnly = true)
    public List<City> cities(String state) {
        return cityRepository.findByStateIgnoreCaseAndActiveTrueOrderByNameAsc(state.trim());
    }

    @Transactional
    public City add(UUID adminId, String state, String name) {
        City known = cityRepository.findFirstByStateIgnoreCase(state.trim())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "UNKNOWN_STATE",
                        "Yeh state list mein nahi hai"));
        if (cityRepository.findByStateIgnoreCaseAndNameIgnoreCase(known.getState(), name.trim()).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "CITY_EXISTS", "Yeh city pehle se list mein hai");
        }
        City city = new City();
        city.setState(known.getState());
        city.setName(name.trim());
        city = cityRepository.save(city);
        audit.log(adminId, "CITY_ADDED", "CITY", city.getId(), null, city.getState() + " / " + city.getName());
        return city;
    }

    @Transactional
    public City setActive(UUID adminId, UUID id, boolean active) {
        City city = cityRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "CITY_NOT_FOUND", "City nahi mili"));
        boolean before = city.isActive();
        city.setActive(active);
        audit.log(adminId, "CITY_ACTIVE_CHANGED", "CITY", city.getId(), "active=" + before, "active=" + active);
        return city;
    }
}
