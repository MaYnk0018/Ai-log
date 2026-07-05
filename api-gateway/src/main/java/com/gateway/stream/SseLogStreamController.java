package com.gateway.stream;

import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.gateway.dto.StoredLogMessage;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Flux;

@RestController
@RequiredArgsConstructor
public class SseLogStreamController {

    private final StoredLogBroadcaster broadcaster;

    @GetMapping(value = "/api/stream/logs", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<StoredLogMessage>> streamLogs() {
        return broadcaster.flux()
                .map(log -> ServerSentEvent.<StoredLogMessage>builder()
                        .event("log")
                        .data(log)
                        .build());
    }
}

