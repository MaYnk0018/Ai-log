package com.aiService.service;

import com.aiService.dto.AnomalyMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class IncidentMemoryService {

    private static final Pattern TOKEN_SPLIT = Pattern.compile("[^a-zA-Z0-9]+");
    private static final Set<String> STOP_WORDS = Set.of(
            "the", "and", "with", "from", "into", "over", "after", "before",
            "during", "when", "where", "that", "this", "for", "have", "has",
            "were", "was", "been", "will", "would", "could", "should", "about",
            "than", "then", "there", "their", "these", "those", "service", "error",
            "exception", "failed", "failure", "request", "response", "timeout"
    );

    private final JdbcTemplate jdbcTemplate;

    public Retrieval retrieve(AnomalyMessage anomaly) {
        List<String> keywords = extractKeywords(anomaly.getLogSample());
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT i.id, i.hypothesis, i.suggested_actions, a.log_sample,
                       a.service_id, a.severity, i.created_at
                FROM incidents i
                JOIN anomalies a ON a.id = i.anomaly_id
                ORDER BY i.created_at DESC
                LIMIT 50
                """
        );

        if (rows.isEmpty()) {
            log.debug("No historical incidents found for service={} so RAG context is empty.", anomaly.getServiceId());
            return Retrieval.empty();
        }

        List<HistoricalIncident> candidates = rows.stream()
                .map(this::toCandidate)
                .toList();

        List<HistoricalIncident> ranked = candidates.stream()
                .map(candidate -> candidate.withScore(
                        score(candidate, anomaly.getServiceId(), anomaly.getSeverity(), keywords)))
                .filter(candidate -> candidate.score() > 0)
                .sorted((left, right) -> Integer.compare(right.score(), left.score()))
                .limit(3)
                .toList();

        if (ranked.isEmpty()) {
            return Retrieval.empty();
        }

        String context = ranked.stream()
                .map(hi -> "- incidentId=%s severity=%s service=%s score=%s hypothesis=%s actions=%s"
                        .formatted(hi.id(), hi.severity(), hi.serviceId(), hi.score(), hi.hypothesis(), hi.suggestedActions()))
                .collect(Collectors.joining("\n"));
        return new Retrieval(context, ranked.stream().map(HistoricalIncident::id).toList());
    }

    private HistoricalIncident toCandidate(Map<String, Object> row) {
        return new HistoricalIncident(
                String.valueOf(row.get("id")),
                String.valueOf(row.get("service_id")),
                String.valueOf(row.get("severity")),
                String.valueOf(row.get("hypothesis")) + " " + String.valueOf(row.get("log_sample")),
                String.valueOf(row.get("suggested_actions")),
                0
        );
    }

    private int score(HistoricalIncident candidate, String serviceId, String severity, List<String> keywords) {
        int score = 0;
        if (candidate.serviceId() != null && candidate.serviceId().equalsIgnoreCase(serviceId)) {
            score += 4;
        }
        if (candidate.severity() != null && candidate.severity().equalsIgnoreCase(severity)) {
            score += 2;
        }

        Set<String> candidateTokens = tokenSet(candidate.hypothesis() + " " + candidate.suggestedActions());
        int overlap = 0;
        for (String keyword : keywords) {
            if (candidateTokens.contains(keyword)) {
                overlap++;
            }
        }
        score += overlap * 2;
        return score;
    }

    private List<String> extractKeywords(List<Map<String, Object>> logSample) {
        List<String> keywords = new ArrayList<>();
        if (logSample == null || logSample.isEmpty()) {
            return keywords;
        }

        for (Map<String, Object> entry : logSample) {
            Object message = entry.get("message");
            if (message == null) {
                continue;
            }
            tokenSet(String.valueOf(message)).stream()
                    .filter(token -> token.length() > 3)
                    .forEach(keywords::add);
        }
        return keywords.stream().distinct().toList();
    }

    private Set<String> tokenSet(String raw) {
        if (raw == null || raw.isBlank()) {
            return Set.of();
        }
        String normalized = raw.toLowerCase(Locale.ROOT);
        Set<String> tokens = new HashSet<>();
        for (String token : TOKEN_SPLIT.split(normalized)) {
            if (token.isBlank()) {
                continue;
            }
            if (STOP_WORDS.contains(token)) {
                continue;
            }
            tokens.add(token);
        }
        return tokens;
    }

    public record Retrieval(String context, List<String> incidentIds) {
        static Retrieval empty() {
            return new Retrieval("No similar past incidents were available for retrieval.", List.of());
        }
    }

    private record HistoricalIncident(String id, String serviceId, String severity, String hypothesis,
                                      String suggestedActions, int score) {
        HistoricalIncident withScore(int value) {
            return new HistoricalIncident(id, serviceId, severity, hypothesis, suggestedActions, value);
        }
    }
}
