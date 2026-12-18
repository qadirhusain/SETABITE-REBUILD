package com.setabite.backend.plan.controller;

import com.setabite.backend.plan.repository.PlanRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/public/plans")
@RequiredArgsConstructor
public class PlanController {

    public record PlanResponse(UUID id, String name, long pricePaise, int videoCount, int viewsPerVideo,
                               boolean websiteIncluded, int validityDays, long perVideoCapPaise,
                               int maxPerInfluencer) {
    }

    private final PlanRepository plans;

    @GetMapping
    public List<PlanResponse> list() {
        return plans.findByActiveTrueOrderByPricePaiseAsc().stream()
                .map(p -> new PlanResponse(p.getId(), p.getName(), p.getPricePaise(), p.getVideoCount(),
                        p.getViewsPerVideo(), p.isWebsiteIncluded(), p.getValidityDays(),
                        p.getPerVideoCapPaise(), p.getMaxPerInfluencer())).toList();
    }
}