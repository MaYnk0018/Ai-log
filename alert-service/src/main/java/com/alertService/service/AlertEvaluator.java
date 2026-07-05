package com.alertService.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;

import com.alertService.dto.AiResultMessage;
import com.alertService.entity.AlertRule;
import com.alertService.entity.Severity;
import com.alertService.repository.AlertEventRepository;
import com.alertService.repository.AlertRuleRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AlertEvaluator {

    private final AlertRuleRepository alertRuleRepository;
    private final AlertEventRepository alertEventRepository;

    public List<MatchedAlert> evaluate(AiResultMessage msg) {
        List<AlertRule> rules = alertRuleRepository.findActiveRulesForService(msg.getServiceId());

        return rules.stream()
                .filter(rule -> matchesSeverity(rule, msg.getSeverity()))
                .filter(rule -> matchesErrorCount(rule, msg.getErrorCount()))
                .filter(rule -> !isRecentlyFired(rule.getId(), msg.getServiceId()))
                .map(rule -> new MatchedAlert(rule, msg))
                .toList();
    }

    private boolean matchesSeverity(AlertRule rule, String anomalySeverity) {
        Severity s = Severity.valueOf(anomalySeverity);
        return severityRank(s) >= severityRank(rule.getSeverity());
    }

    private boolean matchesErrorCount(AlertRule rule, int errorCount) {
        return errorCount >= rule.getThresholdCount();
    }

    private boolean isRecentlyFired(String ruleId, String serviceId) {
        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(5);
        return alertEventRepository.countRecentFirings(ruleId, serviceId, cutoff) > 0;
    }

    private int severityRank(Severity s) {
        return switch (s) {
            case LOW -> 1;
            case MEDIUM -> 2;
            case HIGH -> 3;
            case CRITICAL -> 4;
        };
    }
}

