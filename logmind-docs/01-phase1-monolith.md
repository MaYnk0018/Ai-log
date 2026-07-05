# 01 — Phase 1: Monolith Core

> **Goal**: End-to-end working pipeline in a single JVM. No Kafka. No microservices.
>
> **Deliverable**: `POST /api/logs` saves to MySQL → anomaly detected → `GET /api/anomalies` returns it.
>
> **Estimated time**: 8–12 hours

---

## Table of Contents

1. [What to build](#1-what-to-build)
2. [Project setup](#2-project-setup)
3. [Package structure](#3-package-structure)
4. [Entity layer](#4-entity-layer)
5. [DTO layer](#5-dto-layer)
6. [Repository layer](#6-repository-layer)
7. [Service layer](#7-service-layer)
8. [Controller layer](#8-controller-layer)
9. [Exception handling](#9-exception-handling)
10. [Configuration](#10-configuration)
11. [Tests](#11-tests)
12. [Phase 1 → Phase 2 migration plan](#12-phase-1--phase-2-migration-plan)

---

## 1. What to build

```
HTTP POST /api/logs
    │
    ▼
LogController                  ← @Valid + delegate
    │
    ▼
LogIngestionService            ← orchestrate: resolve → save → anomaly check
    ├── ServiceRegistry        ← name→UUID cache (ConcurrentHashMap)
    ├── LogRepository          ← JPA bulk insert
    └── SlidingWindowAnalyzer  ← Z-score per service
            │
            ▼ if Z > 2.5
        AnomalyRepository      ← INSERT anomaly row
            │
            ▼
        (ready for Phase 4 AI analysis)

HTTP GET /api/logs
HTTP GET /api/anomalies
    │
    ▼
LogQueryService                ← all read operations, readOnly=true
```

---


## 2. Package structure

```
com.logmind/
├── LogmindApplication.java          ← @SpringBootApplication + @EnableScheduling
│
├── config/
│   └── JacksonConfig.java           ← ObjectMapper with JavaTimeModule
│
├── entity/
│   ├── LogLevel.java                ← enum DEBUG INFO WARN ERROR FATAL
│   ├── ServiceEntity.java           ← services table
│   ├── LogEntity.java               ← logs table (partitioned)
│   └── AnomalyEntity.java           ← anomalies table
│
├── dto/
│   ├── IngestRequest.java           ← POST body + @Valid annotations
│   ├── IngestResponse.java          ← {accepted, serviceId, ingestedAt}
│   ├── LogResponse.java             ← GET /api/logs item
│   ├── AnomalyResponse.java         ← GET /api/anomalies item
│   └── PagedResponse.java           ← generic {content, page, total, totalPages}
│
├── repository/
│   ├── ServiceRepository.java       ← findByName()
│   ├── LogRepository.java           ← queries + native timeseries
│   └── AnomalyRepository.java       ← findByServiceId + date filters
│
├── service/
│   ├── ServiceRegistry.java         ← name→UUID cache (ConcurrentHashMap)
│   ├── WindowState.java             ← per-service bucket store + eviction + Z-score
│   ├── SlidingWindowAnalyzer.java   ← holds all WindowStates, classify severity
│   ├── LogIngestionService.java     ← ingest() + ingestBatch() + anomaly trigger
│   └── LogQueryService.java         ← getLogs() + getAnomalies() + timeseries
│
├── controller/
│   ├── LogController.java           ← POST /api/logs, POST /batch, GET /api/logs
│   └── AnomalyController.java       ← GET /api/anomalies
│
└── exception/
    └── GlobalExceptionHandler.java  ← RFC 7807 ProblemDetail for all errors
```

---

## 4. Entity layer

### 4.1 `LogLevel.java`


**Method details**:

| Method | Purpose |
|--------|---------|
| `of(name)` | Static factory. `id` is null here — set by `@PrePersist` on save. Never use `new ServiceEntity()` directly in business code. |
| `prePersist()` | Runs before every `INSERT`. Sets UUID, timestamps. Guarded with `if id == null` so it doesn't overwrite an explicitly set id. |
| `preUpdate()` | Runs before every `UPDATE`. Refreshes `updatedAt`. |

---

### 4.3 `LogEntity.java`

**Key design notes**:
- `@GeneratedValue(IDENTITY)` — MySQL `AUTO_INCREMENT`. Fast sequential inserts.
- `@JdbcTypeCode(SqlTypes.JSON)` — Hibernate 6 serializes `Map<String,Object>` to a JSON
  string automatically. No manual `ObjectMapper` call needed.
- **Why not `@Id` on (id, timestamp)?** JPA cannot manage composite PKs that include the
  partition column. The composite PK is enforced by Flyway DDL only. JPA only sees `id`.

---

### 4.4 `AnomalyEntity.java`

**Why nested enums?** `Severity` and `AnomalyStatus` are semantically owned by `AnomalyEntity`.
Keeping them nested makes the relationship explicit. Reference them as
`AnomalyEntity.Severity.HIGH` — no ambiguity.

---

## 5. DTO layer

### 5.1 `IngestRequest.java`

**Validation field-by-field**:

| Field | Rule | Why |
|-------|------|-----|
| `service` | `@Pattern([a-zA-Z0-9_-]+)` | Spaces and special chars break Kafka partition keys in Phase 2. Enforced from day one. |
| `level` | `@NotNull` | Spring auto-converts `"ERROR"` string → `LogLevel.ERROR`. If unknown value: 400 automatically. |
| `message` | `@Size(max=10000)` | Prevents 10MB log messages from filling the DB. |
| `metadata` | No validation | Any JSON object. Stored as-is. |
| `timestamp` | Optional | Allows clients to send historical timestamps. Defaults to `now()` in service. |

---

### 5.2 `IngestResponse.java`

**Why 202 Accepted (not 200 OK)?** `202` means "accepted for processing" — the request was
received and will be processed, but processing may not be complete. This is semantically
correct even in Phase 1 (synchronous) and stays correct in Phase 2 (async Kafka).
**No HTTP status change needed when adding Kafka.**

---

### 5.3 `LogResponse.java`

**Why `from()` factory?** Entity → DTO mapping in one place. If a DB column is renamed, only
`from()` changes. The controller never sees entity internals.

---

### 5.4 `AnomalyResponse.java`


### 5.5 `PagedResponse<T>`

## 6. Repository layer

### 6.1 `ServiceRepository`

Used only by `ServiceRegistry.findOrCreate()`. One custom method.


### 6.2 `LogRepository`


**Query method naming**: Spring Data JPA derives the SQL from the method name.
`findByServiceIdAndLevelOrderByTimestampDesc` → `WHERE service_id=? AND level=? ORDER BY timestamp DESC`.

**Native query for timeseries**: JPQL cannot use `DATE_FORMAT()`. Native SQL is the right
call here. Returns `List<Object[]>` — mapped to `Map` in `LogQueryService`.

---

### 6.3 `AnomalyRepository`

## 7. Service layer

### 7.1 `ServiceRegistry.java`

**Purpose**: Resolves service name → UUID with in-process cache.

**Why needed**: Without cache, every `POST /api/logs` fires a
`SELECT id FROM services WHERE name = ?`. At 100 req/s with 5 services = 100 DB reads/s
for data that never changes once registered.

**Method details**:

| Method | Description |
|--------|-------------|
| `resolveId(serviceName)` | `@Transactional`. `ConcurrentHashMap.computeIfAbsent` is atomic — if two threads resolve the same new service name simultaneously, only one executes `findOrCreate`, the other waits and gets the cached result. |
| `findOrCreate(name)` | Called inside `computeIfAbsent` lambda. `findByName` → on miss: save new `ServiceEntity` → return new UUID. The `@Transactional` from `resolveId` covers this DB operation. |

---

### 7.2 `WindowState.java`

**Purpose**: Stores the sliding window for ONE service. Computes Z-score statistics.

**NOT a Spring bean** — instantiated directly by `SlidingWindowAnalyzer` per service.

**Method details**:

| Method | Key behaviour |
|--------|--------------|
| `addLog(level, timestampMs, logEntry)` | Only `ERROR`/`FATAL` increment the bucket. `buckets.merge(key, 1, Integer::sum)` is cleaner than get-then-put. Always calls `evictStale()` — eviction is on every write, not on a background timer. |
| `evictStale(nowMs)` | `cutoffBucket = (nowMs - windowSizeMs) / bucketSizeMs`. Removes all entries with key below the cutoff. `LinkedHashMap` preserves insertion order so oldest keys are at the front — `removeIf` is efficient. |
| `getStats(minDataPoints)` | **Guard 1**: `buckets.size() < minDataPoints` → `null`. 20 buckets = 20 minutes of baseline. Before that, stddev is computed from too few points and Z-score is meaningless. **Guard 2**: `stddev == 0` → `null`. Flat line means no variance — division by zero. Z-score only makes sense when there is variance. |
| `getLogSample()` | Returns a `new ArrayList<>(logSample)` — defensive copy. Callers cannot mutate the internal `logSample`. |

**Bucket key formula**:
```
bucketKey = timestampMs / bucketSizeMs

Example with bucketSizeMs = 60_000 (1 minute):
  10:30:00.000 → 1736935800000 / 60000 = 28948930
  10:30:45.500 → 1736935845500 / 60000 = 28948930  ← same bucket!
  10:31:00.000 → 1736935860000 / 60000 = 28948931  ← new bucket

Integer division floors to the start of the bucket.
All errors within the same 60-second window map to the same key.
```

---

### 7.3 `SlidingWindowAnalyzer.java`

**Purpose**: Holds all `WindowState` instances. Routes logs to the correct window.
Returns `DetectedAnomaly` when Z-score threshold exceeded.

**Severity thresholds**:

| Z-score | Severity | Probability under normal dist |
|---------|---------|-------------------------------|
| ≥ 5.0 | CRITICAL | ~1 in 3,500,000 |
| ≥ 3.5 | HIGH | ~1 in 4,300 |
| ≥ 2.5 | MEDIUM | ~1 in 160 |
| < 2.5 | (no anomaly) | — |

---

### 7.4 `LogIngestionService.java`

**Purpose**: Orchestrate full ingest flow. The single class that changes in Phase 2.

### 7.5 `LogQueryService.java`

**Why `@Transactional(readOnly = true)`?**
1. Hibernate skips dirty checking — no need to snapshot entity state.
2. Spring signals the connection pool that read replicas can be used.
3. Some JDBC drivers/proxies optimise read-only connections.

---

## 8. Controller layer

### 8.1 `LogController.java`


### 8.2 `AnomalyController.java`


## 9. Exception handling

### `GlobalExceptionHandler.java`


**Error response shape (RFC 7807)**:
```json
{
  "type":      "https://logmind.dev/errors/validation-failed",
  "title":     "Validation failed",
  "status":    400,
  "detail":    "2 field(s) failed validation",
  "timestamp": "2025-01-15T10:30:00Z",
  "errors":    { "service": "must not be blank", "level": "must not be null" }
}
```

---

## 10. Configuration

### `LogmindApplication.java`


`@EnableScheduling` is a no-op in Phase 1 but avoids touching the entry point in Phase 2.

### `JacksonConfig.java`


Without this, `LocalDateTime` serializes as `[2025, 1, 15, 10, 30, 0]`. With it: `"2025-01-15T10:30:00"`.

---

## 11. Tests

### `WindowStateTest.java` — unit tests (no Spring context)

| Test | Verifies |
|------|---------|
| `coldStart_returnsNull` | `getStats()` returns null when < minDataPoints buckets |
| `flatLine_returnsNull` | `getStats()` returns null when stddev = 0 |
| `detectsSpike` | Z > 2.5 when current bucket >> baseline |
| `evictsStaleBuckets` | Old bucket counts excluded from mean after eviction |
| `nonErrorLevels_dontIncrement` | INFO/WARN don't affect bucket counts |
| `fatalLogs_areCountedAsErrors` | FATAL increments same bucket as ERROR |
| `logSample_cappedAt20` | Sample size never exceeds 20 |

### `LogControllerTest.java` — integration tests (H2)

| Test | Verifies |
|------|---------|
| `ingestSingle_returns202` | Valid body → 202, accepted=1, serviceId non-empty |
| `ingestSingle_missingFields_returns400` | Empty body → 400 with `errors` map |
| `ingestSingle_invalidServiceName_returns400` | `"my service!!"` → 400 |
| `ingestBatch_returnsCorrectAcceptedCount` | 5-entry batch → accepted=5 |
| `ingestBatch_tooLarge_returns400` | 1001-entry batch → 400 |
| `getLogs_returnsPaginatedResults` | POST then GET → content array non-empty |
| `getLogs_pageSizeIsCapped` | `?size=9999` → size=200 in response |

---

## 12. Phase 1 → Phase 2 migration plan

The monolith is designed so Phase 2 is a surgical extraction:

```
PHASE 1 — synchronous path:
  HTTP → LogController → LogIngestionService
    → serviceRegistry.resolveId()
    → logRepository.saveAll()           ← LINE THAT CHANGES
    → runAnomalyCheck()                 ← BLOCK THAT MOVES TO CONSUMER

PHASE 2 — async path:
  HTTP → LogController → LogIngestionService
    → serviceRegistry.resolveId()
    → kafkaTemplate.send("raw-logs")    ← replacement (1 line)
    ← return 202 immediately

  [separate process] RawLogConsumer
    → LogBatcher.add()
    → logRepository.saveAll()           ← moved here
    → runAnomalyCheck()                 ← moved here
```

**Files that change in Phase 2**:
- `LogIngestionService.ingestBatch()` — 1 line replaced
- `pom.xml` — add `spring-kafka`
- `application.yml` — add Kafka config
- `docker-compose.yml` — uncomment Kafka + Zookeeper

**Files with zero changes in Phase 2**:
`LogController`, `AnomalyController`, `LogQueryService`, all entities, all DTOs,
all repositories, `ServiceRegistry`, `WindowState`, `SlidingWindowAnalyzer`,
`GlobalExceptionHandler`, `JacksonConfig`, all tests.
