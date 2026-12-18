package com.setabite.backend.location.repository;

import com.setabite.backend.location.entity.City;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CityRepository extends JpaRepository<City, UUID> {

    Optional<City> findByStateIgnoreCaseAndNameIgnoreCase(String state, String name);

    Optional<City> findFirstByStateIgnoreCase(String state);

    List<City> findByStateIgnoreCaseAndActiveTrueOrderByNameAsc(String state);

    @Query("select distinct c.state from City c where c.active = true order by c.state")
    List<String> findActiveStates();
}