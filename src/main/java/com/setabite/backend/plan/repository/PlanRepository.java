package com.setabite.backend.plan.repository;

import com.setabite.backend.plan.entity.Plan;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface PlanRepository extends JpaRepository<Plan, UUID> {

    List<Plan> findByActiveTrueOrderByPricePaiseAsc();

    @Query("select coalesce(max(p.perVideoCapPaise), 0) from Plan p where p.active = true")
    long maxActiveCap();
}