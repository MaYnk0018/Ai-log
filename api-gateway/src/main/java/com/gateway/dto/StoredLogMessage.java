package com.gateway.dto;

import java.time.LocalDateTime;
import java.util.Map;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StoredLogMessage {
    private Long logDbId;
    private String serviceId;
    private String serviceName;
    private String level;
    private String message;
    private Map<String, Object> metadata;
    private LocalDateTime timestamp;
}

