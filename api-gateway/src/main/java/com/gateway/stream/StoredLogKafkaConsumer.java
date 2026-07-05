package com.gateway.stream;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

import com.gateway.dto.StoredLogMessage;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class StoredLogKafkaConsumer {

    private final StoredLogBroadcaster broadcaster;

    @KafkaListener(
            topics = "stored-logs",
            groupId = "stream-group",
            containerFactory = "storedLogKafkaListenerContainerFactory"
    )
    public void consume(StoredLogMessage msg, Acknowledgment ack) {
        try {
            broadcaster.broadcast(msg);
            ack.acknowledge();
        } catch (Exception e) {
            log.debug("Failed to broadcast stored-log: {}", e.getMessage());
        }
    }
}

