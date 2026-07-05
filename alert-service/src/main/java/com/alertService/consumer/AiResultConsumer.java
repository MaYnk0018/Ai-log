package com.alertService.consumer;

import java.util.List;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

import com.alertService.dto.AiResultMessage;
import com.alertService.service.AlertEvaluator;
import com.alertService.service.MatchedAlert;
import com.alertService.service.NotificationDispatcher;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class AiResultConsumer {

    private final AlertEvaluator alertEvaluator;
    private final NotificationDispatcher notificationDispatcher;

    @KafkaListener(
            topics = "ai-results",
            groupId = "alert-group",
            containerFactory = "aiResultKafkaListenerContainerFactory"
    )
    public void consume(ConsumerRecord<String, AiResultMessage> record, Acknowledgment ack) {
        AiResultMessage msg = record.value();
        try {
            List<MatchedAlert> matched = alertEvaluator.evaluate(msg);
            matched.forEach(m -> notificationDispatcher.dispatch(m.getRule(), msg));
            ack.acknowledge();
        } catch (Exception e) {
            log.error("Alert processing failed anomalyId={}: {}", msg != null ? msg.getAnomalyId() : "unknown", e.getMessage(), e);
        }
    }
}

