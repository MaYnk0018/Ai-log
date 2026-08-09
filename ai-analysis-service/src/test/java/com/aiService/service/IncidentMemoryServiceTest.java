package com.aiService.service;

import static org.assertj.core.api.Assertions.assertThat;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import com.aiService.dto.AnomalyMessage;

class IncidentMemoryServiceTest {
    @Test
    void ranksAndReturnsRelevantHistoricalIncidentIds() {
        JdbcTemplate jdbcTemplate = new JdbcTemplate() {
            @Override
            public List<Map<String, Object>> queryForList(String sql) {
                return List.of(
                        Map.of("id", "inc-db", "service_id", "payments", "severity", "HIGH",
                                "hypothesis", "database connection pool exhausted", "suggested_actions", "increase pool",
                                "log_sample", "connection timeout"),
                        Map.of("id", "inc-cache", "service_id", "catalog", "severity", "LOW",
                                "hypothesis", "cache miss", "suggested_actions", "warm cache", "log_sample", "cache"));
            }
        };
        AnomalyMessage anomaly = AnomalyMessage.builder().serviceId("payments").severity("HIGH")
                .logSample(List.of(Map.of("message", "database connection timeout"))).build();

        IncidentMemoryService.Retrieval retrieval = new IncidentMemoryService(jdbcTemplate).retrieve(anomaly);

        assertThat(retrieval.incidentIds()).containsExactly("inc-db");
        assertThat(retrieval.context()).contains("incidentId=inc-db", "score=").doesNotContain("score=0");
    }
}
