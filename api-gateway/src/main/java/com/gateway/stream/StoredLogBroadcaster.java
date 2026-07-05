package com.gateway.stream;

import com.gateway.dto.StoredLogMessage;

import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

@Slf4j
@Component
public class StoredLogBroadcaster {

    private final Sinks.Many<StoredLogMessage> sink =
            Sinks.many().multicast().onBackpressureBuffer();

    public void broadcast(StoredLogMessage msg) {
        Sinks.EmitResult res = sink.tryEmitNext(msg);
        if (res.isFailure()) {
            log.debug("SSE emit failed: {}", res);
        }
    }

    public Flux<StoredLogMessage> flux() {
        return sink.asFlux();
    }
}

