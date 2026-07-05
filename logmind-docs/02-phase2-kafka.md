# 02 — Phase 2: Kafka Async Pipeline

> **Goal**: HTTP handler returns 202 in ~2ms. Storage and anomaly detection happen asynchronously.
>
> **Change surface**: One method in `LogIngestionService`. One new file `RawLogConsumer`. Zero other changes.
>
> **Estimated time**: 12–16 hours

---

## Table of Contents

1. [Why Kafka](#1-why-kafka)
2. [New dependencies & config](#2-new-dependencies--config)
3. [New files — complete LLD](#3-new-files--complete-lld)
4. [Modified files](#4-modified-files)
5. [Offset commit strategy deep dive](#5-offset-commit-strategy-deep-dive)
6. [Dead-letter queue](#6-dead-letter-queue)
7. [Testing Phase 2](#7-testing-phase-2)

---

## 1. Why Kafka

### Problem with Phase 1

```
POST /api/logs
   → validate (1ms)
   → resolve service (cache hit: 0ms, miss: 5ms)
   → saveAll to MySQL (10-50ms depending on load)
   → runAnomalyCheck (1-3ms)
   → return 202
Total: 12-59ms per request
```

At 1000 req/s this means the ingestion service must sustain 1000 MySQL writes/sec.
Under load the DB becomes the bottleneck and p99 latency spikes.

### Solution with Kafka

```
POST /api/logs
   → validate (1ms)
   → resolve service (cache: 0ms)
   → kafkaTemplate.send() (2ms round-trip to broker)
   → return 202
Total: 3ms always — regardless of DB load

[separate consumer]
   → receive from Kafka
   → buffer 100 logs or 500ms
   → bulk INSERT (one DB round-trip for 100 logs vs 100 round-trips)
   → runAnomalyCheck
```

The HTTP handler is now O(1) with respect to DB load.

---

## 2. New dependencies & config

### `pom.xml`


### `application.yml` additions

---

## 3. New files — complete LLD

### 3.1 `KafkaTopicConfig.java` — `@Configuration`

```
Spring Kafka auto-creates topics on startup if they don't exist.
`replicas(1)` for single-broker dev. Change to `replicas(3)` in production.

---

### 3.2 `RawLogMessage.java` — Kafka message DTO

**Why separate from `IngestRequest`?** The Kafka message includes fields added by the
ingestion service (`logId`, `serviceId`, `ingestedAt`) that the caller does not supply.
Keeping them separate avoids leaking internal fields to the HTTP API.

---

### 3.3 `LogPublisher.java` — `@Service`

**Key=serviceName**: All logs from `payment-service` land on the same partition.
Kafka's hash partitioner assigns `hash(key) % numPartitions` — consistent per key.

---

### 3.4 `RawLogConsumer.java` — `@Component`

**Why batch mode?** `eachBatch` lets us hand the entire poll result to `LogBatcher.addAll()`
in one call. The batcher decides when to flush to DB. We acknowledge only after `addAll()`
succeeds — if it throws, the offset is not committed and Kafka re-delivers.

---

### 3.5 `LogBatcher.java` — `@Component`


**Dual-trigger design**:

```
Trigger 1 — size:  addAll() checks buffer.size() >= 100 → flush immediately
Trigger 2 — timer: @Scheduled fires every 500ms → flush if non-empty

Why both?
  Size only: at low traffic, logs sit in buffer for up to infinity waiting for 100
  Timer only: at high traffic, buffer can hold 10,000 logs before 500ms timer fires
  Both:       at most 100 logs OR 500ms delay — bounded in both directions
```

**Why `synchronized`?** Two threads can call `flush()`:
1. The Kafka consumer thread via `addAll()`
2. The Spring scheduler thread via `scheduledFlush()`

Without `synchronized`, both could drain the buffer concurrently — double processing.
`synchronized` on `addAll` and `scheduledFlush` ensures only one thread flushes at a time.

---

### 3.6 `StoredLogPublisher.java` — `@Service`

```java
@Slf4j
@Service
@RequiredArgsConstructor
public class StoredLogPublisher {

    private final KafkaTemplate<String, StoredLogMessage> kafkaTemplate;

    public void publish(LogEntity entity) {
        StoredLogMessage msg = StoredLogMessage.builder()
                .logDbId(entity.getId())
                .serviceId(entity.getServiceId())
                .level(entity.getLevel())
                .message(entity.getMessage())
                .timestamp(entity.getTimestamp())
                .build();

        kafkaTemplate.send("stored-logs", entity.getServiceId(), msg);
    }
}
```

Key=`serviceId` (UUID). All logs from one service → one partition → consistent
`WindowState` in the anomaly consumer.

---

### 3.7 `StoredLogMessage.java` — Kafka DTO

```java
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class StoredLogMessage {
    private Long logDbId;          // DB auto-increment ID
    private String serviceId;      // UUID
    private String serviceName;    // for anomaly consumer display
    private LogLevel level;
    private String message;
    private LocalDateTime timestamp;
}
```

---

## 4. Modified files

### `LogIngestionService.java` — the one-line change

```java
@Transactional
public IngestResponse ingestBatch(List<IngestRequest> requests) {
    // ... validation ...

    String serviceName = requests.get(0).getService();
    String serviceId   = serviceRegistry.resolveId(serviceName);

    // ─── PHASE 1 (remove this block) ─────────────────────────────
    // List<LogEntity> entities = requests.stream().map(...).toList();
    // logRepository.saveAll(entities);
    // entities.forEach(log -> runAnomalyCheck(log, serviceId, serviceName));
    // ─────────────────────────────────────────────────────────────

    // ─── PHASE 2 (add this line) ──────────────────────────────────
    logPublisher.publishBatch(requests, serviceId);
    // ─────────────────────────────────────────────────────────────

    return IngestResponse.of(requests.size(), serviceId);
}
```

`@Transactional` can be removed from this method in Phase 2 — there is no DB write here.
Keep it for now to avoid surprises.

---

## 5. Offset commit strategy deep dive

```
Timeline: message arrives at Kafka, consumer processes it

AUTO-COMMIT (enable-auto-commit=true):
  t=0ms   Poll: receive message
  t=5ms   Auto-commit: offset advanced to message+1
  t=6ms   DB write starts
  t=CRASH DB write fails, service crashes
  t=?     Service restarts
  Result: offset already advanced → Kafka will NOT re-deliver → message LOST ❌

MANUAL-COMMIT (enable-auto-commit=false):
  t=0ms   Poll: receive message
  t=1ms   DB write starts
  t=10ms  DB write succeeds
  t=11ms  ack.acknowledge() → offset advanced to message+1
  t=CRASH between t=1 and t=11ms:
  t=?     Service restarts, polls again from last committed offset
  Result: message re-delivered → at-least-once ✓ (handle duplicate with log_id dedup)
```

**Delivery semantics comparison**:

| Semantic | How | Implication |
|----------|-----|-------------|
| **At-most-once** | Auto-commit before processing | Possible data loss on crash. Unacceptable for logs. |
| **At-least-once** | Manual commit after success (our choice) | Possible duplicates on crash. Handle with `INSERT IGNORE`. |
| **Exactly-once** | Kafka transactions + idempotent producer | Highest complexity. Add in Phase 7 if required. |

---

## 6. Dead-letter queue

Messages that cannot be processed after all retries go to `raw-logs-dlq`.

```java
@Slf4j
@Component
@RequiredArgsConstructor
public class DlqConsumer {

    private final MeterRegistry meterRegistry;

    @KafkaListener(topics = "raw-logs-dlq", groupId = "dlq-monitor-group")
    public void consume(ConsumerRecord<String, RawLogMessage> record, Acknowledgment ack) {
        log.error("DLQ message: service={} logId={} topic=raw-logs",
                record.key(), record.value().getLogId());

        // Increment Prometheus counter
        meterRegistry.counter("dlq_messages_total",
                "topic", "raw-logs",
                "service", record.key()).increment();

        ack.acknowledge();  // always ack DLQ — just log and monitor
    }
}
```

**When does a message go to DLQ?**
- `LogPublisher.publish()` fails on `whenComplete` callback after 3 Kafka retries
- Any uncaught exception in `RawLogConsumer` after configured retry attempts

---

## 7. Testing Phase 2

### Integration test — verify Kafka round-trip

```java
@SpringBootTest
@EmbeddedKafka(partitions = 1, topics = {"raw-logs", "stored-logs"})
@ActiveProfiles("test")
class KafkaPipelineTest {

    @Autowired
    private LogIngestionService ingestionService;

    @Autowired
    private KafkaTemplate<String, RawLogMessage> kafkaTemplate;

    @Test
    @DisplayName("Ingested log reaches stored-logs topic within 2 seconds")
    void logFlowsFromIngestToStoredLogs() throws InterruptedException {
        IngestRequest request = new IngestRequest();
        request.setService("test-service");
        request.setLevel(LogLevel.ERROR);
        request.setMessage("Test message");

        ingestionService.ingest(request);

        // Consumer latch — wait for stored-logs message
        CountDownLatch latch = new CountDownLatch(1);
        // Configure test consumer listening on stored-logs...
        assertTrue(latch.await(2, TimeUnit.SECONDS),
                "Log should reach stored-logs within 2 seconds");
    }
}
```

**`@EmbeddedKafka`**: Starts an in-memory Kafka broker for tests. No Docker needed.
