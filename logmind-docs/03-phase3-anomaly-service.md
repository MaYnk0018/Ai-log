# 03 — Phase 3: Anomaly Detection Microservice

> **Goal**: Extract `SlidingWindowAnalyzer` into its own Spring Boot process.
>
> **New service**: `anomaly-detection-service` on port `3003`.
>
> **Critical constraint**: Window state is in-memory. Each consumer instance must own its
> partitions exclusively. **Do not scale beyond partition count (6).**
>
> **Estimated time**: 16–20 hours

---

## Table of Contents

1. [Why extract anomaly detection](#1-why-extract-anomaly-detection)
2. [Partition ownership — the critical design constraint](#2-partition-ownership--the-critical-design-constraint)
3. [New service structure](#3-new-service-structure)
4. [New files — complete LLD](#4-new-files--complete-lld)
5. [Edge cases handled](#5-edge-cases-handled)

---

## 1. Why extract anomaly detection

In Phase 1/2, anomaly detection runs inside the storage consumer — after DB write, before
publishing to `stored-logs`. This couples two concerns with different resource profiles:

| Concern | Resource need |
|---------|--------------|
| Storage | I/O bound — waiting on MySQL |
| Anomaly detection | CPU bound — Z-score math on every log |

Separate services = separate scaling. Storage can have more instances (more DB connections).
Anomaly detection can have more CPU. Failures in anomaly detection don't block storage.

---

## 2. Partition ownership — the critical design constraint

```
WRONG — DO NOT DO THIS:

  stored-logs topic (6 partitions):
  partition-0 (payment-service logs) → Instance A  ← WindowState for payment-service
  partition-1 (order-service logs)   → Instance A
  partition-2 (payment-service logs) → Instance B  ← ALSO WindowState for payment-service ❌

  Both A and B have partial payment-service windows.
  A sees half the errors. B sees the other half.
  Z-score computed on 50% of data → completely wrong anomaly detection.

CORRECT:

  stored-logs is keyed by serviceId.
  hash("payment-service-uuid") % 6 = 2  → always partition-2
  All payment-service logs → partition-2 → only Instance A owns partition-2
  Instance A has complete WindowState for payment-service. ✓

Rule: Never scale anomaly-detection-service beyond the partition count (6).
```

---

## 3. New service structure

```
anomaly-detection-service/
├── AnomalyDetectionApplication.java     ← port 3003
├── consumer/
│   └── StoredLogConsumer.java           ← @KafkaListener on stored-logs
├── analyzer/
│   ├── SlidingWindowAnalyzer.java       ← IDENTICAL to Phase 1 — zero changes
│   ├── WindowState.java                 ← IDENTICAL to Phase 1 — zero changes
│   └── SeverityClassifier.java          ← extracted from SlidingWindowAnalyzer
├── publisher/
│   └── AnomalyPublisher.java            ← publishes to anomalies topic
├── repository/
│   └── AnomalyRepository.java           ← IDENTICAL to Phase 1
└── dto/
    └── StoredLogMessage.java            ← deserializes from stored-logs
```

---

## 4. New files — complete LLD

### 4.1 `AnomalyDetectionApplication.java`



Port 3003 in `application.yml`. `@EnableScheduling` kept for optional window snapshot
timer (Phase 7).


### 4.2 `StoredLogConsumer.java` — `@Component`

**Why `eachMessage` (not `eachBatch`) for anomaly detection?** Anomaly detection is
stateful per service. Processing one message at a time keeps the code simple. If throughput
is insufficient, switch to batch mode but process each message in the batch individually —
never aggregate before the Z-score check.

---

### 4.3 `AnomalyPublisher.java` — `@Service`

## 5. Edge cases handled

| Edge case | Handling |
|-----------|---------|
| `< 20 buckets` (cold start) | `getStats()` returns `null`. No anomaly. 20 buckets = 20 min of baseline. |
| `stddev == 0` (flat line) | `getStats()` returns `null`. All buckets same count = no meaningful variance. |
| Consumer restart | `WindowState` rebuilt from zero. Cold start re-triggers. Phase 7: snapshot WindowState before shutdown. |
| Rebalance (new instance joins) | Partitions reassigned. Existing instance loses some. `onPartitionRevoked` hook fires — persist state. New instance gets partitions cold. |
| Out-of-order messages | Bucket key is derived from message `timestamp`, not arrival time. Late messages update the correct historical bucket. Eviction protects against very old messages. |
