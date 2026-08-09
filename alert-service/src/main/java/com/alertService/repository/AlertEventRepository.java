package com.alertService.repository;

import java.time.LocalDateTime;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.alertService.entity.AlertEvent;

@Repository
public interface AlertEventRepository extends JpaRepository<AlertEvent, String> {

    @Query(value = """
        SELECT COUNT(*) FROM alert_events ae
        JOIN alert_rules ar ON ae.rule_id = ar.id
        WHERE ae.rule_id = :ruleId
          AND (ar.service_id IS NULL OR ar.service_id = :serviceId)
          AND ae.fired_at > :cutoff
        """, nativeQuery = true)
    long countRecentFirings(
            @Param("ruleId") String ruleId,
            @Param("serviceId") String serviceId,
            @Param("cutoff") LocalDateTime cutoff);
}

