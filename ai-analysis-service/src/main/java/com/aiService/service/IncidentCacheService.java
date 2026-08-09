package com.aiService.service;

import java.util.List;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.aiService.dto.IncidentSummaryResponse;
import com.aiService.entities.IncidentEntity;
import com.aiService.repository.IncidentRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class IncidentCacheService {

    private static final String INCIDENT_BY_ID_CACHE = "incidentById";
    private static final String INCIDENT_LIST_CACHE = "incidentList";

    private final IncidentRepository incidentRepository;

    @Cacheable(value = INCIDENT_LIST_CACHE, key = "#page + ':' + #size")
    public Page<IncidentSummaryResponse> list(int page, int size) {
        log.info("Loading incidents from DB for page={} size={}", page, size);
        size = Math.min(Math.max(size, 1), 100);
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return incidentRepository.findAll(pageable).map(this::toSummary);
    }

    @Cacheable(value = INCIDENT_BY_ID_CACHE, key = "#id")
    public IncidentEntity getById(String id) {
        log.info("Loading incident {} from DB", id);
        return incidentRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Incident not found: " + id));
    }

    @Cacheable(value = INCIDENT_BY_ID_CACHE, key = "#anomalyId")
    public IncidentEntity getByAnomalyId(String anomalyId) {
        log.info("Loading incident by anomalyId {} from DB", anomalyId);
        IncidentEntity result = incidentRepository.findByAnomalyId(anomalyId);
        if (result == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Incident not found for anomaly: " + anomalyId);
        }
        return result;
    }

    public IncidentEntity findByAnomalyId(String anomalyId) {
        return incidentRepository.findByAnomalyId(anomalyId);
    }

    @Transactional
    @CacheEvict(value = {INCIDENT_LIST_CACHE, INCIDENT_BY_ID_CACHE}, allEntries = true)
    public IncidentEntity save(IncidentEntity entity) {
        IncidentEntity saved = incidentRepository.save(entity);
        log.info("Evicted incident caches after write for incidentId={}", saved.getId());
        return saved;
    }

    private IncidentSummaryResponse toSummary(IncidentEntity e) {
        return IncidentSummaryResponse.builder()
                .id(e.getId())
                .anomalyId(e.getAnomalyId())
                .hypothesis(e.getHypothesis())
                .confidence(e.getConfidence())
                .affectedComponents(e.getAffectedComponents())
                .suggestedActions(e.getSuggestedActions())
                .createdAt(e.getCreatedAt())
                .build();
    }
}
