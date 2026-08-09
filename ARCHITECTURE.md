# LogMind architecture and workflow

LogMind is an event-driven incident pipeline. MySQL is the shared source of truth, Kafka carries JSON contracts between processing stages, Redis accelerates incident reads, and the API gateway is the frontend's only backend entry point.

```mermaid
flowchart LR
    Client[Log producer] -->|POST /api/logs| LM[LogMind ingestion :8080]
    LM -->|raw-logs| K[(Kafka)]
    K -->|storage-group| Store[Storage batcher]
    Store --> DB[(MySQL)]
    Store -->|stored-logs| K
    K -->|anomaly-group| AD[Anomaly detector :3003]
    AD -->|persist OPEN anomaly| DB
    AD -->|anomalies| K
    K -->|ai-group| AI[AI analysis + incident memory :3004]
    AI -->|retrieve and rank prior incidents| DB
    AI --> LLM[Configured LLM]
    AI -->|persist incident and status| DB
    AI -->|ai-results| K
    K -->|alert-group| Alert[Alert evaluator :3005]
    Alert -->|rules and delivery events| DB
    Alert --> Notify[Webhook / Slack / email]
    K -->|stream-group| GW[API gateway :3000]
    DB -. service APIs .-> GW
    AI <--> Redis[(Redis incident cache)]
    GW -->|REST and SSE| UI[React UI :5173]
```

## End-to-end flow

1. LogMind validates incoming logs, publishes `raw-logs`, consumes them in batches with `storage-group`, persists them, and emits `stored-logs` keyed by service ID.
2. The anomaly service keeps ordered per-service sliding windows. A spike is stored and published to `anomalies`; its input offset advances only after publication succeeds.
3. The AI service marks the anomaly `ANALYZING`, ranks up to three of the latest 50 incidents using service, severity, and token overlap, and injects them into the LLM prompt. Retrieved IDs are merged into `similar_incident_ids`, keeping the memory trace auditable even when the model omits it.
4. The incident and anomaly status are saved, Redis incident caches are invalidated, and `ai-results` is confirmed before acknowledgement. Duplicate delivery republishes the existing incident instead of creating a duplicate.
5. The alert service evaluates active global and service rules, applies severity/count thresholds and a five-minute cooldown, records every delivery attempt, and dispatches the selected channel.
6. The gateway exposes logs, anomalies, incidents, alert rules, alert events, and live stored-log SSE under `/api`. The frontend shows anomaly-correlated incidents and alert rules plus delivery history.

## Kafka payload contracts

| Topic | Key | Required payload fields | Consumer group |
|---|---|---|---|
| `raw-logs` | service ID | `logId`, `serviceId`, `service`, `level`, `message`, `metadata`, `timestamp` | `storage-group` |
| `stored-logs` | service ID | `logDbId`, `serviceId`, `serviceName`, `level`, `message`, `metadata`, `timestamp` | `anomaly-group`, `stream-group` |
| `anomalies` | service ID | `anomalyId`, `serviceId`, window/stat fields, string `severity`, `logSample` | `ai-group` |
| `ai-results` | anomaly ID | `anomalyId`, `incidentId`, `serviceId`, analysis fields, string `severity`, `zScore`, `errorCount` | `alert-group` |

Consumers deserialize into their local contract class with Kafka Java type headers disabled. Compatibility depends on JSON field names and scalar shapes, not Java package names.

## Local run

```powershell
docker compose -f logmind/docker-compose.yml up -d
mvn -f logmind/pom.xml spring-boot:run
mvn -f anomaly-detection-service/pom.xml spring-boot:run
mvn -f ai-analysis-service/pom.xml spring-boot:run
mvn -f alert-service/pom.xml spring-boot:run
mvn -f api-gateway/pom.xml spring-boot:run
cd frontend
npm run dev
```

Health endpoints use ports 8080, 3003, 3004, 3005, and 3000. Open `http://localhost:5173`; Incident Explorer shows correlated analysis and Alert Config shows rules and delivery outcomes.
