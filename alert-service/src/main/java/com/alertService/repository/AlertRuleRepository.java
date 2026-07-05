package com.alertService.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.alertService.entity.AlertRule;

@Repository
public interface AlertRuleRepository extends JpaRepository<AlertRule, String> {

    @Query(value = """
            SELECT * FROM alert_rules
            WHERE is_active = TRUE
              AND (service_id = :serviceId OR service_id IS NULL)
            """, nativeQuery = true)
    List<AlertRule> findActiveRulesForService(@Param("serviceId") String serviceId);
}

