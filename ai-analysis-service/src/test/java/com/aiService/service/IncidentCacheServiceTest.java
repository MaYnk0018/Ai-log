package com.aiService.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import com.aiService.dto.IncidentSummaryResponse;
import com.aiService.entities.IncidentEntity;
import com.aiService.repository.IncidentRepository;

@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = IncidentCacheServiceTest.TestCacheConfig.class)
class IncidentCacheServiceTest {

    @Autowired
    private IncidentCacheService incidentCacheService;

    @Autowired
    private IncidentRepository incidentRepository;

    @Autowired
    private CacheManager cacheManager;

    @BeforeEach
    void setUp() {
        cacheManager.getCache("incidentById").clear();
        cacheManager.getCache("incidentList").clear();
    }

    @Test
    void getByIdShouldUseRepositoryOnceWhenCacheMisses() {
        IncidentEntity entity = new IncidentEntity();
        entity.setId("inc-1");
        entity.setAnomalyId("an-1");
        entity.setHypothesis("db timeout");
        entity.setAffectedComponents(List.of("db"));
        entity.setSuggestedActions(List.of("restart db"));

        when(incidentRepository.findById("inc-1")).thenReturn(Optional.of(entity));

        IncidentEntity first = incidentCacheService.getById("inc-1");
        IncidentEntity second = incidentCacheService.getById("inc-1");

        verify(incidentRepository, times(1)).findById("inc-1");
        assertEquals("inc-1", first.getId());
        assertEquals("inc-1", second.getId());
    }

    @Test
    void listShouldReturnPaginatedSummaryFromRepository() {
        IncidentEntity entity = new IncidentEntity();
        entity.setId("inc-1");
        entity.setAnomalyId("an-1");
        entity.setHypothesis("db timeout");
        entity.setAffectedComponents(List.of("db"));
        entity.setSuggestedActions(List.of("restart db"));

        Page<IncidentEntity> page = new PageImpl<>(List.of(entity), PageRequest.of(0, 20), 1);
        when(incidentRepository.findAll(any(Pageable.class))).thenReturn(page);

        Page<IncidentSummaryResponse> result = incidentCacheService.list(0, 20);
        Page<IncidentSummaryResponse> cachedResult = incidentCacheService.list(0, 20);

        assertEquals(1, result.getTotalElements());
        assertEquals("inc-1", cachedResult.getContent().get(0).getId());
        verify(incidentRepository, times(1)).findAll(any(Pageable.class));
    }

    @Test
    void getByAnomalyIdShouldReturnMatchingIncident() {
        IncidentEntity entity = new IncidentEntity();
        entity.setId("inc-1");
        entity.setAnomalyId("an-1");
        entity.setHypothesis("db timeout");
        entity.setAffectedComponents(List.of("db"));
        entity.setSuggestedActions(List.of("restart db"));

        when(incidentRepository.findByAnomalyId("an-1")).thenReturn(entity);

        IncidentEntity result = incidentCacheService.getByAnomalyId("an-1");

        assertEquals("inc-1", result.getId());
        verify(incidentRepository, times(1)).findByAnomalyId("an-1");
    }

    @Configuration
    @EnableCaching
    static class TestCacheConfig {
        @Bean
        IncidentRepository incidentRepository() {
            return mock(IncidentRepository.class);
        }

        @Bean
        IncidentCacheService incidentCacheService(IncidentRepository incidentRepository) {
            return new IncidentCacheService(incidentRepository);
        }

        @Bean
        CacheManager cacheManager() {
            return new ConcurrentMapCacheManager("incidentById", "incidentList");
        }
    }
}
