# LogMind Operations Runbook and End-to-End Flow

## 1. What the system does

LogMind is a distributed log intelligence platform with these major stages:

1. Ingest raw logs from the frontend or an HTTP client.
2. Publish them into Kafka as `raw-logs`.
3. Persist them asynchronously inside the `logmind` service.
4. Re-publish stored entries to `stored-logs`.
5. Run anomaly detection in the anomaly service.
6. Send anomalies into the `anomalies` topic.
7. Let the AI service analyze the anomaly with historical incident context (RAG).
8. Publish the result to `ai-results`.
9. Let the alert service evaluate the AI output and trigger notifications.
10. Expose everything through the API gateway and show the result in the React frontend.

## 2. Start order

Use the Docker stack first for shared infrastructure:

```bash
cd logmind
docker compose up -d mysql redis zookeeper kafka
```

Then start the backend services in this order:

```bash
cd logmind && mvn spring-boot:run
cd anomaly-detection-service && mvn spring-boot:run
cd ai-analysis-service && mvn spring-boot:run
cd alert-service && mvn spring-boot:run
cd api-gateway && mvn spring-boot:run
```

Finally start the UI:

```bash
cd frontend
npm install
npm run dev
```

## 3. Default ports

| Service | Port | Purpose |
|---|---:|---|
| `logmind` | 8080 | HTTP ingestion + anomaly/query APIs |
| `anomaly-detection-service` | 3003 | Detects spikes and publishes anomalies |
| `ai-analysis-service` | 3004 | Retrieves history, runs LLM analysis, stores incidents |
| `alert-service` | 3005 | Consumes `ai-results` and sends alerts |
| `api-gateway` | 3000 | Frontend-facing gateway |
| `frontend` | 5173 | React UI |
| `mysql` | 3306 | Shared DB |
| `redis` | 6379 | Incident cache |
| `kafka` | 9092 | Event bus |

## 4. Environment variables

The application expects the following key values to be present in the environment or defaults will be used.

```bash
KAFKA_BROKERS=localhost:9092
MYSQL_USER=logmind
MYSQL_PASSWORD=logmind_secret
REDIS_HOST=localhost
REDIS_PORT=6379
AI_LLM_PROVIDER=stub
OLLAMA_BASE_URL=http://localhost:11434
OPENAI_API_KEY=...
GROQ_API_KEY=...
GEMINI_API_KEY=...
```

## 5. How to handle the application

### A. Health and readiness

Use these endpoints once each service is running:

- LogMind: `http://localhost:8080/actuator/health`
- Anomaly: `http://localhost:3003/actuator/health`
- AI: `http://localhost:3004/actuator/health`
- Alert: `http://localhost:3005/actuator/health`
- Gateway: `http://localhost:3000/actuator/health`

### B. Submit a sample log batch

```bash
curl -X POST http://localhost:8080/api/logs \
  -H 'Content-Type: application/json' \
  -d '{
    "service": "payment-service",
    "level": "ERROR",
    "message": "Database connection pool exhausted after deployment",
    "metadata": {"host": "db-01", "region": "us-east-1"}
  }'
```

### C. Watch the anomaly pipeline

1. Confirm the `raw-logs` topic is being published by LogMind.
2. Confirm the anomaly service consumes `stored-logs` and writes `anomalies`.
3. Confirm the AI service consumes `anomalies` and writes `incidents` + `ai-results`.
4. Confirm the alert service consumes `ai-results` and dispatches notifications.

### D. Read results in the UI

Open:

```text
http://localhost:5173/
```

Use the `Incident Explorer` page to select an anomaly and inspect the correlated incident analysis.

## 6. RAG in this project

The RAG path is implemented in the AI analysis service through `IncidentMemoryService`.

It retrieves the recent historical incidents for the same service from MySQL, ranks them using:

- same service match
- same severity match
- overlap with error keywords extracted from the current anomaly sample

That context is injected into the LLM prompt so the model sees relevant past incidents before generating the hypothesis.

## 7. End-to-end flow diagram

```mermaid
flowchart LR
    A[Frontend React UI] --> B[API Gateway :3000]
    B --> C[LogMind :8080]
    C --> D[Kafka raw-logs]
    D --> E[LogMind storage consumer]
    E --> F[Kafka stored-logs]
    F --> G[Anomaly Detection Service :3003]
    G --> H[MySQL anomalies table]
    G --> I[Kafka anomalies]
    I --> J[AI Analysis Service :3004]
    J --> K[IncidentMemoryService RAG lookup]
    K --> L[MySQL incidents history]
    J --> M[MySQL incidents table]
    J --> N[Kafka ai-results]
    N --> O[Alert Service :3005]
    O --> P[Notification / alert dispatch]
    B --> Q[/api/incidents and /api/anomalies]
    Q --> R[Frontend incident explorer view]
```

## 8. Common troubleshooting

### Kafka not running

- Ensure `docker compose up -d mysql redis zookeeper kafka` has completed successfully.
- Verify `localhost:9092` is reachable.

### MySQL schema errors

- Check that the shared `logmind` database exists.
- Make sure each service keeps its own Flyway history table.

### AI service not producing incidents

- Check `AI_LLM_PROVIDER`.
- If using `stub`, the service returns canned JSON and still writes an incident.
- If using `ollama` or another provider, ensure the endpoint is reachable and credentials are valid.

### Frontend not showing incident details

- Confirm the gateway is forwarding `/api/incidents/**` to the AI service.
- Confirm the selected anomaly row is actually coming from the anomaly list API.

## 9. Recommended next hardening steps

- Replace fingerprint-based RAG with pgvector or Pinecone if the project needs semantic retrieval.
- Add a real feedback API for the incident card UI.
- Add dashboards for alert-event history and incident confidence trend.
- Add readiness check and retry policies for Kafka consumers.
