# 04 — Phase 4: AI Analysis Service (Claude API + RAG + Eval Loop)

> **Goal**: Every anomaly triggers a Claude analysis with RAG context from similar past
> incidents. Response stored as structured JSON. Thumbs-up/down eval loop measures accuracy.
>
> **New service**: `ai-analysis-service` on port `3004`.
>
> **Estimated time**: 20–24 hours

---

## Table of Contents

1. [Architecture of the AI pipeline](#1-architecture-of-the-ai-pipeline)
2. [New service structure](#2-new-service-structure)
3. [Complete LLD — every file, every method](#3-complete-lld--every-file-every-method)
4. [The complete prompt template](#4-the-complete-prompt-template)
5. [Token budget management](#5-token-budget-management)
6. [RAG design — fingerprint similarity](#6-rag-design--fingerprint-similarity)
7. [Eval loop — measuring AI quality](#7-eval-loop--measuring-ai-quality)
8. [Circuit breaker config](#8-circuit-breaker-config)

---

## 1. Architecture of the AI pipeline

```
Kafka: anomalies topic
    │
    ▼
AnomalyConsumer.consume()
    │
    ├─── isDuplicate(serviceId + severity)?
    │         YES → ack and return (skip Claude call)
    │         NO  → continue
    │
    ├─── FingerprintBuilder.build(anomaly)
    │         → normalize error patterns
    │         → extract time-of-day, day-of-week
    │
    ├─── IncidentMemory.getSimilar(fingerprint, limit=3)
    │         → SELECT recent embeddings from DB
    │         → score each by weighted similarity
    │         → return top 3 with hypothesis + actions
    │
    ├─── PromptBuilder.build(anomaly, similarIncidents)
    │         → assemble all sections
    │         → token budget check — truncate if needed
    │
    ├─── ClaudeClient.analyze(prompt)  [with @CircuitBreaker]
    │         → POST api.anthropic.com/v1/messages
    │         → fallback: queue for retry if circuit open
    │
    ├─── ResponseParser.parse(rawText)
    │         → strip markdown fences
    │         → Jackson parse JSON
    │         → validate + default missing fields
    │         → return ParsedIncident (never throws)
    │
    ├─── anomalyRepository.updateStatus(id, ANALYZING → RESOLVED)
    │
    ├─── IncidentRepository.save(incident)
    │
    ├─── EmbeddingRepository.save(fingerprint, summary)
    │
    └─── AiResultPublisher.publish(incident)
              → Kafka: ai-results topic
```

---

## 2. New service structure

```
ai-analysis-service/
├── AiAnalysisApplication.java
├── consumer/
│   └── AnomalyConsumer.java           ← orchestrates the full pipeline
├── claude/
│   ├── ClaudeClient.java              ← Anthropic API + circuit breaker
│   ├── PromptBuilder.java             ← builds the prompt with token budget
│   └── ResponseParser.java            ← parse + validate Claude JSON (never throws)
├── rag/
│   ├── FingerprintBuilder.java        ← normalize anomaly to fingerprint
│   └── IncidentMemory.java            ← retrieve similar past incidents
├── publisher/
│   └── AiResultPublisher.java         ← publish to ai-results topic
├── repository/
│   ├── IncidentRepository.java
│   └── EmbeddingRepository.java
├── controller/
│   └── FeedbackController.java        ← POST /incidents/{id}/feedback
└── dto/
    ├── AnomalyMessage.java
    ├── ParsedIncident.java
    ├── SimilarIncident.java
    └── AiResultMessage.java
```

---

## 3. Complete LLD — every file, every method

### 3.1 `AnomalyConsumer.java` — `@Component`


---

### 3.2 `FingerprintBuilder.java` — `@Service`


**Pattern normalization examples**:

```
Input:  "Connection timeout to db-host-192.168.1.5 after 3000ms"
Output: "connection timeout to db-host-* after *ms"

Input:  "User abc123-uuid not found in 2025-01-15T10:30:00"
Output: "user * not found in *"

Input:  "Failed after 3 retry attempts"
Output: "failed after * retry attempts"
```

---

### 3.3 `IncidentMemory.java` — `@Service` (RAG engine)

**Similarity scoring table**:

| Factor | Score | Rationale |
|--------|-------|-----------|
| Same service ID | +0.4 | Strongest signal — same service, same patterns |
| Same severity | +0.2 | Same urgency level |
| Each overlapping error pattern | +0.1 (max +0.3) | Structural similarity in errors |
| Created within 7 days | +0.1 | Recent incidents more relevant |
| **Max possible** | **1.0** | |

---

### 3.4 `PromptBuilder.java` — `@Service`

### 3.5 `ClaudeClient.java` — `@Service`


### 3.6 `ResponseParser.java` — `@Service`


**Why never throw?** A parse failure should not crash the Kafka consumer. If Claude
returns malformed JSON, we store a fallback incident with `parseSuccess=false`. The
anomaly is still marked as `RESOLVED` (it was analyzed, just poorly). The dashboard shows
"Parse error" — visible and debuggable.

---

### 3.7 `FeedbackController.java` — `@RestController`

## 4. The complete prompt template

```
You are an expert Site Reliability Engineer analyzing a production anomaly.

=== ANOMALY REPORT ===
Service: {serviceId}
Detected At: {detectedAt}
Severity: {severity}
Z-Score: {zScore:.2f} (baseline mean: {baselineMean:.1f} errors/min, current: {errorCount} errors/min)
Window: {windowStart} to {windowEnd}

=== RECENT ERROR LOGS (last {N} errors) ===
[2025-01-15T10:30:00.123] [ERROR] Connection timeout to postgres {host: "db-01"}
[2025-01-15T10:30:00.456] [ERROR] Connection timeout to postgres {host: "db-01"}
[2025-01-15T10:30:01.789] [FATAL] Max retry attempts exceeded {attempts: 3}
... (up to 20 lines; truncated to 10 if > 2000 tokens)

=== SIMILAR PAST INCIDENTS ===          ← only if similarIncidents.size() > 0
[3 days ago] [HIGH] payment-service — Database connection pool exhausted after deploy
Root cause then: Connection pool size was reduced from 20 to 5 during the 14:00 deployment.
Actions taken: Rolled back deployment, increased pool size to 20

=== TASK ===
Analyze the anomaly above and identify the most likely root cause.
Respond ONLY with a valid JSON object. No text before or after it. No markdown fences.

Required JSON schema:
{
  "hypothesis": "string (2-4 sentences explaining the root cause)",
  "confidence": number (0.0 to 1.0),
  "affected_components": ["string"],
  "suggested_actions": ["string"],
  "similar_incident_ids": ["string"] or []
}
```

**Why this section order?**

1. **Statistics first** — language models weight earlier tokens more. The Z-score,
   baseline, and severity give the model a quantified frame before reading raw text.
2. **Logs second** — raw evidence. The model builds a hypothesis after seeing the numbers.
3. **Historical context third** — RAG context. Pattern matching against past incidents.
4. **JSON schema last** — closest to where the model begins generating the response.
   The model "looks back" at context while generating — schema instruction nearest to
   output start = most likely to follow it precisely.

---

## 5. Token budget management

| Check | Threshold | Action |
|-------|-----------|--------|
| Log section token estimate | > 2,000 tokens | Truncate to last 10 logs |
| Full prompt token estimate | > 3,500 tokens | Trim similar incidents to 1 example |
| Max output tokens | Fixed at 800 | 2-4 sentence hypothesis + arrays = well within 800 |
| Dedup (same service+severity) | Within 5 minutes | Skip Claude call entirely |

**Token estimation**: `text.length() / 4` — rough but fast. 1 token ≈ 4 characters for
English text. Used for budget checks only, not billing.

---

## 6. RAG design — fingerprint similarity

### Why not real vector embeddings?

MySQL doesn't have native vector search. This fingerprint approach is:
- **Pragmatic** — works without pgvector, Pinecone, or any vector DB
- **Explainable** — every score component is auditable
- **Fast** — O(N) similarity check where N = incidents in last 90 days

**In production**: replace `IncidentMemory` with a `pgvector` or Pinecone implementation
behind the same interface. The `AnomalyConsumer` doesn't change.

---

## 7. Eval loop — measuring AI quality

```sql
-- Daily accuracy trend (surface as sparkline in dashboard)
SELECT
    DATE(created_at)  AS day,
    AVG(CASE WHEN rating = 1 THEN 1 ELSE 0 END) AS accuracy,
    COUNT(*)          AS total_ratings
FROM incident_feedback
GROUP BY DATE(created_at)
ORDER BY day DESC;
```

**What to watch**:
- **Declining accuracy** → prompt needs tuning. Check `raw_prompt` + `raw_response`
  columns in `incidents` table for patterns in low-rated responses.
- **Low total ratings** → add friction-free feedback UI. FeedbackButtons must be
  one click, not a form.
- **Accuracy < 50%** → model is worse than random. Root cause: bad prompt, wrong model,
  or anomaly detector producing false positives.

---

## 8. Circuit breaker config


**State transitions**:
```
CLOSED (normal)
  → 5 of last 10 calls fail
  → OPEN (circuit opens, all calls → fallback immediately)
  → wait 30 seconds
  → HALF-OPEN (allow 3 test calls)
  → if ≥2 succeed: CLOSED
  → if ≥2 fail: OPEN (another 30s wait)
```
