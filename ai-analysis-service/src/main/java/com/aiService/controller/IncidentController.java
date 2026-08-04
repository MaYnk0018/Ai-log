package com.aiService.controller;

import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.aiService.dto.IncidentSummaryResponse;
import com.aiService.entities.IncidentEntity;
import com.aiService.service.IncidentCacheService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/incidents")
@RequiredArgsConstructor
public class IncidentController {

    private final IncidentCacheService incidentCacheService;

    @GetMapping
    public Page<IncidentSummaryResponse> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return incidentCacheService.list(page, size);
    }

    @GetMapping("/{id}")
    public IncidentEntity getById(@PathVariable String id) {
        return incidentCacheService.getById(id);
    }

    @GetMapping("/by-anomaly/{anomalyId}")
    public IncidentEntity getByAnomalyId(@PathVariable String anomalyId) {
        return incidentCacheService.getByAnomalyId(anomalyId);
    }
}
