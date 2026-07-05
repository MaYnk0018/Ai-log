package com.alertService.entity;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "alert_events")
@Getter
@Setter
@NoArgsConstructor
public class AlertEvent {

    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "rule_id", nullable = false, length = 36)
    private String ruleId;

    @Column(name = "anomaly_id", length = 36)
    private String anomalyId;

    @Column(name = "fired_at", nullable = false)
    private LocalDateTime firedAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "JSON")
    private Map<String, Object> payload;

    @Column(nullable = false)
    private boolean delivered = false;

    @PrePersist
    private void prePersist() {
        if (this.id == null) this.id = UUID.randomUUID().toString();
        if (this.firedAt == null) this.firedAt = LocalDateTime.now();
    }
}

