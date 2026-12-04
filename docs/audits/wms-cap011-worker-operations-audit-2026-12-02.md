# CAP-011 — Worker, Observability and Operational Readiness Audit (2026-12-02)

**Source checkpoint:** `main` reviewed on 2026-12-02.
**Status:** Initial source and test evidence inventory. Not a production-readiness certification.
**Scope:** Scheduled/asynchronous execution, identity email outbox worker, leases and retry, delivery semantics, operational visibility, deployment configuration, incident and recovery procedures.
**Out of scope:** Introducing tenant warehouse schedulers, changing worker behavior, enabling SMTP in production, or changing security/permission policy.

## 1. Executive summary

The current WMS production source scan and the earlier Stage 16 operations audit identify one production scheduled worker: `WmsEmailOutboxDeliveryWorker`. It sends identity action emails (invitation, email verification, password reset). It is not a warehouse-command scheduler and does not execute receiving, picking, packing, shipping, transfer, replenishment, or inventory posting commands.

The worker is opt-in through `WMS_EMAIL_DELIVERY_ENABLED` (default false), uses authenticated SMTP with mandatory STARTTLS and server identity checking, decrypts payloads only in memory, validates payload purpose/recipient, and stores action tokens in URL fragments. The MySQL adapter uses `FOR UPDATE SKIP LOCKED`, bounded claims, attempt-count fencing, stale-lease recovery, and bounded retry/dead-letter state transitions.

The core persistence concurrency behavior has meaningful MySQL 8.4 Testcontainers evidence. Remaining risks are primarily operational: no discovered worker-specific metrics/alerts or runbook, no provider delivery reconciliation, at-least-once email semantics, clock/lease behavior under slow or stalled SMTP, and no demonstrated deployment-level worker isolation or graceful shutdown/drain procedure.

## 2. Worker inventory and activation

| Component | Source evidence | Assessment |
|---|---|---|
| `WmsEmailOutboxDeliveryWorker` | `@Component`, `@Profile("wms")`, conditional on `wms.identity.email.delivery.enabled=true`; `@Scheduled(fixedDelayString=...)`, default 5,000 ms | Opt-in identity email polling worker |
| `WmsEmailOutboxDeliveryConfiguration` | Same profile/property gate; enables scheduling and binds validated delivery properties | SMTP/scheduler configuration is activated only when delivery is enabled |
| `MySqlWmsEmailOutboxStorageAdapter` | WMS-profile JDBC adapter; MySQL transactional claim and conditional state updates | Durable outbox/lease state |
| Other WMS scheduled workers | Existing source scan for `@Scheduled`, `@Async`, `@EventListener` and executor submissions found no additional production WMS business worker | Bounded scan only; does not prove absence of deployment cron, external consumers, or future async paths |

Activation configuration in `application-wms.properties`:
- `WMS_EMAIL_DELIVERY_ENABLED=false` by default.
- SMTP host, port, username, password, sender and public action base URL are deployment supplied.
- Poll interval defaults to 5 seconds; max messages per poll 10; max attempts 8.
- Retry base/max default 30 seconds / 1 hour.
- Processing lease defaults to 2 minutes.
- SMTP connect/read/write timeouts default to 5/10/10 seconds.
- Worker configuration is distinct from outbox encryption key-ring configuration; enabling delivery also requires the existing encryption key-ring to be provisioned.

## 3. Security and message handling

Source confirms:
- SMTP authentication is enabled; STARTTLS is enabled and required; SMTP server identity checking is enabled; SMTP debug is disabled.
- Sender address is validated. Public action base URL must be HTTPS, with localhost HTTP accepted for local development only. Action paths reject query/fragment, traversal and network-path forms.
- Encrypted payload is decrypted for rendering only; plaintext byte array is cleared in a `finally` block.
- Purpose, action token presence/length, and recipient must match the outbox envelope before sending.
- Action tokens are placed in URL fragments, not query strings or paths.
- Worker code does not log tokens, recipients, ciphertext, or provider exception contents; retry state uses opaque error codes.
- SMTP credentials and encryption keys are deployment secrets, not repository defaults.

Evidence boundary: source configuration and unit tests establish the intended SMTP properties and URL validation. They do not prove production SMTP provider policy, DNS/TLS certificate behavior, secret-manager access controls, key rotation procedure, or that infrastructure logs/proxies do not capture sensitive URL fragments from frontend telemetry.

## 4. Lease, concurrency and retry semantics

### MySQL adapter behavior

- Claim validates limit 1–100 and selects due `PENDING` rows ordered by `available_at, id` using `FOR UPDATE SKIP LOCKED`.
- Claim runs in a transaction, moves rows to `PROCESSING`, records `locked_at`, and increments `attempt_count`.
- Completion and retry updates are conditional on message ID, `PROCESSING` status and exact attempt count. A worker holding an old attempt cannot complete a row after recovery/reclaim.
- Stale processing recovery is bounded (adapter accepts batch size 1–500; worker supplies at most 100), clears the lease, and either requeues or dead-letters based on persisted attempt count.
- Retry uses bounded exponential delay; max attempts moves a message to `DEAD_LETTER`.

### Existing tests

`WmsEmailOutboxDeliveryWorkerTest` verifies purpose-specific rendering/routes, successful SMTP submission followed by marking the exact attempt sent, SMTP failure scheduling with an opaque error code, recipient mismatch rejection, expired-token non-delivery/dead-letter, and poll recovery/one-at-a-time claim behavior.

`MySqlWmsEmailOutboxStorageAdapterIntegrationTest` uses MySQL 8.4 Testcontainers with a deliberately non-UTC (+07:00) SQL session. It verifies:
- Two concurrent workers claim disjoint batches using `SKIP LOCKED`, with no duplicate message IDs.
- Lease recovery and attempt-count fencing reject stale-worker completion.
- Retry returns to PENDING and exhausted attempts become DEAD_LETTER.
- Claim bounds, batch bounds, error-code format and encrypted payload constraints are validated.

These tests are strong evidence for adapter concurrency and persistence transitions. They do not establish provider acceptance/delivery, provider webhook reconciliation, process termination during SMTP, or production multi-replica clock skew.

## 5. Delivery guarantees and operational failure modes

The documented delivery guarantee is **at-least-once**, not exactly-once:
- If SMTP accepts the message but the database write marking it `SENT` fails, the worker does not immediately schedule a retry; it leaves the processing lease for stale recovery. The message can still be retried after lease recovery and the recipient can receive a duplicate.
- The worker has no portable SMTP idempotency key or provider delivery reconciliation path in the inspected implementation.
- Expired action tokens are not sent; they are transitioned to terminal dead-letter handling.
- SMTP/provider failures are converted to `DELIVERY_FAILED`; provider exception text is intentionally not persisted.
- A database failure during claim/recovery or retry persistence can escape the scheduled invocation. No worker-specific alert/metric was found to distinguish this from a quiet poll.
- The worker has no lease heartbeat/renewal while a message is being sent. A processing lease can be recovered by another replica if actual end-to-end processing outlives the configured lease. Startup validation requires the lease to exceed the largest single configured SMTP timeout, but it does not prove the lease exceeds the total SMTP transaction duration across connection, reads, writes, retries, JVM pauses, or process scheduling delays.
- The worker processes messages sequentially within a poll. A slow SMTP call delays subsequent messages and the next fixed-delay poll on that worker instance.

## 6. Observability and operations

The repository search in this pass did not identify worker-specific Micrometer counters/timers/gauges, dead-letter alert rules, queue-age dashboards, or a worker incident runbook. This is a search finding, not proof that external infrastructure has no monitoring.

Minimum operational signals to define before production enablement:
1. Pending outbox count and oldest pending age.
2. Processing count and oldest lease age.
3. Dead-letter count and growth rate.
4. Claim, send-success, send-failure, expired-token, retry and stale-recovery counters.
5. SMTP latency and database claim/transition failure counters.
6. Last successful poll/send timestamps and worker enabled/disabled state.
7. Bounded-cardinality labels only (message purpose/status/error code); never recipient, token, ciphertext, tenant secret, or provider exception text.

Alert/runbook topics:
- Dead-letter growth or oldest pending age beyond the agreed delivery SLO.
- Processing lease repeatedly expiring or attempt count rapidly increasing.
- SMTP authentication/TLS/provider outage.
- Encryption key version missing or decryption failures after key rotation.
- Database unavailable during claim or state transition.
- Safe replay/requeue procedure with explicit operator authorization and audit evidence; do not bulk-reset DEAD_LETTER rows blindly.
- Provider-side duplicate/acceptance ambiguity and user support handling.

## 6A. Deployment, health and monitoring evidence — follow-up (2026-12-02)

The deployment review narrows the operational findings:

### Local Compose and runtime image

- `compose.yml` defines only `mysql` and `backend`. MySQL has a container healthcheck; backend has no Compose healthcheck or readiness/liveness probe.
- The backend environment block passes DB, Flyway, CORS and tenant JWT settings only. It does not pass `WMS_EMAIL_DELIVERY_ENABLED`, SMTP credentials, sender, action URL, retry/lease overrides, or the outbox encryption key-ring variables.
- `application-wms.properties` defaults `WMS_EMAIL_DELIVERY_ENABLED=false`; therefore the checked-in local Compose deployment does not activate the email worker.
- The Dockerfile builds the WMS runtime and runs Java as a non-root user. It defines no container healthcheck, process supervisor, explicit worker-only profile, or shutdown/drain wrapper.
- The deployment folder currently contains the local Docker guide; no Kubernetes, Helm, ECS, Nomad or production orchestration manifest was found in the recursive repository tree. This only means production topology is not defined in this repository; it does not rule out external infrastructure configuration.
- The local guide documents startup, logs, stop and disposable-volume reset. It is not an email-worker incident runbook and contains no dead-letter inspection/replay or SMTP recovery procedure.

### Metrics and health endpoints

- `pom.xml` includes Spring Web, Data JPA, Security, Resource Server, Validation and Mail starters, but no Spring Boot Actuator or Micrometer dependency was found.
- No worker metrics, health indicator, queue-depth endpoint, readiness/liveness configuration, alert rules, dashboard definitions, or structured worker operational event sink was identified in the tracked repository.
- Standard application logs remain available through container logs, but the worker intentionally suppresses provider exception contents and records only opaque error codes in outbox state. Without bounded counters and last-success signals, operators cannot distinguish idle polling from a failed poll solely through worker-specific telemetry.
- Do not expose queue metadata or worker health through an unauthenticated endpoint. If instrumentation is added, expose only aggregate counts/ages and sanitized state, protect operational endpoints, and never label metrics with email, recipient, token, tenant secrets or provider exception text.

### Shutdown and replica topology

- No explicit `server.shutdown`, `spring.lifecycle.timeout-per-shutdown-phase`, worker lifecycle drain, or scheduler shutdown hook is configured in the inspected runtime properties/Dockerfile/Compose.
- The scheduled method is synchronous and claims one message at a time. Spring scheduler lifecycle behavior may stop future invocations, but the repository does not establish a graceful policy for an in-flight SMTP call or the database transition after SMTP acceptance.
- `SKIP LOCKED` and attempt-count fencing support concurrent replicas at the persistence layer. No deployment replica count, worker-only deployment, leader policy, NTP/clock-skew monitor or production readiness contract is present in the repository.

## 6B. Refined operational risk notes

1. **No total SMTP deadline:** SMTP connect/read/write timeouts are 5s/10s/10s by default, while the lease defaults to 2m. Configuration validation only checks lease > the maximum individual timeout. It does not bound the complete SMTP transaction, JVM pauses or scheduling delay.
2. **Ambiguous send outcome:** `deliver` invokes SMTP then marks the row SENT. If SMTP accepts the message but `markSent` fails, the worker now lets the persistence exception escape and leaves the row in `PROCESSING` for stale-lease recovery; it does not schedule an immediate retry in the same failure handler. This removes the avoidable immediate-retry path but cannot eliminate duplicates: if SMTP accepted the message and the SENT transition was not committed, stale-lease recovery may still requeue and resend it. This is the concrete at-least-once duplicate window.
3. **No worker health signal:** failures during stale recovery or claim occur outside the per-message delivery catch and can terminate the poll invocation. No dedicated counter, last-success timestamp or alert is present in repository configuration.
4. **No deployment enablement evidence:** local Compose does not pass the worker's enablement or SMTP/key-ring variables. Production enablement and secret injection must be proven from the actual deployment system before the worker can be called production-operational.

Update the initial gap register with these more specific repository-backed facts. External monitoring, secret manager, production orchestration, NTP and SMTP provider controls remain explicitly unverified rather than declared absent globally.

## 6C. Outbox retention and retry scheduling — follow-up (2026-12-02)

The V4 outbox schema has a claim index on `(status, available_at, id)` and a recipient/type/created index. The inspected production adapter implements enqueue, claim, mark-sent, retry and stale-lease recovery only. No purge/archive/retention API, scheduled cleanup task, provider delivery-status field, or administrative dead-letter inspection/replay path was found.

Operational consequences:
- `SENT` and `DEAD_LETTER` rows accumulate unless an external retention process exists. No retention duration or archive policy is specified in the migration or worker configuration.
- The schema retains encrypted payload ciphertext, recipient email, purpose, timestamps and opaque error code. Encryption protects payload contents, but recipient metadata remains personal data and still needs retention/access policy.
- Retry delay is deterministic exponential backoff capped at the configured maximum; no jitter is applied. Multiple messages failing during the same SMTP outage can therefore become eligible together and create a retry burst when the provider recovers.
- There is no provider message identifier or delivery/bounce status in the schema; `SENT` means the SMTP send call returned and the database state was updated, not that the recipient mailbox accepted or displayed the message.

Add retention, privacy review and jittered retry as explicit design decisions; do not add destructive cleanup or bulk replay behavior in this audit PR.

## 7. CAP-011 initial gap register

| ID | Finding | Priority | Evidence / next verification |
|---|---|---:|---|
| CAP011-F01 | No worker-specific metrics, queue-age signals or dead-letter alert configuration found in repository | P0 before production email enablement | Confirm external monitoring or implement bounded-cardinality metrics and alert thresholds |
| CAP011-F02 | No operator runbook for SMTP outage, dead-letter review/replay, key rotation or database transition failure found | P0 before production email enablement | Create tested incident/recovery procedures with audit trail |
| CAP011-F03 | Lease validation compares lease with the maximum individual SMTP timeout, not proven total end-to-end processing duration; no lease renewal exists | P1 | Add bounded total send timeout/heartbeat or prove safe lease budget under slow SMTP and JVM pauses |
| CAP011-F04 | At-least-once duplicate email window exists between SMTP acceptance and durable SENT update | P1 | Document user-visible duplicate semantics; evaluate provider message IDs/webhooks where supported |
| CAP011-F05 | Database failures in poll/recovery/claim/retry can abort an invocation without a worker-specific signal | P1 | Add operational failure counters, scheduler health/last-success signal and alerting |
| CAP011-F06 | No demonstrated deployment topology for worker isolation, replica count, graceful shutdown or drain behavior | P1 | Review deployment manifests/runtime configuration and define shutdown/drain contract |
| CAP011-F07 | Cross-replica clock skew and lease recovery under long JVM pauses are not stress-tested | P1 | Add clock-skew/lease-expiry integration scenarios; define NTP/clock monitoring |
| CAP011-F08 | External SMTP provider delivery/acceptance reconciliation and bounce handling not found | P2 | Decide whether provider webhooks, bounce processing or delivery-status support is required |
| CAP011-F09 | Broader async inventory beyond current source scan and external schedulers is not certified | P2 | Re-scan all modules, deployment manifests, CI schedules and external worker infrastructure |
| CAP011-F10 | No outbox retention/archive/purge policy found; SENT and DEAD_LETTER rows may accumulate and recipient metadata is retained | P1 | Define retention, privacy/legal basis, archive and secure deletion policy before production volume grows |
| CAP011-F11 | Deterministic exponential retry has no jitter, so outage recovery can synchronize retry bursts | P2 | Add bounded jitter and deterministic-clock tests if retry load warrants it |
| CAP011-F12 | No dead-letter read/replay operator workflow or audit-governed recovery path found | P1 | Design least-privilege operational workflow with review, dry-run, per-message audit and explicit replay semantics; no bulk reset |
| CAP011-F13 | Local Compose does not pass worker enablement/SMTP/key-ring config; no production orchestration manifests are tracked | P1 | Verify actual production deployment and secret-manager configuration; define worker isolation/replicas/shutdown |
| CAP011-F14 | No Actuator/Micrometer dependency or repository health/metrics/alert definitions found | P0 before production email enablement | Add secured aggregate health/metrics and operational alert rules, or provide verified external monitoring evidence |

## 8. Recommended execution order

1. Verify whether production deployment provides external metrics/alerts and a tested dead-letter/runbook process.
2. Close lease budget and stalled-send behavior with an explicit total-timeout/renewal design and tests.
3. Add worker failure/queue-health signals without exposing personal or secret data.
4. Define graceful shutdown/drain and worker deployment topology.
5. Decide provider delivery/bounce reconciliation needs.
6. Expand async inventory and only then define any tenant warehouse background-command execution architecture.

## 9. Non-goals and decision gates

- Do not enable SMTP delivery in a production deployment as part of this audit.
- Do not introduce tenant warehouse schedulers until timezone, lease, idempotency, tenant-context propagation, authorization and operational ownership are separately designed.
- Do not claim exactly-once email delivery.
- Do not add a dead-letter replay endpoint or broad operator permission as an audit-only change.
- Runtime instrumentation, worker topology, and any new operational permissions should be handled in separately scoped implementation PRs with explicit tests and security review.


## 6D. Ambiguous SMTP-acceptance persistence handling — 2026-12-04

The delivery worker now separates message preparation, SMTP submission and durable completion:
- Decryption/render failures and SMTP submission failures use the bounded retry path.
- Expired action tokens retain their terminal dead-letter transition.
- Once `JavaMailSender.send` returns, `markSent` runs outside the SMTP/preparation retry catches. If the database transition throws, the exception escapes the poll invocation and the row remains leased for stale-processing recovery; the worker does not immediately schedule a second send.
- A focused unit test verifies that SMTP is called, `markSent` failure propagates, and `scheduleRetry` is not invoked.

This reduces a known duplicate-amplification path. It does **not** provide exactly-once delivery: the SMTP provider may have accepted the message while the database commit failed, and a later stale-lease recovery can still cause a duplicate. Provider-side idempotency/reconciliation and a proven total processing deadline remain separate work items.
