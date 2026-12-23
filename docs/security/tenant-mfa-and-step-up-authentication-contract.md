# Tenant MFA and Step-Up Authentication Contract

**Status (2026-12-04):** PR #524 merged tenant TOTP enrollment start/confirmation and one-time recovery-code issuance foundations at the application layer. V36 adds C1 action purposes and transaction-bound challenge/proof storage foundations. V37 is a separate platform login-throttle migration, not a tenant MFA feature. Challenge/factor orchestration, recovery redemption/revocation, tenant MFA HTTP integration, and privileged-action proof consumption remain incomplete. MFA remains disabled by default.
**Scope:** WMS tenant identities only. Platform operator MFA remains a separate security plane.
**Schema:** V31–V36 contain tenant MFA factor/step-up and reauthentication-grant persistence foundations. V37 adds platform-only login-throttle storage. All applied migrations V1–V37 are immutable; future changes must be additive from V38.
**Purpose:** Establish a verifiable tenant MFA proof before enabling high-risk tenant governance actions, including UMKM single-operator activation.

## 1. Verified current-state findings

The current WMS tenant sign-in path still uses password verification followed by tenant selection. Tenant MFA is not yet part of the complete login or privileged-action flow.

- `POST /api/wms/v1/auth/credentials` verifies a global user's password and returns a tenant-selection token plus selectable memberships.
- `POST /api/wms/v1/auth/tenant-selection` exchanges that token and a selected membership for a tenant-bound access token.
- The tenant access token contains the subject, membership reference, credential version, token profile, and standard time/audience/issuer/JWT ID claims. It does not provide authoritative MFA assurance.
- `WmsAuthenticatedPrincipal` resolves the user, tenant, membership, and current permissions; it is not an authoritative persisted step-up proof.
- Tenant MFA persistence is now present: V31 stores factor lifecycle, recovery/step-up-related records, dedicated throttling and audit structures; V32 stores purpose-bound, digest-only password reauthentication grants. PR #433 adds `WmsTenantMfaRecoveryCodeStoragePort` and a MySQL adapter that atomically replaces recovery-code sets and consumes a matching keyed digest at most once; its MySQL 8.4 integration test is merged.
- PR #358 adds the adapter lifecycle for pending, active, and revoked TOTP factors, replay watermark seeding at activation, and encrypted-seed erasure on revocation.
- The platform operator security plane has its own MFA claims and principal. Those claims are not proof of tenant-user MFA and must never be accepted by tenant APIs.
- Recovery-code persistence and application-level enrollment are implemented: enrollment start consumes a purpose-bound password reauthentication grant and creates an encrypted pending factor; confirmation verifies TOTP, activates the factor, and stores ten one-time recovery-code digests atomically. The V31 challenge table now has a transaction-mandatory storage port/MySQL adapter for digest-only challenge creation, exact binding lookup, bounded failed-attempt increments, expiry checks and one-time consumption. Recovery-code redemption, factor revocation orchestration, end-to-end step-up verification/proof issuance, tenant MFA HTTP integration and protected-action proof consumption remain incomplete.

This is a source-state summary, not a production enablement claim. Tenant MFA remains disabled by default until the complete orchestration, key management, tests, and operational controls are ready.

## 2. Security-plane separation

Tenant MFA must be implemented independently from platform operator MFA:

- Separate tenant-owned persistence, application services, HTTP routes, DTOs, tests, and cryptographic configuration.
- Never accept a platform JWT, platform `mfa` claim, platform operator ID, or platform MFA timestamp as tenant assurance.
- Tenant MFA factors belong to the global WMS user identity. A successful step-up proof is additionally bound to the currently selected tenant and membership.
- Re-resolve the active user and membership from the database at verification and again when consuming the proof for a protected action.
- Do not accept tenant ID, user ID, membership ID, factor ID, or assurance timestamp from an untrusted request as authoritative identity.

## 3. Factor policy

### Initial supported factor

Implement **TOTP (RFC 6238)** as the first tenant MFA factor, with a standards-compatible authenticator app.

- Use a 30-second time step, 6-digit codes, and a narrow bounded clock-skew window (at most one step on either side).
- Store the TOTP seed only as authenticated ciphertext using a dedicated tenant-MFA encryption key supplied by deployment secret management. Never store plaintext seeds, include them in logs, or return them after enrollment.
- Bind each factor to the global user; bind each challenge and proof to the active tenant membership.
- Prevent TOTP time-step replay by atomically recording the last accepted time step for each factor. A previously accepted time step must not be accepted again, including under concurrent requests.
- Apply durable account/factor/source throttling. Backend unavailability fails closed.
- Use constant-time comparisons where applicable and generic public failure responses.

WebAuthn/passkeys are a preferred future phishing-resistant factor, but are a separate implementation slice requiring credential registration, origin/RP-ID configuration, challenge validation, and browser integration. Do not claim phishing resistance for TOTP.

Email OTP is not an acceptable tenant MFA factor for privileged governance actions. Email verification remains an account lifecycle control, not MFA.

### Recovery

- Generate a bounded set of high-entropy recovery codes once during enrollment.
- Store only keyed cryptographic digests (or a reviewed password-hash representation); show plaintext codes only once.
- Each recovery code is single-use, consumed atomically, and audited without recording the code.
- Recovery-code use may establish a recovery event but must not silently disable MFA or enroll a new factor.
- Factor replacement/reset requires a separately designed high-assurance recovery procedure, notifications, cooldown, and audit. Do not implement password-only self-service MFA reset.
- Require at least one verified recovery path before allowing the user to finish enrollment, or explicitly block privileged operations until recovery is configured.

## 4. Enrollment lifecycle

Factor lifecycle states:

- `PENDING`: seed created and encrypted; not usable for step-up.
- `ACTIVE`: enrollment confirmed by a valid TOTP; eligible for step-up.
- `REVOKED`: permanently unusable; retained only as required for audit/retention.
- `LOCKED`: temporarily blocked by abuse policy; cannot satisfy step-up.

Enrollment must:

1. Require an authenticated tenant access token and recent password reauthentication.
2. Create a pending factor with an expiry and a cryptographically random factor identifier.
3. Return the provisioning URI/secret once over TLS, with no persistence or logging of plaintext response material.
4. Require a valid TOTP from the pending factor before activation.
5. Create recovery codes and display them once.
6. Write a tenant audit event for enrollment completion; do not log the seed or recovery codes.
7. Invalidate pending enrollment material on expiry, cancellation, repeated failures, or replacement.

The persistence adapter now terminalizes an expired (or malformed expiry-less) `PENDING` factor under the active user's row lock before allowing a new enrollment. Terminalization changes it to `REVOKED` and erases its encrypted seed material; an unexpired pending factor, active factor, or locked factor continues to block another enrollment. This prevents an abandoned setup from permanently blocking reenrollment without introducing a new lifecycle status or rewriting V31.

MFA must not become active merely because a user requested enrollment or scanned a QR code.

## 5. Step-up challenge and proof

A tenant step-up is a distinct protocol, not a mutable claim on the ordinary ten-minute access token.

### Challenge

A challenge is created only for an authenticated, currently active tenant membership. Persist a high-entropy random challenge identifier/nonce digest, user ID, tenant ID, membership ID, requested purpose, expiry, attempt state, and creation time.

The challenge is:

- short-lived (recommended 2 minutes);
- single-use;
- purpose-bound to a stable server-side action class;
- bound to the authenticated user, tenant, membership, and current credential version;
- unusable after membership suspension, user deactivation, credential-version change, expiry, revocation, or successful consumption.

The request must not choose an arbitrary purpose string. The server maps a finite allowlist of action classes to challenge purposes.

### Verification

Verification requires a valid active TOTP factor and the challenge. On success, in one transaction:

- lock and validate the challenge and factor;
- validate the TOTP time step and atomically advance the factor replay watermark;
- revalidate active user and membership bindings and credential version;
- mark the challenge consumed;
- create a short-lived step-up proof record.

Failed attempts are counted durably and bounded. Unknown, expired, consumed, mismatched, replayed, locked, and invalid-code cases return a generic failure. Do not reveal factor enrollment status through unauthenticated or cross-membership responses.

### Proof consumption

A successful verification yields an opaque proof handle; store only its digest. The proof record is bound to:

- global user ID;
- tenant ID;
- membership ID;
- credential version;
- purpose/action class;
- verification timestamp and expiry;
- consumed/revoked state.

Proof validity is at most **5 minutes** from successful verification. It is one-time and purpose-specific. A proof for role assignment cannot authorize single-operator activation or a different action.

The `MySqlWmsTenantMfaStepUpProofStorageAdapter` now enforces this lifetime at the persistence boundary as well: it rejects expiries beyond five minutes before issuing SQL and accepts the exact five-minute maximum. `MySqlWmsTenantMfaStepUpProofStorageAdapterTest` covers both boundaries. The replay adapter now also rejects watermark updates without an active caller transaction, preserving atomicity with challenge consumption and proof issuance; its MySQL integration test covers that guard and concurrent same-step attempts. The opt-in persistence configuration exposes the proof adapter bean. These close bounded persistence/composition gaps only; proof orchestration and protected-action consumption remain open.

The protected application service must consume the proof inside the same database transaction as the protected state change, after locking/revalidating the proof and current membership. Proof consumption and the state change must commit or roll back together. A proof cannot be consumed in a controller and then passed as a boolean to a service.

Do not add `mfa_at` to the normal tenant access JWT as the authoritative proof. A reusable access-token claim would outlive the one-time action and cannot by itself prevent replay. If request authentication later exposes an assurance summary, it is informational only; the persisted proof remains authoritative for privileged commands.

## 6. Protected action classes

Initial step-up-required actions:

- activate or deactivate UMKM single-operator governance mode;
- change the selected single-operator role/grant set;
- enroll, revoke, replace, or recover tenant MFA factors;
- change tenant owner/admin governance assignments;
- other explicitly classified high-risk governance operations added through reviewed policy.

The server must enforce step-up in the application service, not only in route configuration or frontend UX.

Single-operator activation still requires all separate conditions:

- active tenant and membership;
- explicit governance permission;
- supported tenant governance profile and policy;
- fresh, purpose-bound tenant step-up proof;
- transactional grant ceiling and audit;
- no A1 approval, reversal, or other mandatory independent-actor permission;
- effective grant removal on deactivation;
- live authorization and persisted actor-evidence checks at workflow execution time.

MFA is an additional assurance control; it does not replace RBAC, SoD, tenant isolation, or independent actor validation.

## 7. Persistence design requirements

A later implementation PR must add reviewed additive migration(s), not edit any applied migration V1–V37. The logical persistence model should include:

- tenant MFA factor records: user binding, factor public ID, factor type, encrypted seed/key version, lifecycle state, replay watermark, timestamps, lock state;
- recovery-code records: factor/user binding, unique digest, consumed timestamp, creation timestamp;
- step-up challenge records: challenge digest, user/tenant/membership binding, credential version, purpose, expiry, attempt count, consumed/revoked timestamps;
- step-up proof records: proof digest, full identity binding, purpose, verified/expiry timestamps, consumed/revoked timestamps.

Use foreign keys to existing user, tenant, and membership identities, with composite tenant-membership constraints where supported by the established schema. Add unique constraints and indexes for digest lookup, active factor lookup, expiry cleanup, and bounded abuse counters. Do not reuse the credential-login throttle buckets for MFA verification; MFA has its own independent account/factor/source bucket namespace. Enforce terminal-state and binding invariants with database constraints where practical.

Do not store raw TOTP seeds, raw recovery codes, raw challenge nonces, raw proof handles, or raw password-reauthentication grants. Use UTC `DATETIME(6)` persistence conventions already established by WMS migrations. Add migration clean-install and upgrade verification against disposable MySQL 8.4 Testcontainers.

**Implemented schema and persistence slices:** V31 provides factor, recovery-code, step-up challenge/proof, dedicated MFA throttle, and tenant security-audit tables. V32 adds `wms_tenant_mfa_reauthentication_grants`: a digest-only, single-use, user/tenant/membership/credential-version/purpose-bound grant with a database-enforced maximum five-minute lifetime. PR #433 adds the MySQL recovery-code storage adapter: replacement is transactional and consumption is a conditional one-time update bound to the active user and factor. These persistence capabilities do not provide an enrollment/recovery orchestrator or MFA proof. The HTTP/application flow and durable throttle enforcement must be implemented before tenant MFA is enabled.

The exact table/column names and FK definitions are intentionally left for the schema implementation PR after a complete inspection of the existing identity and membership DDL.

## 8. Audit and privacy

Audit enrollment, activation, failed/locked factor events at an appropriate aggregate level, successful step-up, recovery-code use, factor revocation/replacement, proof consumption, and privileged action outcome.

Audit records must include actor user/membership, tenant, event type, purpose, correlation/request ID, outcome, and UTC event time where the existing audit contract supports them. Never include TOTP values, seeds, recovery codes, challenge nonces, proof handles, Authorization headers, or full provisioning URIs.

Apply retention and cleanup policies to expired challenges/proofs without deleting audit evidence required by retention policy.

## 9. Required verification before enablement

Unit tests:
- RFC 6238 known vectors and clock-boundary behavior;
- malformed/expired challenge rejection;
- invalid factor state rejection;
- one-step clock skew only;
- TOTP replay rejection;
- constant-time-safe comparison utility behavior where testable;
- challenge purpose and identity mismatch rejection;
- proof expiry, purpose mismatch, credential-version mismatch, and replay rejection;
- fail-closed behavior for missing keys and persistence failures.

MySQL 8.4 integration tests:
- enrollment activation transaction and pending-factor expiry;
- concurrent reuse of one TOTP time step permits at most one success;
- concurrent challenge verification permits at most one proof;
- concurrent proof consumption permits at most one protected action;
- proof consumption and protected state change roll back together;
- cross-tenant and cross-membership proof rejection;
- user deactivation, membership suspension, and credential-version change invalidate outstanding challenges/proofs;
- recovery-code one-time consumption and factor replacement lifecycle;
- audit writes and rollback semantics;
- expiry cleanup does not remove active or required audit records.

HTTP/security tests:
- tenant MFA endpoints are authenticated and WMS-only;
- platform tokens are rejected by tenant security and vice versa;
- no enrollment, challenge, or proof route is accidentally public;
- rate-limit backend/key failure denies safely;
- secrets and codes are absent from logs and error bodies;
- existing tenant and platform security chains remain isolated.

No production enablement until deployment key management, backup/rotation, clock synchronization, recovery operations, abuse monitoring, and support runbooks are reviewed.

## 10. Implementation sequence

1. **Contract:** establish tenant MFA factor, step-up, proof, recovery, and service-enforcement requirements.
2. **Persistence (in progress):** V31 factor/recovery/challenge/proof/throttle/audit storage; V32 password-reauthentication grant storage; replay-protection adapter implemented separately.
3. **TOTP domain/application:** PR #519 introduces pending enrollment, confirmation, durable failed-attempt throttling, and one-time recovery-code issuance; recovery redemption, revocation, and step-up verification remain separate follow-up work.
4. **Password reauthentication:** implement a tenant-authenticated, purpose-bound, one-time grant issuance and consumption flow with dedicated abuse controls.
5. **HTTP boundary:** authenticated tenant MFA endpoints, DTO validation, generic errors, and security tests.
6. **Step-up enforcement:** transactional proof consumption in privileged governance services.
7. **Single-operator activation:** implement only after tenant MFA is operational and verified.
8. **WebAuthn:** separate phishing-resistant factor slice with browser integration and migration compatibility.

No tenant MFA factor is enrolled, no user is forced into MFA, and no governance mode is activated by this architecture-only contract.


## 11. Tenant TOTP enrollment orchestration — PR #524 (supersedes PR #519)

PR #524 adds the application-level enrollment orchestration on top of the existing V31/V32 persistence primitives. It was merged to `main` as commit `05946e35` after Backend CI, CodeQL, and authenticated DAST passed. PR #519 was closed as superseded; its earlier branch-level CI history is not the current merge evidence.

### Enrollment start

- `WmsTenantMfaEnrollmentService.start` requires the authenticated `WmsAuthenticatedPrincipal` and a purpose-bound `MFA_FACTOR_ENROLLMENT` reauthentication grant.
- Grant consumption and insertion of the encrypted `PENDING` factor execute inside one required transaction. If factor creation fails, grant consumption rolls back with it.
- The provisioning URI is returned only from the successful start call. It contains the TOTP secret and must be delivered only over an authenticated TLS channel; it must never be logged or persisted in plaintext.
- Pending enrollment expires after ten minutes. The existing factor adapter enforces the same maximum.
- The generated seed is cleared from its byte array on both success and failure paths. Encryption binds the seed to the authenticated user's UUID as associated data, and confirmation re-resolves that same authenticated identity before decrypting.

### Confirmation and recovery codes

- Confirmation loads only the caller's own active user's unexpired pending factor and verifies the six-digit TOTP within the existing one-step clock-skew policy.
- A valid TOTP activates the factor and inserts the complete recovery-code set in the same transaction. A recovery persistence failure throws and rolls back activation.
- Ten recovery codes are generated. Each code contains 16 bytes (128 bits) of `SecureRandom` entropy, encoded as 32 uppercase hexadecimal characters.
- Only HMAC-SHA-256 keyed, domain-separated digests and key-version identifiers are sent to persistence. Plaintext codes are returned once in the successful confirmation result and are not stored.
- Recovery digest key material is deployment supplied through `WMS_TENANT_MFA_RECOVERY_DIGEST_KEY_VERSION` and `WMS_TENANT_MFA_RECOVERY_DIGEST_KEY_BASE64`. The key must contain at least 32 random bytes. Missing or malformed key configuration fails startup when the opt-in enrollment composition is enabled.

### Durable failed-attempt throttling

An invalid TOTP is represented as a rejected result inside the confirmation transaction, rather than throwing from inside it. The transaction therefore completes before `WmsTenantMfaReauthenticationThrottleService.recordFailure` is invoked. The throttle adapter uses its own transaction, so the failure counter is not rolled back with the rejected confirmation. If throttle persistence fails, the error propagates and the caller fails closed.

### Deliberate scope boundary

- Tenant MFA and reauthentication remain explicitly opt-in through the existing `wms.security.tenant-mfa.enabled` and `wms.security.tenant-mfa.reauthentication.enabled` properties.
- This orchestration PR adds no HTTP controller, route, DTO endpoint, security-chain rule, login enforcement, or global MFA default.
- It does not implement recovery-code redemption, factor revocation, step-up challenge/proof issuance, or privileged-action proof consumption.
- Unit tests cover transaction ordering, durable throttle ordering after rejection, one-time code shape/digest persistence, and rollback on recovery persistence failure. The merged PR's Backend CI, CodeQL, and authenticated DAST checks passed. This establishes the application-level enrollment slice only; it does not certify MySQL end-to-end enrollment, recovery redemption, step-up verification, HTTP integration, or protected-action enforcement.


## 12. C1 step-up purpose foundation — PR #527 merged

V36 is an additive schema change that expands the database-enforced purpose allowlists for step-up challenges and proofs. It preserves all existing governance and MFA lifecycle purposes and adds the five operational action purposes:

- `WMS_INVENTORY_POST`
- `WMS_OUTBOUND_SHIPMENT_ALLOCATE`
- `WMS_PICKING_CONFIRM`
- `WMS_PUTAWAY_CONFIRM`
- `WMS_REPLENISHMENT_TASK_CONFIRM`

The application now exposes these as the server-owned `WmsTenantMfaStepUpPurpose` enum, and the MySQL proof adapter accepts the same finite set. The client must not supply arbitrary purpose strings.

`WMS_INVENTORY_RESERVE` is intentionally not a separate proof purpose in this slice. It is a nested authorization gate in outbound allocation and picking confirmation. Those outer business actions must consume one purpose-specific proof in their encompassing transaction; consuming a second proof in the nested reservation call would incorrectly require two independent proofs for one workflow command.

The new migration is `V36__allow_c1_step_up_proof_purposes.sql`; V31 and V32 remain unchanged. MySQL adapter integration coverage now exercises every new server-defined purpose and retains rejection coverage for unsupported purposes.

**Important scope boundary:** this is schema and adapter readiness only. It does not yet create challenges, verify TOTP for step-up, issue proofs, consume proofs in business services, add HTTP endpoints, or enforce MFA on C1 actions. MFA remains disabled by default. The next implementation slice must complete the challenge/factor orchestration and transactional proof consumption before any C1 action is considered protected by fresh MFA.


## 13. Transaction-bound step-up challenge storage foundation

The challenge table created in V31 is now exposed through `WmsTenantMfaStepUpChallengeStoragePort` and `MySqlWmsTenantMfaStepUpChallengeStorageAdapter`.

- Challenge identifiers are UUIDs, while persistence stores only the 32-byte SHA-256 digest.
- Every operation requires an existing caller transaction. This allows challenge creation/consumption to share the same transaction as TOTP replay-watermark advancement and proof issuance.
- Persisted bindings include user, tenant, membership, credential version and a finite server-owned purpose.
- Challenge expiry is bounded to two minutes by the adapter.
- Failed-attempt increments are conditional, durable within the caller transaction, and stop at ten attempts.
- Consumption is one-time and conditional on exact identity/credential/purpose binding, creation time, expiry, attempt ceiling and non-terminal state.
- The adapter is composed only when tenant MFA is explicitly enabled; this does not enable MFA or add an HTTP route.

MySQL 8.4 integration tests cover exact binding, wrong-tenant/membership/credential/purpose rejection, expiry, future-created challenges, ten-attempt lockout, one-time consumption, caller-transaction rollback and rejection of calls without an active transaction.

**Remaining:** application orchestration must re-resolve and lock the active membership, retrieve/decrypt the active factor, verify TOTP, atomically advance replay protection, consume the challenge and create the one-time proof in one transaction. Recovery, HTTP and protected C1 service integration remain open. This storage slice does not close CAP002-C1-01.
