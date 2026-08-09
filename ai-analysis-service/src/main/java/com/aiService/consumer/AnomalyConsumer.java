package com.aiService.consumer;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import com.aiService.dto.AnomalyMessage;
import com.aiService.dto.ParsedIncident;
import com.aiService.entities.IncidentEntity;
import com.aiService.publisher.AiResultPublisher;
import com.aiService.repository.AnomalyRepository;
import com.aiService.service.IncidentCacheService;
import com.aiService.service.IncidentMemoryService;
import com.aiService.claude.ResponseParser;
import com.aiService.llm.LlmClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import lombok.extern.slf4j.Slf4j;
import java.util.LinkedHashSet;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor

public class AnomalyConsumer {

    private final LlmClient llmClient;
    private final ResponseParser responseParser;
    private final IncidentCacheService incidentCacheService;
    private final IncidentMemoryService incidentMemoryService;
    private final AnomalyRepository anomalyRepository;
    private final AiResultPublisher aiResultPublisher;

    @KafkaListener(topics = "anomalies", groupId = "ai-group", containerFactory = "anomalyKafkaListenerContainerFactory")
    public void consume(ConsumerRecord<String, AnomalyMessage> record, Acknowledgment ack) {
        // consume , acknowledge the message, retrys
        try {
            AnomalyMessage anomalyMessage = record.value();
            runAnalysis(anomalyMessage);
            // For Phase 4: always advance the offset once we attempted processing.
            // Dispatch failures are recorded in DB / logs instead of re-processing forever.
            ack.acknowledge();
        } catch (Exception e) {
            log.error("Error consuming anomaly message", e);
            // do not acknowledge the message
        }
    }

    private void runAnalysis(AnomalyMessage anomaly) {
        IncidentEntity existing = incidentCacheService.findByAnomalyId(anomaly.getAnomalyId());
        if (existing != null) {
            anomalyRepository.updateStatus(anomaly.getAnomalyId(), "RESOLVED");
            aiResultPublisher.publish(anomaly, existing, toParsed(existing));
            log.info("Re-published existing incident for duplicate anomalyId={}", anomaly.getAnomalyId());
            return;
        }

        IncidentMemoryService.Retrieval retrieval = incidentMemoryService.retrieve(anomaly);
        String prompt = buildPrompt(anomaly, retrieval.context());

        anomalyRepository.updateStatus(anomaly.getAnomalyId(), "ANALYZING");

        // how can i handle multiple consumption of same anomaly

        String raw = llmClient.analyze(prompt);
        ParsedIncident parsed = responseParser.parse(raw);
        if (parsed.isParseSuccess()) {
            LinkedHashSet<String> similarIds = new LinkedHashSet<>(retrieval.incidentIds());
            if (parsed.getSimilarIncidentIds() != null) {
                similarIds.addAll(parsed.getSimilarIncidentIds());
            }
            parsed.setSimilarIncidentIds(List.copyOf(similarIds));
        }

        if (!parsed.isParseSuccess()) {
            // save failed analysis for debugging
            // update anomaly status to AI_PARSE_FAILED or ANALYSIS_FAILED
            // do not publish normal ai-results
            IncidentEntity entity = new IncidentEntity();
            entity.setAnomalyId(anomaly.getAnomalyId());
            entity.setHypothesis(parsed.getHypothesis());
            entity.setConfidence(parsed.getConfidence());
            entity.setAffectedComponents(parsed.getAffectedComponents());
            entity.setSuggestedActions(parsed.getSuggestedActions());
            entity.setSimilarIncidentIds(parsed.getSimilarIncidentIds());
            entity.setRawPrompt(prompt);
            entity.setRawResponse(raw);
            entity.setTokensUsed(0);
            entity.setModelVersion(llmClient.modelLabel());

            incidentCacheService.save(entity);

            // OPEN is part of the shared schema and makes the failed analysis retryable/visible.
            anomalyRepository.updateStatus(anomaly.getAnomalyId(), "OPEN");
            return;
        }
        IncidentEntity entity = new IncidentEntity();
        entity.setAnomalyId(anomaly.getAnomalyId());
        entity.setHypothesis(parsed.getHypothesis());
        entity.setConfidence(parsed.getConfidence());
        entity.setAffectedComponents(parsed.getAffectedComponents());
        entity.setSuggestedActions(parsed.getSuggestedActions());
        entity.setSimilarIncidentIds(parsed.getSimilarIncidentIds());
        entity.setRawPrompt(prompt);
        entity.setRawResponse(raw);
        entity.setTokensUsed(0);
        entity.setModelVersion(llmClient.modelLabel());

        IncidentEntity saved = incidentCacheService.save(entity);

        anomalyRepository.updateStatus(anomaly.getAnomalyId(), "RESOLVED");

        aiResultPublisher.publish(anomaly, saved, parsed);

        log.info("AI incident saved: incidentId={} anomalyId={} serviceId={}",
                saved.getId(), anomaly.getAnomalyId(), anomaly.getServiceId());
    }

    private String buildPrompt(AnomalyMessage a, String ragContext) {
        return """
                You are an expert Site Reliability Engineer analyzing a production anomaly.

                === ANOMALY REPORT ===
                Service: %s
                Detected At: %s
                Severity: %s
                Z-Score: %.2f (baseline mean: %.1f errors/min, current: %d errors/min)
                Window: %s to %s

                === RETRIEVED HISTORICAL CONTEXT ===
                %s

                Respond ONLY with a valid JSON object using this exact shape:
                {"hypothesis":"...","confidence":0.0,"affected_components":[],"suggested_actions":[],"similar_incident_ids":[]}
                Use only retrieved incidentId values in similar_incident_ids. No markdown fences.
                """.formatted(
                a.getServiceId(),
                a.getDetectedAt(),
                a.getSeverity(),
                a.getZScore(),
                a.getBaselineMean(),
                a.getErrorCount(),
                a.getWindowStart(),
                a.getWindowEnd(),
                ragContext);
    }

    private ParsedIncident toParsed(IncidentEntity incident) {
        return ParsedIncident.builder()
                .hypothesis(incident.getHypothesis())
                .confidence(incident.getConfidence())
                .affectedComponents(incident.getAffectedComponents())
                .suggestedActions(incident.getSuggestedActions())
                .similarIncidentIds(incident.getSimilarIncidentIds())
                .parseSuccess(true)
                .build();
    }
}
