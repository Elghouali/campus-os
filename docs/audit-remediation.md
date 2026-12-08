# Audit remediation V1.5/V1.6

## Decision C — event lifecycle
A published event can be hidden or restored without changing its reservation. Public lists, search, calendar, detail and media use the visibility gate. Permanent cancellation/rejection closes outstanding requests, schedules durable cancellation of confirmed allocations, and compensates a confirmation that completes after the event closes. An unresolved remote operation remains pending and is retried with its original operation ID. Event lock precedes request lock in moderation and allocation completion; no network call inside the normal HTTP transaction. Recovery orders pending operations by last attempt, not only ID. V5 repairs legacy inconsistent states.

Local pilot only. Production blockers remain: named accounts, TLS, secret management, rate limiting, dependency/image vulnerability scans and restored backup validation. Unbounded list queries and DTO refactoring remain follow-up work, not claimed complete.

CI must pass and screenshots must be reviewed before merge.

## Automated evidence added
CI exercises cancellation while Inventory is offline, real occupancy counts, hidden detail/calendar, restoration and terminal rejection. It dumps both databases while writes are stopped, restores into distinct CI databases, and compares table counts and content fingerprints. Separate security workflow scans source for exposed secrets and built application images for HIGH/CRITICAL CVEs. A finding or scanner failure blocks that workflow. No production claims follow from a green CI alone.

## Data API
Fixed ambiguous vectors, malformed responses, upstream redirects/proxy leakage, duplicate authorization headers, and clarified scrape availability. Added role boundary verification against actual management ports and full business workflow after stopping monitoring.

## Follow-up security scan
Trivy reported HIGH/CRITICAL findings in Jackson, Tomcat, PostgreSQL JDBC and Spring MVC. Same-line fixes identified in the scan are requested through the Spring Boot dependency-management properties; runtime OS updates are applied at build. The scanner reports Spring MVC fixes in 7.0.9 only; no isolated major framework upgrade is attempted. A compatible vendor fix or approved full-stack migration must be verified before release. The strict scanner remains blocking, including vulnerabilities with no available patch. The lifecycle HTTP test now obtains CSRF from an authenticated ADE page that retains a form after terminal requests disappear.
