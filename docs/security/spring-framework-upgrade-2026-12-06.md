# Spring Framework security remediation — 2026-12-06

## Status

The vulnerable Spring Framework 6.2.19 graph has been replaced through Spring Boot dependency management. The resolved graph uses Spring Boot 4.2.0, Spring Framework 7.1.0, Spring Security 7.2.0, Hibernate ORM 7.4.15.Final, and Java 21. No individual Spring Framework version override or dependency exclusion is used. The three Spring alert IDs are absent from the source configuration's suppression list. Local OSV Scanner v2.7.1 scanned the Maven POM (22 packages identified, 19 local/unscannable filtered) and reported **No issues found**. Workspace remediation status is `RESOLVED`; the remote Dependabot alert records were not queried and their dashboard state is `NOT VERIFIED`.

Spring Boot 4.2.0 is a GA release. Its system requirements permit Java 21 and require Spring Framework 7.1.0 or later. The parent BOM resolves the Framework modules consistently. This migration takes the supported OSS line; Spring Framework 6.2.20 is an Enterprise Support-only patch and is not used.

## Findings and fix evidence

| Finding | Original resolved dependency path | Advisory severity difference | Fixed graph / status |
|---|---|---|---|
| CVE-2026-47884, `spring-webmvc` | `spring-boot-starter-web:3.5.16` → `spring-webmvc:6.2.19` | Spring rates Medium; GitHub rates Critical (9.8); NVD's secondary CVSS 3.1 metric is Critical (9.8). Spring lists 7.0.9 as the OSS fix. | Boot 4.2.0 → Framework 7.1.0; OSV clean. Workspace `RESOLVED`; remote Dependabot state not queried. |
| CVE-2026-47890, Spring MVC/WebFlux | `spring-boot-starter-web:3.5.16` → `spring-webmvc:6.2.19` | Spring rates Low; GitHub rates Critical (9.8); NVD's secondary CVSS 3.1 metric is Critical (9.8); Red Hat rates Moderate (6.5). Spring lists 7.0.9 as the OSS fix. | Boot 4.2.0 → Framework 7.1.0; OSV clean. Workspace `RESOLVED`; remote Dependabot state not queried. |
| CVE-2026-59281, `spring-web` | `spring-boot-starter-web:3.5.16` → `spring-web:6.2.19` | Spring and GitHub rate Moderate (CVSS 6.1); NVD rates Medium (6.1). Spring lists 7.0.9 as the OSS fix. | Boot 4.2.0 → Framework 7.1.0; OSV clean. Workspace `RESOLVED`; remote Dependabot state not queried. |

The package paths above were confirmed against the original Maven dependency tree before changing the parent. After the change, `dependency:tree` resolves `spring-web`, `spring-webmvc`, `spring-core`, `spring-context`, `spring-beans`, `spring-jdbc`, `spring-orm`, `spring-tx`, `spring-expression`, `spring-test`, and other Spring Framework modules at 7.1.0. The same tree resolves Boot 4.2.0, Security 7.2.0, Hibernate 7.4.15.Final, Jackson 3.1.8 for MVC, and Jackson 2.21.8 compatibility for existing application APIs.

## Exposure review

Production and test source were searched for `XsltView`, `XsltViewResolver`, custom `ViewResolver`, wildcard mappings, SSE (`SseEmitter`, `ServerSentEvent`, `text/event-stream`), view fragments, and `Errors.getFieldErrors()` / `getFieldError()` use. No production matches were found. Existing HTTP handlers return JSON error envelopes and do not render field errors as HTML. This exposure result is context only; the dependencies were upgraded regardless.

## Migration changes

- `pom.xml`: Spring Boot parent 3.5.16 → 4.2.0; replace deprecated `spring-boot-starter-web` with `spring-boot-starter-webmvc`; use the Boot-managed container and Jackson versions; add Boot's Jackson 2 compatibility module for application code that still uses `com.fasterxml.jackson.databind.ObjectMapper`; add focused Flyway, MVC test, Security test, and JPA test starters.
- `WmsRuntimeApplication`: move `EntityScan` to the Boot 4 persistence package.
- MVC tests: move Web MVC test annotations to the Boot 4 package and migrate removed Boot `@MockBean` annotations to Spring Framework `@MockitoBean`.
- `PlatformControlPlaneExceptionHandlerTest`: pass the required `HttpInputMessage` to the Spring 7 exception constructor.
- `WmsHttpSecurityTestApplication`: import the existing explicit-origin CORS configuration into the MVC security test slice. Production CORS policy is unchanged.

Java remains 21. MySQL/Flyway migrations and HTTP response contracts were not changed. No business rules were changed. Docker, Compose, CI and deployment files were inspected and did not need a version or interface change for this migration.

## Validation

- Maven dependency resolution and final Spring dependency tree: passed; all Spring Framework modules are 7.1.0.
- `mvn -Pwms-runtime test-compile`: passed at the earlier checkpoint with 231 production and 171 test source files compiled. The later `clean verify` recompiled 231 production and 172 test source files on Java 21.
- Latest `mvnw.cmd -Pwms-runtime clean verify` after the MFA proof-lifetime fix: BUILD SUCCESS (exit code 0; 2 h 28 min); 827 tests, 0 failures, 0 errors, 2 skipped across 169 Surefire class reports. Only `WmsArgon2idBenchmarkTest` and `WmsArgon2idConcurrencyTest` were skipped. Testcontainers-backed MySQL 8.4.11 tests ran, and Flyway validated/applied V1–V37 in the test schemas. This confirms the local suite on the upgraded Boot 4.2.0 / Framework 7.1.0 graph.
- Focused MVC security, email serialization/delivery, and application-context tests: 14 passed, 0 failed, 0 skipped.
- Vulnerability scan: OSV Scanner v2.7.1 scanned `pom.xml`, identified 22 packages and filtered 19 local/unscannable packages; result: **No issues found**. No suppression is active. Remote Dependabot alert states were not checked. CI remains fail-on-vulnerability.

## References

- [Spring advisory: CVE-2026-47884](https://spring.io/security/cve-2026-47884/)
- [GitHub Advisory: CVE-2026-47884](https://github.com/advisories/GHSA-pc63-qcmh-9cmg)
- [NVD record: CVE-2026-47884](https://nvd.nist.gov/vuln/detail/CVE-2026-47884)
- [Spring advisory: CVE-2026-47890](https://spring.io/security/cve-2026-47890/)
- [GitHub Advisory: CVE-2026-47890](https://github.com/advisories/GHSA-j9f9-w8pj-32f8)
- [NVD record: CVE-2026-47890](https://nvd.nist.gov/vuln/detail/CVE-2026-47890)
- [Spring advisory: CVE-2026-59281](https://spring.io/security/cve-2026-59281/)
- [GitHub Advisory: CVE-2026-59281](https://github.com/advisories/GHSA-549f-4rpc-3rw9)
- [NVD record: CVE-2026-59281](https://nvd.nist.gov/vuln/detail/CVE-2026-59281)
- [Spring Boot 4.0 migration guide](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.0-Migration-Guide)
- [Spring Boot 4.2 release notes](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.2-Release-Notes)
- [Spring Boot 4.2 system requirements](https://docs.spring.io/spring-boot/system-requirements.html)
