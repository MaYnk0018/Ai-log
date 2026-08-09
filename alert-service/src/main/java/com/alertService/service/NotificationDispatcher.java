package com.alertService.service;

import java.time.LocalDateTime;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.alertService.dispatcher.EmailDispatcher;
import com.alertService.dispatcher.SlackDispatcher;
import com.alertService.dispatcher.WebhookDispatcher;
import com.alertService.dto.AiResultMessage;
import com.alertService.entity.AlertEvent;
import com.alertService.entity.AlertRule;
import com.alertService.repository.AlertEventRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationDispatcher {

    private final AlertEventRepository alertEventRepository;
    private final WebhookDispatcher webhookDispatcher;
    private final EmailDispatcher emailDispatcher;
    private final SlackDispatcher slackDispatcher;

    public void dispatch(AlertRule rule, AiResultMessage msg) {
        AlertEvent event = new AlertEvent();
        event.setRuleId(rule.getId());
        event.setAnomalyId(msg.getAnomalyId());
        event.setFiredAt(LocalDateTime.now());
        event.setPayload(buildPayload(rule, msg));
        event.setDelivered(false);
        event = alertEventRepository.save(event);

        try {
            switch (rule.getNotificationChannel()) {
                case WEBHOOK -> webhookDispatcher.send(rule.getNotificationTarget(), buildPayload(rule, msg));
                case EMAIL -> emailDispatcher.send(rule.getNotificationTarget(), buildPayload(rule, msg));
                case SLACK -> slackDispatcher.send(rule.getNotificationTarget(), buildPayload(rule, msg));
            }
            event.setDelivered(true);
            alertEventRepository.save(event);
        } catch (Exception e) {
            log.error("Alert dispatch failed: rule={} channel={} error={}",
                    rule.getId(), rule.getNotificationChannel(), e.getMessage());
        }
    }

    private Map<String, Object> buildPayload(AlertRule rule, AiResultMessage msg) {
        return Map.of(
                "anomalyId", msg.getAnomalyId(),
                "incidentId", msg.getIncidentId(),
                "serviceId", msg.getServiceId(),
                "severity", msg.getSeverity(),
                "zScore", msg.getZScore(),
                "hypothesis", msg.getHypothesis(),
                "suggestedActions", msg.getSuggestedActions(),
                "firedAt", LocalDateTime.now().toString()
        );
    }
}

