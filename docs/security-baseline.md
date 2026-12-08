# CampusOS security-first baseline

No merge or release on failed security or functional checks. Local pilot only; no real personal data or network exposure.

## Dependency migration
Spring Boot 4.2.0 / Spring Framework 7.1, Java 21, native managed dependency versions. The previous Spring 6.2 open-source line is affected by CVE-2026-47884 and CVE-2026-47890; Spring publishes 7.0.9 as OSS fix and 6.2.20 as Enterprise-only fix. Sources: https://spring.io/security/cve-2026-47884/ and https://spring.io/security/cve-2026-47890/. Boot release: https://spring.io/blog/2026/11/19/spring-boot-4-2-0-available-now/. Migration follows modular webmvc, restclient, flyway and test starters. No isolated override of the Spring Framework BOM. Verify actual dependency graph and all existing tests before approval.

## Release gates
- No HIGH/CRITICAL scanner findings unresolved; do not suppress scanner failures.
- Verify actual runtime images, dependency inventory, source and configuration.
- Re-run role, CSRF, isolation, allocation replay and backup restoration tests.
- Before any institutional deployment: named identities and MFA where appropriate, least privilege, TLS, secret rotation, rate limiting, threat model, audit logging, data retention, isolation and restore drill.
- Residence and Finance remain deferred; no real student data.
