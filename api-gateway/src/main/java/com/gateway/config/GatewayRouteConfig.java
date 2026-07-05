package com.gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GatewayRouteConfig {

    @Bean
    public RouteLocator routes(
            RouteLocatorBuilder builder,
            @Value("${logmind.upstream.logmind}") String logmindUrl,
            @Value("${logmind.upstream.anomaly}") String anomalyUrl,
            @Value("${logmind.upstream.ai}") String aiUrl,
            @Value("${logmind.upstream.alert}") String alertUrl
    ) {
        return builder.routes()
                // logmind hosts /api/logs and /api/anomalies — forward path unchanged
                .route("logs", r -> r.path("/api/logs/**")
                        .uri(logmindUrl))
                .route("anomalies", r -> r.path("/api/anomalies/**")
                        .uri(logmindUrl))
                // phase 4 — ai-analysis exposes /api/incidents
                .route("incidents", r -> r.path("/api/incidents/**")
                        .uri(aiUrl))
                // phase 5 (our controller is /alert-rules; we expose as /api/alerts/alert-rules)
                .route("alerts", r -> r.path("/api/alerts/**")
                        .filters(f -> f.stripPrefix(2))
                        .uri(alertUrl))
                // keep direct access too (optional)
                .route("alertsDirect", r -> r.path("/alert-rules/**")
                        .uri(alertUrl))
                // anomaly service direct (optional)
                .route("anomalyServiceDirect", r -> r.path("/anomaly/**")
                        .filters(f -> f.stripPrefix(1))
                        .uri(anomalyUrl))
                .build();
    }
}

