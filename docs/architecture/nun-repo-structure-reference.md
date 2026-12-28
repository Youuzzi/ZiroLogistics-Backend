# ZiroLogistics-Backend Structure Reference for NUN

## Purpose

This note records the repository structure inspected on 2026-12-28 and extracts conventions that may be adapted for the NUN Adventure monorepo. It is a reference only: no application source, build configuration, database, or business behavior is changed by this document.

- Repository: https://github.com/Youuzzi/ZiroLogistics-Backend
- Inspected branch: `main`
- Inspected commit: `bee95bca6fb90419b0594e3071cf5315a7ffcade`

## 1. Repository-level organization

The repository keeps operational concerns visible at the root:

```text
ZiroLogistics-Backend/
├── .docker/
├── .github/
├── .mvn/
├── docs/
│   ├── api/
│   ├── architecture/
│   ├── audits/
│   ├── database/
│   ├── deployment/
│   ├── project/
│   ├── roadmap/
│   ├── runtime/
│   ├── security/
│   ├── testing/
│   └── wms/
├── qa/
│   └── test-plans/
├── src/
│   ├── main/
│   └── test/
├── pom.xml
├── compose.yml
└── README.md
```

## 2. Backend source organization

The Java application source is grouped by domain under:

```text
src/main/java/com/zirocraft/zirologistics/wms/
```

Observed domain folders include:

```text
adjustment/
application/
authorization/
bootstrap/
governance/
identity/
inbound/
inventory/
outbound/
packing/
picking/
platform/
putaway/
replenishment/
reporting/
security/
shipping/
stockcount/
tenancy/
transfer/
warehouse/
```

Within domains, responsibilities are separated into layers where needed. Examples observed:

```text
authorization/
├── application/
├── domain/
├── http/
└── infrastructure/
    └── persistence/

identity/
├── application/
├── domain/
├── http/
└── infrastructure/
    ├── config/
    ├── delivery/
    └── persistence/
```

This is a useful convention for NUN: organize first by business domain, then by responsibility/layer when that distinction improves navigation. Do not create empty or unnecessary layers just to reproduce this shape.

## 3. Testing organization and naming

The repository keeps Java test source in a separate test source root:

```text
src/test/java/com/zirocraft/zirologistics/wms/
```

Test packages mirror the production domain packages. Examples:

```text
authorization/
├── WmsMembershipAccessServiceTest.java
├── WmsTenantPermissionPolicyTest.java
└── http/
    ├── WmsRoleManagementControllerHttpTest.java
    └── WmsRoleManagementHttpAuthBoundaryTest.java

identity/application/
├── WmsEmailNormalizerTest.java
├── WmsInvitationAcceptanceServiceTest.java
└── WmsInvitationAcceptanceMySqlIntegrationTest.java
```

Observed naming suffixes include:

- `*Test.java` — unit/component tests.
- `*IntegrationTest.java` — integration tests.
- `*HttpTest.java` — HTTP-focused tests.
- Some specialized tests use descriptive suffixes such as `*HttpAuthBoundaryTest.java`.

At the inspected commit, the tree contained 231 Java files under `src/main/java` and 171 Java files under `src/test/java`. The test filename sample consisted of 97 `*Test.java`, 62 `*IntegrationTest.java`, 9 `*HttpTest.java`, and 3 other Java test filenames. These are counts from the inspected tree, not a claim about test execution or coverage.

## 4. What NUN should adapt

NUN is a TypeScript monorepo, not a Maven project. Therefore, adapt the intent rather than copy Java-specific paths or suffixes literally.

Recommended NUN principles:

1. Make backend and frontend unmistakable at the workspace boundary, using concise, consistent directory markers.
2. Keep each application's production source under its own `src/`.
3. Keep backend tests outside backend `src/`, under a dedicated backend testing root.
4. Keep frontend tests outside frontend `src/`, under a dedicated frontend testing root.
5. Mirror domain/feature grouping between source and testing so a test can be found beside its subject conceptually, without being physically embedded in source.
6. Use descriptive, compact test names that distinguish unit, integration, HTTP/API, and browser/E2E scope. Choose a TypeScript naming convention consistently; do not blindly append Java's `Test` suffix if it conflicts with the established TS toolchain.
7. Keep domain names out of filenames when the containing folder already communicates the domain.
8. Keep layer folders such as `application`, `domain`, `http`, and `infrastructure` only where they clarify actual boundaries.
9. Preserve build, lint, typecheck, test discovery, Rush, Docker, and CI behavior when moving or renaming anything.

## 5. Explicit non-goals

This reference does not authorize or imply:

- Renaming or restructuring this ZiroLogistics-Backend repository's application code.
- Copying WMS-specific naming or business concepts into NUN.
- Changing NUN API contracts, database schema, migrations, permissions, transactions, or business rules.
- Moving NUN source files before import graphs and tooling configuration are audited.

## 6. Source of truth

The Git tree at the inspected commit is the source for the structural observations in this note. Re-check the repository before relying on these details for a future migration because the reference repository may evolve.
